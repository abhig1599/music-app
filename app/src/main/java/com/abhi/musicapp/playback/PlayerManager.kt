package com.abhi.musicapp.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.abhi.musicapp.library.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasTrack: Boolean = false,
    val mediaId: Long = -1L,
    val speed: Float = 1f,
    /** True only while a crossfade/AutoMix transition is armed or fading (service-side Crossfader state, not a guess). */
    val mixing: Boolean = false,
)

/**
 * App-wide connection to the PlaybackService MediaSession.
 * UI observes [state]; controls call play/pause/skip.
 */
object PlayerManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controller: MediaController? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    private val _queueState = MutableStateFlow(emptyList<Triple<String, String, String>>() to -1)
    val queueState: StateFlow<Pair<List<Triple<String, String, String>>, Int>> = _queueState

    private var connecting = false
    private var pendingPlay: Pair<List<Song>, Int>? = null

    private var queue: List<Song> = emptyList()
    private var appContext: Context? = null

    /**
     * The controller lives in this process-wide singleton, so it must be bound with the
     * application context. Binding it with an Activity context ties the service connection to
     * that Activity, which Android force-unbinds when the Activity is destroyed; Media3 then
     * unbinds again and crashes with "Service not registered" (see androidx/media issue 239).
     */
    internal fun controllerContext(context: Context): Context = context.applicationContext

    fun connect(activityOrAppContext: Context) {
        if (controller != null || connecting) return
        val context = controllerContext(activityOrAppContext)
        appContext = context
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        connecting = true
        future.addListener({
            connecting = false
            val c = try {
                future.get()
            } catch (failure: java.util.concurrent.ExecutionException) {
                android.util.Log.w("PlayerManager", "Playback service connection failed", failure)
                return@addListener
            }
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                        events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                        events.contains(Player.EVENT_MEDIA_METADATA_CHANGED) ||
                        events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
                        _queueState.value = queueSnapshot()
                    }
                    if (events.contains(Player.EVENT_TIMELINE_CHANGED) && !restoring && queue.isNotEmpty() && queue.size == player.mediaItemCount)
                        LastQueue.saveSongs(context, queue, player.currentMediaItemIndex)
                    pushState()
                }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    EqEngine.apply(context) // re-attach saved equaliser settings if the audio session changed
                    if (!restoring) mediaItem?.mediaId?.toLongOrNull()?.let { com.abhi.musicapp.library.PlayCounts.bump(context, it) } // "Most Played" sort
                    // Sleep timer "play last one to end": the song finished on its own, stop before the next one is heard.
                    val finished = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                    if (finished && Session.stopHere()) c.pause()
                    if (finished && SleepTimer.isFinishingSong) {
                        c.pause()
                        SleepTimer.onSongEnded()
                    }
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) = skipBroken(context, c)
                override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) { failures = 0; Session.onAudioPlaying() } }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) { SleepTimer.onSongEnded(); Session.audioEnded() }
                }
            })
            _queueState.value = queueSnapshot()
            val asked = pendingPlay
            if (asked != null) { pendingPlay = null; playAll(asked.first, asked.second); runPending() }
            else if (c.mediaItemCount == 0) restoreLast(context, c) else runPending()
            scope.launch {
                while (isActive) {
                    pushState()
                    delay(500)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /** True while the last session's queue is being put back: that is not a new play. */
    private var restoring = false
    private var failures = 0
    private var pendingCommand: ((MediaController) -> Unit)? = null
    private fun runPending() { val c = controller ?: return; pendingCommand?.let { pendingCommand = null; it(c) } }

    /** Puts back what was playing last time, paused, so one tap on play carries on. */
    private fun restoreLast(context: Context, c: MediaController) {
        scope.launch {
            val saved = kotlinx.coroutines.withContext(Dispatchers.IO) { LastQueue.load(context) }
            if (saved != null && c.mediaItemCount == 0) {
                restoring = true
                queue = saved.songs
                c.setMediaItems(saved.songs.map { itemOf(it) }, saved.index, saved.positionMs)
                // A song on the phone is made ready now; an online one waits for play, so opening the app uses no data.
                if (saved.songs[saved.index].id >= 0) c.prepare()
                launch { delay(1_000); restoring = false }
            }
            runPending()
        }
    }

    /** Runs a widget button now, connecting to the player (and bringing back the last queue) first when needed. */
    fun command(context: Context, action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) action(c) else { pendingCommand = action; connect(context) }
    }

    /** A song that can't be played (no internet, file gone) is skipped with a short note; three in a row stops trying. */
    private fun skipBroken(context: Context, c: MediaController) {
        val online = com.abhi.musicapp.online.OnlineTracks.isOnline(c.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L)
        val name = c.currentMediaItem?.mediaMetadata?.title ?: "this song"
        val next = c.hasNextMediaItem() && ++failures < 3
        android.widget.Toast.makeText(context, if (online) "Can't play $name. Check your internet." else "Can't play $name.", android.widget.Toast.LENGTH_SHORT).show()
        if (next) { c.seekToNextMediaItem(); c.prepare(); c.play() } else { failures = 0; c.pause() }
    }

    fun playAll(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        Session.onPlayAll()
        val c = controller
        if (c == null) {
            pendingPlay = songs.toList() to startIndex
            return
        }
        queue = songs; restoring = false; failures = 0
        c.setMediaItems(
            songs.map { itemOf(it) },
            startIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0)),
            0L,
        )
        c.prepare()
        c.play()
    }

    /**
     * Visibility: drops UPCOMING queue items whose folder is now hidden. The track playing right now is not
     * touched (it finishes), and nothing is deleted from playlists or the phone. Returns how many were removed.
     */
    fun pruneUpcomingHidden(hiddenFolders: Set<String>): Int {
        val c = controller ?: return 0
        if (hiddenFolders.isEmpty()) return 0
        val folderById = queue.associate { it.id.toString() to it.folder }
        val ids = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        val toRemove = upcomingIndicesToRemove(ids, c.currentMediaItemIndex, folderById, hiddenFolders)
        for (i in toRemove) c.removeMediaItem(i)
        val removed = toRemove.size
        if (removed > 0) queue = queue.filterIndexed { idx, sg -> !(idx > c.currentMediaItemIndex && sg.folder in hiddenFolders) }
        return removed
    }

    private var seekHoldJob: kotlinx.coroutines.Job? = null

    /**
     * Press-and-hold seek: moves the position at about 2x speed (forward) or 2x rewind (backward) in 100 ms steps.
     * This is seeking, not an audio-rate change, so pitch and speed settings are untouched, and play/pause state
     * is left as it was. It stops at 1 s before the end / at 0 so a hold never skips to another track.
     */
    fun startSeekHold(direction: Int) {
        val c = controller ?: return
        seekHoldJob?.cancel()
        seekHoldJob = scope.launch {
            while (isActive) {
                val target = seekHoldTarget(direction, c.isPlaying, c.currentPosition, c.duration, c.playbackParameters.speed) ?: break
                c.seekTo(target)
                if (direction < 0 && target == 0L) break
                delay(100)
            }
        }
    }

    fun stopSeekHold() { seekHoldJob?.cancel(); seekHoldJob = null }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.playbackState == Player.STATE_ENDED && c.mediaItemCount > 0) {
            c.seekToDefaultPosition()
            c.play()
        } else if (c.playWhenReady) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    private fun itemOf(s: Song): MediaItem = mediaItemOf(s)

    /** Shuffle on/off and repeat mode (Player.REPEAT_MODE_OFF / ALL / ONE), for the Queue's controls. */
    data class Modes(val shuffle: Boolean = false, val repeat: Int = Player.REPEAT_MODE_OFF)
    private val _modes = MutableStateFlow(Modes())
    val modes: StateFlow<Modes> = _modes

    fun toggleShuffle() { val c = controller ?: return; c.shuffleModeEnabled = !c.shuffleModeEnabled; _queueState.value = queueSnapshot(); pushState() }

    /** How the list plays, chosen in the player menu: one choice covering shuffle and repeat together. */
    enum class PlayMode { IN_ORDER, REPEAT_ALL, REPEAT_ONE, SHUFFLE }

    fun playModeOf(m: Modes): PlayMode = when {
        m.repeat == Player.REPEAT_MODE_ONE -> PlayMode.REPEAT_ONE
        m.shuffle -> PlayMode.SHUFFLE
        m.repeat == Player.REPEAT_MODE_ALL -> PlayMode.REPEAT_ALL
        else -> PlayMode.IN_ORDER
    }

    fun setPlayMode(mode: PlayMode) {
        val c = controller ?: return
        c.shuffleModeEnabled = mode == PlayMode.SHUFFLE
        c.repeatMode = when (mode) {
            PlayMode.IN_ORDER -> Player.REPEAT_MODE_OFF
            PlayMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            PlayMode.REPEAT_ALL, PlayMode.SHUFFLE -> Player.REPEAT_MODE_ALL // shuffle keeps going through the whole list
        }
        _queueState.value = queueSnapshot(); pushState()
    }

    /** Off -> repeat all -> repeat one -> off, as in Apple Music. */
    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        pushState()
    }

    /** Insert right after the song playing now. Starts playback if nothing is loaded. */
    fun playNext(song: Song) {
        val c = controller ?: return playAll(listOf(song), 0)
        if (c.mediaItemCount == 0) return playAll(listOf(song), 0)
        val at = (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount)
        c.addMediaItem(at, itemOf(song))
        if (queue.size + 1 == c.mediaItemCount) queue = queue.toMutableList().also { it.add(at.coerceAtMost(it.size), song) }
    }

    /** Append to the end of the queue. Starts playback if nothing is loaded. */
    fun addToQueue(song: Song) {
        val c = controller ?: return playAll(listOf(song), 0)
        if (c.mediaItemCount == 0) return playAll(listOf(song), 0)
        c.addMediaItem(itemOf(song))
        if (queue.size + 1 == c.mediaItemCount) queue = queue + song
    }

    /** Window index for each row the Queue shows: play order (shuffled when shuffle is on). */
    @Volatile private var displayOrder: IntArray = IntArray(0)

    /** Current play queue as (mediaId, title, artist) in PLAY ORDER, plus the row being played; empty when nothing is loaded. */
    fun queueSnapshot(): Pair<List<Triple<String, String, String>>, Int> {
        val c = controller ?: return emptyList<Triple<String, String, String>>() to -1
        val order = if (c.shuffleModeEnabled) shuffleOrderOf(c.currentTimeline).takeIf { it.size == c.mediaItemCount } ?: IntArray(c.mediaItemCount) { it }
            else IntArray(c.mediaItemCount) { it }
        displayOrder = order
        val items = order.map { val m = c.getMediaItemAt(it); Triple(m.mediaId, m.mediaMetadata.title?.toString() ?: "", m.mediaMetadata.artist?.toString() ?: "") }
        return items to order.indexOf(c.currentMediaItemIndex)
    }

    /** Moves a queue item; the playing song keeps playing (Media3 moveMediaItem). Only the queue changes, no playlist or file. */
    fun moveQueueItem(from: Int, to: Int) {
        val c = controller ?: return
        if (c.shuffleModeEnabled) return // rows are in shuffled play order; dragging is offered only with shuffle off
        if (from !in 0 until c.mediaItemCount || to !in 0 until c.mediaItemCount || from == to) return
        c.moveMediaItem(from, to)
        if (queue.size == c.mediaItemCount) queue = com.abhi.musicapp.ui.components.moveItem(queue, from, to)
        pushState()
    }

    /** Jump to a queue entry and play it. */
    fun playQueueIndex(index: Int) {
        val c = controller ?: return
        val window = displayOrder.getOrNull(index) ?: index
        if (window !in 0 until c.mediaItemCount) return
        c.seekTo(window, 0L); c.play()
    }

    /** The song loaded this moment ([state] follows up to half a second later). -1 when there is none. */
    fun nowId(): Long = controller?.currentMediaItem?.mediaId?.toLongOrNull() ?: pendingPlay?.let { (l, i) -> l.getOrNull(i)?.id } ?: -1L

    fun hasNext() = controller?.hasNextMediaItem() == true
    /** True when "previous" would only start the first song again. */
    fun atStart() = controller?.let { !it.hasPreviousMediaItem() && it.currentPosition < 4_000 } ?: true
    /** The songs loaded, in the order they play. */
    fun songsInOrder(): List<Song> { val byId = queue.associateBy { it.id }; return queueSnapshot().first.mapNotNull { (id, _, _) -> id.toLongOrNull()?.let { byId[it] } } }
    /** Takes everything after the current song out of the player and returns it in play order. */
    fun cutAfterCurrent(): List<Song> {
        val c = controller ?: return emptyList(); val (rows, at) = queueSnapshot(); val rest = songsInOrder().drop(at + 1); val keep = songsInOrder().take(at + 1)
        if (rows.isEmpty() || rest.isEmpty()) return emptyList()
        if (c.shuffleModeEnabled) { val gone = rest.map { it.id.toString() }.toSet(); for (i in c.mediaItemCount - 1 downTo 0) if (i != c.currentMediaItemIndex && c.getMediaItemAt(i).mediaId in gone) c.removeMediaItem(i) }
        else c.removeMediaItems(c.currentMediaItemIndex + 1, c.mediaItemCount)
        queue = keep
        return rest
    }

    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.seekToPreviousMediaItem()

    fun seekTo(positionMs: Long) = controller?.seekTo(positionMs)

    fun pauseNow() { controller?.pause() }

    /** Playback speed (0.5x..2.0x). Media3 keeps pitch by default. */
    fun setSpeed(speed: Float) { controller?.setPlaybackSpeed(speed.coerceIn(0.5f, 2.0f)); pushState() }

    /**
     * The exact position right now, stamped with this phone's clock (call on the main thread). Group play's host sends
     * this to the other phones. Null when nothing is loaded or the item is not a song from the library.
     */
    fun liveSnapshot(): com.abhi.musicapp.party.PartySnapshot? {
        // The service's own player is in this process: read it directly. The MediaController only gets position updates
        // now and then and estimates in between, which drifted hundreds of ms around play, pause and skip.
        // During a crossfade/AutoMix the fading-in song leads (guests switch to it as the host's fade starts).
        val c: Player = PlaybackService.crossfader?.partySource ?: PlaybackService.exo ?: controller ?: return null
        val item = c.currentMediaItem ?: return null
        val id = item.mediaId.toLongOrNull() ?: return null
        val md = item.mediaMetadata
        return com.abhi.musicapp.party.PartySnapshot(
            trackId = id, title = md.title?.toString().orEmpty(), artist = md.artist?.toString().orEmpty(),
            durationMs = c.duration.coerceAtLeast(0L), positionMs = c.currentPosition.coerceAtLeast(0L),
            playing = c.isPlaying, speed = c.playbackParameters.speed, hostClockMs = android.os.SystemClock.elapsedRealtime(),
            nextTrackId = c.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET }
                ?.let { runCatching { c.getMediaItemAt(it).mediaId.toLongOrNull() }.getOrNull() } ?: -1,
        )
    }

    /** Stop this phone's own player (a Group play guest hears the host's song instead). */
    fun pause() { controller?.pause() }

    /** Stops the music and closes the mini player. The queue is forgotten, so it doesn't come back on the next start. */
    fun cancel() {
        val c = controller ?: return
        queue = emptyList(); pendingPlay = null; failures = 0
        c.stop(); c.clearMediaItems()
        appContext?.let { LastQueue.forget(it) }
        pushState()
    }

    private fun pushState() {
        val c = controller ?: return
        _modes.value = Modes(c.shuffleModeEnabled, c.repeatMode)
        val md = c.currentMediaItem?.mediaMetadata
        _state.value = PlayerUiState(
            title = md?.title?.toString() ?: "",
            artist = md?.artist?.toString() ?: "",
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.coerceAtLeast(0L),
            hasTrack = c.currentMediaItem != null,
            mediaId = c.currentMediaItem?.mediaId?.toLongOrNull() ?: -1L,
            speed = c.playbackParameters.speed,
            mixing = PlaybackService.crossfader?.mixing == true,
        )
    }
}


