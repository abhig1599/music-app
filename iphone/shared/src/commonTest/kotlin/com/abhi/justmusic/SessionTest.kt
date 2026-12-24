package com.abhi.justmusic

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A deck without sound: remembers what it was asked to do. */
class FakeDeck : Deck {
    override var playing = false; override var positionMs = 0L; override var durationMs = 0L; override var onEnded: () -> Unit = {}
    var broken = emptySet<Long>(); override val failed get() = loaded?.id in broken
    var loaded: Song? = null; val loads = mutableListOf<Long>()
    override fun load(song: Song) { loaded = song; loads += song.id; positionMs = 0; durationMs = song.durationMs; playing = false }
    override fun play() { playing = true }
    override fun pause() { playing = false }
    override fun seek(ms: Long) { positionMs = ms }
    override fun stop() { playing = false; loaded = null }
    fun end() { positionMs = durationMs; playing = false; onEnded() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTest {
    private val songs = List(3) { Song(it + 1L, "Song $it", "Someone", "file:///$it", 100_000L) }
    private fun check(body: TestScope.(Session, FakeDeck) -> Unit) = runTest { val d = FakeDeck(); body(Session(d, backgroundScope), d) }

    @Test fun playsTheChosenSong() = check { s, d -> s.play(songs, 1); assertEquals(2L, d.loaded?.id); assertTrue(d.playing); assertTrue(s.state.value.on); assertEquals(1, s.state.value.index) }
    @Test fun nothingToPlay() = check { s, d -> s.play(emptyList()); assertNull(d.loaded); s.toggle(); s.next(); s.seek(5); assertFalse(s.state.value.on) }
    @Test fun goesOnByItself() = check { s, d -> s.play(songs); d.end(); assertEquals(1, s.state.value.index); assertTrue(d.playing); assertEquals(listOf(1L, 2L), d.loads) }
    @Test fun stopsWhenTheListDoes() = check { s, d -> s.play(songs, 2); d.end(); assertTrue(s.state.value.done); assertFalse(s.state.value.on); assertFalse(d.playing); assertEquals(listOf(3L), d.loads) }
    @Test fun playAfterTheEndStartsAgain() = check { s, d -> s.play(songs, 2); d.end(); s.toggle(); assertEquals(0, s.state.value.index); assertTrue(s.state.value.on); assertFalse(s.state.value.done) }
    @Test fun nextOnTheLastSongEnds() = check { s, d -> s.play(songs, 2); s.next(); assertTrue(s.state.value.done); assertFalse(d.playing) }
    @Test fun previousRestartsFirst() = check { s, d -> s.play(songs, 1); d.positionMs = 9_000; s.previous(); assertEquals(1, s.state.value.index); assertEquals(0L, d.positionMs); s.previous(); assertEquals(0, s.state.value.index) }
    @Test fun seekStaysInside() = check { s, d -> s.play(songs); s.seek(500_000); assertEquals(100_000L, d.positionMs); s.seek(-4); assertEquals(0L, d.positionMs) }
    @Test fun timeMovesOnScreen() = check { s, d -> s.play(songs); d.positionMs = 1_234; advanceTimeBy(300); assertEquals(1_234L, s.state.value.positionMs) }
    /** A call or pulled-out headphones: the phone pauses, and the button has to show it. */
    @Test fun noticesWhenThePhonePauses() = check { s, d -> s.play(songs); d.playing = false; advanceTimeBy(300); assertFalse(s.state.value.on); s.toggle(); assertTrue(d.playing); assertTrue(s.state.value.on) }
    @Test fun skipsWhatCannotBePlayed() = check { s, d -> d.broken = setOf(1L, 2L); s.play(songs); advanceTimeBy(600); assertEquals(3L, d.loaded?.id); assertTrue(s.state.value.on) }
    @Test fun allBrokenEnds() = check { s, d -> d.broken = setOf(1L, 2L, 3L); s.play(songs); advanceTimeBy(2_000); assertTrue(s.state.value.done); assertFalse(s.state.value.on); assertEquals(listOf(1L, 2L, 3L), d.loads) }
    @Test fun closeForgetsAll() = check { s, d -> s.play(songs); s.close(); assertNull(s.state.value.song); assertNull(d.loaded) }

    @Test fun waves() {
        assertTrue(Waves.drawn(5).contentEquals(Waves.drawn(5))); assertEquals(Waves.BARS, Waves.drawn(5).size); assertTrue(Waves.drawn(9).all { it in 0f..1f })
        assertNull(Waves.shape(DoubleArray(240), IntArray(240) { 10 }))
        val w = assertNotNull(Waves.shape(DoubleArray(240) { if (it < 120) 0.1 else 10.0 }, IntArray(240) { 10 })); assertTrue(w[10] < 0.2f && w[200] > 0.9f)
    }
    @Test fun words() { assertEquals("0:07", clock(7_900)); assertEquals("61:05", clock(3_665_000)); assertEquals("0:00", clock(-5)); assertEquals("thursday evening", partOfDay("Thursday", 20)); assertEquals("friday night", partOfDay("Friday", 3)) }
}
