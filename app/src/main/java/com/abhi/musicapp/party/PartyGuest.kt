package com.abhi.musicapp.party

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import com.abhi.musicapp.playback.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Group play guest: finds parties on the local network, syncs its clock to the host, streams the host's song and keeps
 * its own player on the same moment ([PartySync]). Plays through whatever this phone is connected to.
 */
object PartyGuest {
    data class Room(val name: String, val host: String, val port: Int)

    sealed interface State {
        data object Idle : State
        data class Joining(val room: Room) : State
        data class Joined(val room: Room, val title: String, val artist: String, val playing: Boolean, val offByMs: Long?) : State
        data class Lost(val room: Room, val message: String) : State
    }

    private val _rooms = MutableStateFlow<List<Room>>(emptyList())
    val rooms: StateFlow<List<Room>> = _rooms
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    /** This phone's sync slider (ms): positive plays it later, negative earlier. Saved per phone. */
    private val _delayMs = MutableStateFlow(0L)
    val delayMs: StateFlow<Long> = _delayMs

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var discovery: NsdManager.DiscoveryListener? = null
    private var nsd: NsdManager? = null
    private var session: Job? = null
    private var player: ExoPlayer? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null

    fun loadDelay(ctx: Context) { _delayMs.value = ctx.getSharedPreferences("party", Context.MODE_PRIVATE).getLong("delay", 0L) }

    fun setDelay(ctx: Context, ms: Long) {
        _delayMs.value = ms.coerceIn(-500L, 500L)
        ctx.getSharedPreferences("party", Context.MODE_PRIVATE).edit().putLong("delay", _delayMs.value).apply()
    }

    // ---- finding parties ----