/**
 * One 100 ms step of a hold-seek (examples below are at 1.0x; they scale with the playback speed). Playing already advances 100 ms per step: forward adds +100 more (net 2x),
 * backward needs -300 (net -2x). Paused: +-200. Returns null when the hold must stop (end reached or duration unknown),
 * so a hold never skips to another track: the target stays 1 s before the end and at 0.
 */
internal fun seekHoldTarget(direction: Int, playing: Boolean, position: Long, duration: Long, speed: Float = 1f): Long? {
    // Net rate is 2x the current playback speed (identical to before at 1.0x): playing already moves 100*speed per step.
    val s = speed.coerceIn(0.5f, 2.0f)
    val step = Math.round(if (direction > 0) (if (playing) 100f * s else 200f * s) else (if (playing) -300f * s else -200f * s)).toLong()
    val maxPos = if (duration > 1000) duration - 1000 else 0L
    if (direction > 0 && position >= maxPos) return null
    return (position + step).coerceIn(0L, maxPos)
}

/** Queue indices (descending, safe to remove in order) after the current item whose folder is hidden. The current item is never listed. */
internal fun upcomingIndicesToRemove(mediaIds: List<String>, currentIndex: Int, folderById: Map<String, String>, hidden: Set<String>): List<Int> =
    (mediaIds.size - 1 downTo currentIndex + 1).filter { i ->
        val f = folderById[mediaIds[i]]
        f != null && f.isNotEmpty() && f in hidden
    }
