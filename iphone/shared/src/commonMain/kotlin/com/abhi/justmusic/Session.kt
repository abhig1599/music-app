package com.abhi.justmusic

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One song. [uri] is a file or web address the phone's own player can open; [art] is the cover inside the file, if any. */
class Song(val id: Long, val title: String, val artist: String, val uri: String, val durationMs: Long = 0L, val art: ByteArray? = null)

/** The part that makes sound, and shows the song on the lock screen. Each phone has its own; everything else is shared. */
interface Deck {
    val playing: Boolean
    val positionMs: Long
    val durationMs: Long
    /** The loaded song can't be played: a broken file, or a kind the phone doesn't know. */
    val failed: Boolean get() = false
    var onEnded: () -> Unit
    fun load(song: Song)
    fun play()
    fun pause()
    fun seek(ms: Long)
    fun stop()
    /** What the lock screen and headphone buttons do. */
    fun remote(session: Session) {}
}

data class Playing(val songs: List<Song> = emptyList(), val index: Int = 0, val on: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, /** The last song has ended. */ val done: Boolean = false) {
    val song: Song? get() = songs.getOrNull(index)
}

/** What is playing and what comes next. The music stops when the list does. */
class Session(private val deck: Deck, private val scope: CoroutineScope) {
    private val s = MutableStateFlow(Playing())
    val state: StateFlow<Playing> = s.asStateFlow()
    private var clock: Job? = null

    init { deck.onEnded = ::ended; deck.remote(this) }

    fun play(songs: List<Song>, at: Int = 0) { if (songs.isEmpty()) return; s.value = Playing(songs, at.coerceIn(songs.indices)); start() }
    fun go(index: Int) { if (index !in s.value.songs.indices) return; s.value = s.value.copy(index = index, done = false); start() }

    private fun start() {
        val song = s.value.song ?: return
        deck.load(song); deck.play()
        s.value = s.value.copy(on = true, positionMs = 0L, durationMs = song.durationMs, done = false)
        watch()
    }

    fun resume() { if (s.value.song == null) return; if (s.value.done) return go(0); deck.play(); s.value = s.value.copy(on = true); watch() }
    fun pause() { deck.pause(); read() }
    fun toggle() { if (s.value.on) pause() else resume() }
    fun next() { val n = s.value; if (n.index < n.songs.lastIndex) go(n.index + 1) else ended() }
    /** Back to the start of this song, or to the one before when it has only just begun. */
    fun previous() { val n = s.value; if (deck.positionMs > RESTART_MS || n.index == 0) seek(0L) else go(n.index - 1) }
    fun seek(ms: Long) { if (s.value.song == null || s.value.done) return; val to = ms.coerceIn(0L, s.value.durationMs.coerceAtLeast(0L)); deck.seek(to); s.value = s.value.copy(positionMs = to) }
    fun close() { clock?.cancel(); deck.stop(); s.value = Playing() }

    private fun ended() {
        val n = s.value; if (n.song == null || n.done) return
        if (n.index < n.songs.lastIndex) go(n.index + 1) else { clock?.cancel(); deck.pause(); s.value = n.copy(on = false, positionMs = 0L, done = true) }
    }

    /** The phone can pause the music by itself (a call, headphones pulled out), so what is shown is always asked of the deck. */
    private fun watch() { clock?.cancel(); clock = scope.launch { while (isActive) { delay(TICK_MS); read() } } }
    private fun read() {
        if (s.value.done) return
        if (deck.failed) return ended() // on to the next one, instead of standing at 0:00
        s.value = s.value.copy(on = deck.playing, positionMs = deck.positionMs, durationMs = deck.durationMs.takeIf { it > 0 } ?: s.value.durationMs)
    }

    companion object { const val RESTART_MS = 3_000L; const val TICK_MS = 250L }
}