    fun startDiscovery(ctx: Context) {
        if (discovery != null) return
        val mgr = ctx.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsd = mgr
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, code: Int) { discovery = null }
            override fun onStopDiscoveryFailed(t: String, code: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) { _rooms.value = _rooms.value.filterNot { it.name == info.serviceName } }
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    mgr.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo, code: Int) {}
                        override fun onServiceResolved(i: NsdServiceInfo) {
                            val host = i.host?.hostAddress ?: return
                            val room = Room(i.serviceName, host, i.port)
                            _rooms.value = (_rooms.value.filterNot { it.name == room.name } + room).sortedBy { it.name }
                        }
                    })
                }
            }
        }
        runCatching { mgr.discoverServices(PartyHost.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l); discovery = l }
    }

    fun stopDiscovery() {
        runCatching { discovery?.let { nsd?.stopServiceDiscovery(it) } }
        discovery = null; _rooms.value = emptyList()
    }

    /** "192.168.1.5:41234" as typed from the host's screen. */
    fun parseAddress(text: String): Room? {
        val m = Regex("""^\s*(\d{1,3}(?:\.\d{1,3}){3}):(\d{2,5})\s*$""").find(text) ?: return null
        return Room("Party at ${m.groupValues[1]}", m.groupValues[1], m.groupValues[2].toInt())
    }

    // ---- joining ----

    fun join(ctx: Context, room: Room) {
        leave()
        val app = ctx.applicationContext
        loadDelay(app)
        PlayerManager.pause() // this phone's own music stops; it plays the party's song
        _state.value = State.Joining(room)
        val exo = ExoPlayer.Builder(app).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setWakeMode(C.WAKE_MODE_NETWORK)
        }
        player = exo
        wifiLock = runCatching {
            (app.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
                .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "justmusic:party-guest").apply { acquire() }
        }.getOrNull()
        val base = "http://${room.host}:${room.port}"
        session = scope.launch {
            // Listener: one request always open; the host answers the moment the song, play/pause or position changes.
            val latest = MutableStateFlow<PartySnapshot?>(null)
            var failures = 0
            launch(Dispatchers.IO) {
                var version = -1L
                while (isActive) {
                    val s = get(if (version < 0) "$base/now" else "$base/now?v=$version", readTimeoutMs = 10_000)?.let { PartySnapshot.fromJson(it) }
                    if (s == null) { failures++; delay(300) } else { failures = 0; version = s.version; latest.value = s }
                }
            }
            var offset: Long? = null
            var lastClockSync = 0L
            var lead = 120L            // how far ahead a jump aims; learned from how late jumps land on this phone
            var jumpedAt = 0L          // when the last jump was made (its landing is measured once playback settles)
            var lastPlaying = false
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                // Clock: on join, then every 15 s (phones' clocks drift a little).
                if (offset == null || now - lastClockSync > 15_000) {
                    val samples = withContext(Dispatchers.IO) { (1..7).mapNotNull { ping(base) } }
                    PartySync.clockOffset(samples)?.let { offset = it; lastClockSync = now }
                }
                if (failures >= 6) { _state.value = State.Lost(room, "The party ended, or this phone left its Wi-Fi."); exo.pause() }
                val s = latest.value
                val off = offset
                if (s != null && off != null) {
                    // Songs: the current one, plus the next one already loading so a skip switches at once.
                    val currentId = exo.currentMediaItem?.mediaId?.toLongOrNull()
                    if (currentId != s.trackId) {
                        val preloaded = (0 until exo.mediaItemCount).firstOrNull { exo.getMediaItemAt(it).mediaId == s.trackId.toString() }
                        val target = PartySync.targetPositionMs(s, SystemClock.elapsedRealtime(), off, _delayMs.value)
                        if (preloaded != null) exo.seekTo(preloaded, target + lead)
                        else { exo.setMediaItem(songItem(base, s.trackId), target + lead); exo.prepare() }
                        jumpedAt = SystemClock.elapsedRealtime()
                    }
                    val idx = exo.currentMediaItemIndex
                    if (idx > 0) repeat(idx) { exo.removeMediaItem(0) } // finished songs leave the queue
                    if (s.nextTrackId > 0 && s.nextTrackId != s.trackId) {
                        val nextItem = if (exo.mediaItemCount > 1) exo.getMediaItemAt(1) else null
                        if (nextItem?.mediaId != s.nextTrackId.toString()) {
                            while (exo.mediaItemCount > 1) exo.removeMediaItem(1)
                            exo.addMediaItem(songItem(base, s.nextTrackId))
                        }
                    }
                    val target = PartySync.targetPositionMs(s, SystemClock.elapsedRealtime(), off, _delayMs.value)
                    var offBy: Long? = null
                    if (exo.playbackState == androidx.media3.common.Player.STATE_READY) {
                        if (!s.playing) {
                            exo.playWhenReady = false
                            if (kotlin.math.abs(exo.currentPosition - target) > PartySync.JUMP_MS) exo.seekTo(target)
                        } else {
                            offBy = exo.currentPosition - target
                            // Learn the landing: 400 ms after a jump, how far off did it land? Aim the next jump by that.
                            if (jumpedAt > 0 && exo.isPlaying && SystemClock.elapsedRealtime() - jumpedAt > 400) {
                                lead = PartySync.nextLead(lead, offBy); jumpedAt = 0
                            }
                            when (val a = PartySync.correction(exo.currentPosition, target, s.speed)) {
                                is SyncAction.Jump -> { exo.seekTo(a.positionMs + lead); jumpedAt = SystemClock.elapsedRealtime() }
                                is SyncAction.Nudge -> if (exo.playbackParameters.speed != a.speed) exo.playbackParameters = PlaybackParameters(a.speed)
                                SyncAction.None -> {}
                            }
                            exo.playWhenReady = true
                        }
                    } else if (exo.playbackState == androidx.media3.common.Player.STATE_IDLE && exo.playerError != null) {
                        exo.prepare()
                    }
                    if (lastPlaying != s.playing) { lastPlaying = s.playing; if (!s.playing) exo.pause() } // pause at once
                    if (failures < 6) _state.value = State.Joined(room, s.title, s.artist, s.playing, offBy)
                }
                delay(100)
            }
        }
    }

    private fun songItem(base: String, id: Long) = MediaItem.Builder().setUri("$base/song/$id").setMediaId(id.toString()).build()

    fun leave() {
        session?.cancel(); session = null
        player?.release(); player = null
        runCatching { wifiLock?.release() }; wifiLock = null
        _state.value = State.Idle
    }

    private fun ping(base: String): ClockSample? = runCatching {
        val sent = SystemClock.elapsedRealtime()
        val host = get("$base/clock")?.trim()?.toLong() ?: return null
        ClockSample(sent, host, SystemClock.elapsedRealtime())
    }.getOrNull()

    private fun get(url: String, readTimeoutMs: Int = 1500): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 1500; c.readTimeout = readTimeoutMs; c.useCaches = false
        c.setRequestProperty("X-Party-Name", android.os.Build.MODEL) // shown on the host's screen
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() }
    }.getOrNull()

    /** Where this phone's sound is coming out, in plain words ("Bluetooth · JBL Go 3", "Wired headphones", "This phone"). */
    fun outputLabel(ctx: Context): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val outs = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
        fun named(t: Int) = outs.firstOrNull { it.type == t }
        named(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)?.let { return "Bluetooth · " + it.productName }
        if (android.os.Build.VERSION.SDK_INT >= 31) named(android.media.AudioDeviceInfo.TYPE_BLE_HEADSET)?.let { return "Bluetooth · " + it.productName }
        (named(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES) ?: named(android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET))?.let { return "Wired headphones" }
        named(android.media.AudioDeviceInfo.TYPE_USB_HEADSET)?.let { return "USB · " + it.productName }
        return "This phone's speaker"
    }
}
