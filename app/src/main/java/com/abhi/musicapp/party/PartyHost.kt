package com.abhi.musicapp.party

import android.content.ContentUris
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.SystemClock
import android.provider.MediaStore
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
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * Group play host: a small HTTP server on the local network (same Wi-Fi or this phone's hotspot), announced with
 * Android's network service discovery so guests find it without typing an address.
 *   GET /clock      this phone's clock (ms), for the guests' clock sync
 *   GET /now        the current song and position, as [PartySnapshot] JSON
 *   GET /now?v=N    the same, but held open until something changes (song, play/pause, seek), up to 8 s: guests hear
 *                   about a pause or skip within a few milliseconds instead of at their next poll
 *   GET /song/<id>  the audio of the song now playing, the next one in the queue (so guests can load it early) or the
 *                   one just before, with Range support for seeking
 *   GET /           a web player, so phones without the app can join from their browser
 * Only those songs are ever served, never the rest of the library.
 */
object PartyHost {
    const val SERVICE_TYPE = "_justmusic._tcp."

    data class State(
        val live: Boolean = false, val address: String? = null, val listeners: Int = 0, val error: String? = null,
        /** Phone names of the guests heard from in the last few seconds ("Pixel 8", "SM-S911B"). */
        val listenerNames: List<String> = emptyList(),
        /** What everyone hears right now; null when nothing is playing on the host. */
        val nowPlaying: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var server: ServerSocket? = null
    private var jobs = mutableListOf<Job>()
    private var nsd: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    @Volatile private var latest: PartySnapshot? = null
    /** The snapshot guests last received as a change (their prediction starts from it). */
    @Volatile private var lastSent: PartySnapshot? = null
    @Volatile private var previousTrack: Long = -1
    private val seen = ConcurrentHashMap<String, Long>()
    private val names = ConcurrentHashMap<String, String>()
    private lateinit var app: Context

    fun start(ctx: Context) {
        if (_state.value.live) return
        app = ctx.applicationContext
        val ip = localIpv4()
        if (ip == null) { _state.value = State(error = "Connect to Wi-Fi or turn on your hotspot, then start the party."); return }
        val socket = try { ServerSocket(0) } catch (e: Exception) { _state.value = State(error = "Couldn't start the party: ${e.message}"); return }
        server = socket
        _state.value = State(live = true, address = "$ip:${socket.localPort}")
        wifiLock = runCatching {
            (app.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
                .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "justmusic:party").apply { acquire() }
        }.getOrNull()
        // The player is read on the main thread every 50 ms; the server threads only read this copy. Any change a guest
        // must act on at once bumps the version, which releases the guests' held /now requests.
        jobs += scope.launch {
            while (isActive) {
                val raw = PlayerManager.liveSnapshot()
                val prev = latest
                if (raw != null && prev?.trackId != raw.trackId) previousTrack = prev?.trackId ?: -1
                latest = raw?.let { s ->
                    // Where guests think the song is (last sent position, run forward at the sent speed) vs where it is.
                    // Over 40 ms apart (a seek, or AutoMix easing the tempo after a mix) -> send a fresh position.
                    val sent = lastSent
                    val drift = sent != null && sent.trackId == s.trackId && s.playing && sent.playing &&
                        kotlin.math.abs(s.positionMs - (sent.positionMs + ((s.hostClockMs - sent.hostClockMs) * sent.speed).toLong())) > 40
                    val jumped = drift
                    val changed = prev == null || prev.trackId != s.trackId || prev.playing != s.playing || prev.nextTrackId != s.nextTrackId ||
                        prev.speed != s.speed || jumped || (!s.playing && kotlin.math.abs(prev.positionMs - s.positionMs) > 400)
                    s.copy(version = (prev?.version ?: 0) + if (changed) 1 else 0).also { if (changed || lastSent == null) lastSent = it }
                }
                val now = SystemClock.elapsedRealtime()
                val here = seen.filterValues { now - it < 6_000 }.keys
                _state.value = _state.value.copy(listeners = here.size, listenerNames = here.mapNotNull { names[it] }.distinct().sorted(), nowPlaying = raw?.title?.ifBlank { null })
                delay(50)
            }
        }
        jobs += scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                val client = try { socket.accept() } catch (e: Exception) { break }
                launch(Dispatchers.IO) { runCatching { client.use { handle(it) } } }
            }
        }
        register(socket.localPort)
    }

    fun stop() {
        jobs.forEach { it.cancel() }; jobs.clear()
        runCatching { server?.close() }; server = null
        runCatching { nsdListener?.let { nsd?.unregisterService(it) } }; nsdListener = null
        runCatching { wifiLock?.release() }; wifiLock = null
        seen.clear(); names.clear(); latest = null; lastSent = null
        _state.value = State()
    }

    private fun register(port: Int) {
        val mgr = app.getSystemService(Context.NSD_SERVICE) as NsdManager
        val info = NsdServiceInfo().apply {
            serviceName = "Just Music · " + android.os.Build.MODEL
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) {} // guests can still join by address
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        runCatching { mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, l); nsd = mgr; nsdListener = l }
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 15_000
        val input = socket.getInputStream()
        val reader = BufferedReader(InputStreamReader(input, Charsets.ISO_8859_1))
        val requestLine = reader.readLine() ?: return
        val headers = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }
            .mapNotNull { h -> h.indexOf(':').takeIf { it > 0 }?.let { h.substring(0, it).trim().lowercase() to h.substring(it + 1).trim() } }.toMap()
        val path = requestLine.split(" ").getOrNull(1) ?: "/"
        socket.inetAddress?.hostAddress?.let { ip ->
            seen[ip] = SystemClock.elapsedRealtime()
            (headers["x-party-name"]?.take(40) ?: browserName(headers["user-agent"]))?.let { names[ip] = it }
        }
        val out = socket.getOutputStream()
        when {
            path == "/clock" -> text(out, SystemClock.elapsedRealtime().toString())
            path == "/" || path == "/index.html" -> page(out)
            path == "/now" || path.startsWith("/now?") -> {
                val since = Regex("""[?&]v=(\d+)""").find(path)?.groupValues?.get(1)?.toLongOrNull()
                if (since != null) {
                    // Hold the request until the version moves on, or 2 s pass: guests hear from the host at least every 2 s,
                    // so a longer silence really means a problem.
                    val until = SystemClock.elapsedRealtime() + 2_000
                    while (latest?.version == since && SystemClock.elapsedRealtime() < until && server?.isClosed == false) Thread.sleep(10)
                }
                latest?.let { text(out, it.toJson(), "application/json") } ?: status(out, 204, "No Content")
            }
            path.startsWith("/song/") -> {
                val id = path.removePrefix("/song/").toLongOrNull()
                val s = latest
                val allowed = id != null && (id == s?.trackId || id == s?.nextTrackId || id == previousTrack)
                if (!allowed) status(out, 404, "Not Found") else serveSong(out, id!!, headers["range"])
            }
            else -> status(out, 404, "Not Found")
        }
        out.flush()
    }

    /**
     * An online song at the party: this phone fetches it and passes it on, so guests need no internet and never see the
     * address (a home server's address carries the login).
     */
    private fun relaySong(out: OutputStream, t: com.abhi.musicapp.online.OnlineTrack, range: String?) {
        val c = com.abhi.musicapp.online.Net.open(t.streamUrl, range)
        try {
            val ok = c.responseCode
            if (ok != 200 && ok != 206) return status(out, 404, "Not Found")
            out.write(buildString {
                append(if (ok == 206) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                append("Content-Type: ${c.contentType ?: "audio/mpeg"}\r\nAccept-Ranges: bytes\r\n")
                if (c.contentLengthLong >= 0) append("Content-Length: ${c.contentLengthLong}\r\n")
                c.getHeaderField("Content-Range")?.let { append("Content-Range: $it\r\n") }
                append("Connection: close\r\n\r\n")
            }.toByteArray(Charsets.ISO_8859_1))
            c.inputStream.use { it.copyTo(out, 64 * 1024) }
        } finally { c.disconnect() }
    }

    private fun serveSong(out: OutputStream, id: Long, range: String?) {
        com.abhi.musicapp.online.OnlineTracks.get(id)?.let { return relaySong(out, it, range) }
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        val mime = app.contentResolver.getType(uri) ?: "audio/mpeg"
        val afd = app.contentResolver.openAssetFileDescriptor(uri, "r") ?: return status(out, 404, "Not Found")
        afd.use { fd ->
            val total = fd.length.takeIf { it > 0 } ?: fd.parcelFileDescriptor.statSize
            val r = parseRange(range, total)
            fd.createInputStream().use { stream ->
                val start = r?.first ?: 0L
                val end = r?.second ?: (total - 1)
                skipFully(stream, start)
                val len = end - start + 1
                val head = buildString {
                    append(if (r != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $mime\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\n")
                    if (r != null) append("Content-Range: bytes $start-$end/$total\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(head.toByteArray(Charsets.ISO_8859_1))
                val buf = ByteArray(64 * 1024)
                var left = len
                while (left > 0) {
                    val n = stream.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n <= 0) break
                    out.write(buf, 0, n); left -= n
                }
            }
        }
    }

    private fun page(out: OutputStream) {
        val html = runCatching { app.assets.open("party/index.html").use { it.readBytes() } }.getOrNull() ?: return status(out, 404, "Not Found")
        out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        out.write(html)
    }

    /** A readable name for a browser guest from its User-Agent ("iPhone", "Android phone", "Mac"). */
    internal fun browserName(ua: String?): String? {
        ua ?: return null
        if (ua.contains("Dalvik", true) || ua.startsWith("Java")) return null // the app's own player
        val device = when {
            ua.contains("iPhone") -> "iPhone"; ua.contains("iPad") -> "iPad"; ua.contains("Android") -> "Android phone"
            ua.contains("Macintosh") -> "Mac"; ua.contains("Windows") -> "Windows PC"; else -> return null
        }
        return "$device (browser)"
    }

    private fun skipFully(s: InputStream, n: Long) { var left = n; while (left > 0) { val k = s.skip(left); if (k <= 0) break; left -= k } }

    private fun text(out: OutputStream, body: String, type: String = "text/plain") {
        val b = body.toByteArray()
        out.write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        out.write(b)
    }

    private fun status(out: OutputStream, code: Int, msg: String) {
        out.write("HTTP/1.1 $code $msg\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
    }

    /** "bytes=a-b", "bytes=a-" or "bytes=-n" to an inclusive byte range within [total]; null for none or invalid. */
    internal fun parseRange(header: String?, total: Long): Pair<Long, Long>? {
        val m = Regex("""bytes=(\d*)-(\d*)""").find(header ?: return null) ?: return null
        val a = m.groupValues[1]; val b = m.groupValues[2]
        val (start, end) = when {
            a.isEmpty() && b.isNotEmpty() -> (total - b.toLong()).coerceAtLeast(0) to total - 1
            a.isNotEmpty() -> a.toLong() to (b.toLongOrNull() ?: (total - 1)).coerceAtMost(total - 1)
            else -> return null
        }
        return if (start in 0..end && end < total) start to end else null
    }

    /**
     * This phone's address on Wi-Fi or its own hotspot. Mobile data is never used: its address (often 10.x from the
     * carrier) cannot be reached by the other phones.
     */
    internal fun localIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && isLocalLink(it.name) }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    /** Wi-Fi ("wlan0"), hotspot ("ap0", "swlan0", "wlan1"), USB/Ethernet tethering ("rndis0", "eth0"); not mobile data ("rmnet", "ccmni"). */
    internal fun isLocalLink(name: String) = listOf("wlan", "swlan", "ap", "softap", "rndis", "eth", "usb", "ncm").any { name.startsWith(it) }
}
