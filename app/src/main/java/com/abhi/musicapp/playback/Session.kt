package com.abhi.musicapp.playback

import android.content.Context
import com.abhi.musicapp.library.ListenLog
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.online.OnlineSource
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.VideoQueue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What is being listened to, whatever plays it. Two players do the work: the app's own ([PlayerManager]: songs on the phone
 * and free music) and YouTube's ([VideoQueue]). A list may mix both. It is cut into runs of one kind; the player at work
 * holds its run, [State.before] and [State.after] hold the rest, and at the end of a run the next one takes over.
 *
 * A list ends. Nothing is ever added by itself: when the last song is over the session is [State.done] and it is quiet.
 */
object Session {
    data class State(val before: List<Song> = emptyList(), val after: List<Song> = emptyList(), val video: Boolean = false, val done: Boolean = false,
        /** Stop when the song playing now is over. */ val lastSong: Boolean = false, /** Music heard since the list was started. */ val heardMs: Long = 0L)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    /** Buttons of the YouTube player while it is on screen. */
    @Volatile var control: VideoButtons? = null
    interface VideoButtons { val isPlaying: Boolean; val positionMs: Long; fun pause(); fun resume(); fun again() }
    /** Where the video was when its page was left, so it goes on from there. */
    var videoAt: Pair<Long, Long>? = null
    private var own = false // this object is the one calling playAll

    fun isVideo(s: Song) = isVideo(s.id)
    fun isVideo(id: Long) = OnlineTracks.get(id)?.source == OnlineSource.YOUTUBE

    fun play(songs: List<Song>, at: Int) {
        if (songs.isEmpty()) return
        videoAt = null
        _state.value = State()
        run(songs, at.coerceIn(songs.indices))
    }

    private fun run(all: List<Song>, at: Int) {
        val (from, to) = runAround(all.map { isVideo(it) }, at)
        val part = all.subList(from, to).toList(); val video = isVideo(all[at])
        _state.value = _state.value.copy(before = all.subList(0, from).toList(), after = all.subList(to, all.size).toList(), video = video, done = false)
        if (video) { PlayerManager.pause(); VideoQueue.start(part.mapNotNull { OnlineTracks.get(it.id) }, at - from) }
        else { control?.pause(); own = true; try { PlayerManager.playAll(part, at - from) } finally { own = false } }
    }

    /** The stretch of one kind around [at]: from (included) to (not included). */
    internal fun runAround(kinds: List<Boolean>, at: Int): Pair<Int, Int> {
        var a = at; while (a > 0 && kinds[a - 1] == kinds[at]) a--
        var b = at + 1; while (b < kinds.size && kinds[b] == kinds[at]) b++
        return a to b
    }

    private fun middle(): List<Song> = if (_state.value.video) VideoQueue.state.value.tracks.map { it.toSong() } else PlayerManager.songsInOrder()

    /** Something outside this object gave the app's player a new list (Android Auto, a file opened from the reader). */
    internal fun onPlayAll() { if (!own) { control?.pause(); videoAt = null; _state.value = State() } }
    /** The app's player began to sound while a video was up: a widget, a headset button, a party. */
    internal fun onAudioPlaying() { val s = _state.value; if (s.video) { control?.pause(); _state.value = State() } else if (s.done) _state.value = s.copy(done = false) }

    /** The app's player came to the end of its run. */
    internal fun audioEnded() { if (!_state.value.video) onward() }
    /** A video came to its end. */
    fun videoEnded() {
        val s = _state.value
        when {
            s.lastSong -> finish()
            VideoQueue.state.value.repeat == VideoQueue.Repeat.ONE -> control?.again()
            VideoQueue.hasNext() -> VideoQueue.next()
            else -> onward()
        }
    }
    /** "After this song" was asked for and the app's player has just moved on by itself. True: stop here. */
    internal fun stopHere(): Boolean { val s = _state.value; if (!s.lastSong || s.video) return false; finish(); return true }

    private fun onward() {
        val s = _state.value
        if (s.after.isEmpty() || s.lastSong) { finish(); return }
        val mid = middle(); run(s.before + mid + s.after, s.before.size + mid.size)
    }
    private fun finish() { _state.value = _state.value.copy(done = true, lastSong = false) }

    fun next() {
        val s = _state.value
        if (s.video) { if (VideoQueue.hasNext()) VideoQueue.next() else { control?.pause(); onward() } }
        else if (PlayerManager.hasNext()) PlayerManager.next() else { PlayerManager.pause(); onward() }
    }
    fun previous() {
        val s = _state.value
        if (s.video) { val v = VideoQueue.state.value
            if ((control?.positionMs ?: 0L) > 4_000 || v.index == 0 && s.before.isEmpty()) control?.again() else if (v.index > 0) VideoQueue.previous() else run(s.before + middle() + s.after, s.before.size - 1)
        } else if (PlayerManager.atStart() && s.before.isNotEmpty()) run(s.before + middle() + s.after, s.before.size - 1) else PlayerManager.previous()
    }
    /** Row [i] of the whole list. */
    fun go(i: Int) {
        val s = _state.value; val mid = middle()
        when { i < s.before.size || i >= s.before.size + mid.size -> { val all = s.before + mid + s.after; if (i in all.indices) run(all, i) }
            s.video -> { VideoQueue.go(i - s.before.size); _state.value = s.copy(done = false) }
            else -> { _state.value = s.copy(done = false); PlayerManager.playQueueIndex(i - s.before.size) } }
    }
    /** From the "the end" page: the same list from its first song. */
    fun again() = go(0)

    fun toggle() { if (_state.value.video) control?.let { if (it.isPlaying) it.pause() else it.resume() } else PlayerManager.togglePlayPause() }
    fun pause() { control?.pause(); PlayerManager.pauseNow() }
    fun isPlaying() = if (_state.value.video) control?.isPlaying == true else PlayerManager.state.value.isPlaying
    /** Drag to cancel: the music stops and nothing is loaded any more. */
    fun close() { control?.pause(); VideoQueue.clear(); videoAt = null; _state.value = State(); PlayerManager.cancel() }

    fun stopAfterSong(on: Boolean) { _state.value = _state.value.copy(lastSong = on); if (on) PlaybackService.crossfader?.finishCurrentSong() }

    /** Right after the song playing now. */
    fun playNext(song: Song) {
        val s = _state.value; val mid = middle()
        when {
            mid.isEmpty() || s.done -> play(listOf(song), 0)
            isVideo(song) == s.video -> if (s.video) OnlineTracks.get(song.id)?.let { VideoQueue.insertNext(it) } else PlayerManager.playNext(song)
            else -> { // the other kind: this run now ends with the current song
                val rest = if (s.video) VideoQueue.cutAfterCurrent().map { it.toSong() } else PlayerManager.cutAfterCurrent()
                _state.value = s.copy(after = listOf(song) + rest + s.after)
            }
        }
    }
    fun addToQueue(song: Song) {
        val s = _state.value; val mid = middle()
        when {
            mid.isEmpty() || s.done -> play(listOf(song), 0)
            s.after.isEmpty() && isVideo(song) == s.video -> if (s.video) OnlineTracks.get(song.id)?.let { VideoQueue.append(it) } else PlayerManager.addToQueue(song)
            else -> _state.value = s.copy(after = s.after + song)
        }
    }

    /** Shuffle and repeat work on lists of one kind; a mixed list is shuffled when it is started. */
    fun oneKind() = _state.value.before.isEmpty() && _state.value.after.isEmpty()

    private var lastTick = 0L
    /** About once a second, from whoever plays: adds what was heard since the last time. [now] is a clock that never jumps. */
    fun heard(now: Long, playing: Boolean) {
        if (playing && lastTick > 0L) { val s = _state.value; _state.value = s.copy(heardMs = s.heardMs + (now - lastTick).coerceIn(0L, 3_000L)) }
        lastTick = if (playing) now else 0L
    }
    /** The YouTube page's own tick: videos are written to the listening history here, the service does it for the rest. */
    fun videoTick(c: Context, now: Long) {
        if (!_state.value.video) return
        heard(now, isPlaying()); VideoQueue.state.value.now?.let { ListenLog.tick(c, now, isPlaying(), it.id, it.title, it.artist) }
    }
    internal fun resetForTest() { control = null; videoAt = null; _state.value = State(); VideoQueue.clear() }
}
