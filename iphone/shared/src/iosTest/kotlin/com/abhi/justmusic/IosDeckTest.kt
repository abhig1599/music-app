@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.abhi.justmusic

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.MainScope
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSThread
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.Foundation.writeToFile
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** On the iPhone simulator, with the real player. */
class IosDeckTest {
    private fun wait(s: Double) = NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(s))
    private fun until(s: Double, ok: () -> Boolean): Boolean { var left = s; while (left > 0 && !ok()) { wait(0.1); left -= 0.1 }; return ok() }

    /** A tone that is quiet in its first half and loud in its second. */
    private fun tone(name: String, seconds: Int): Song {
        val rate = 22_050; val n = rate * seconds; val b = ByteArray(44 + n * 2)
        fun put(at: Int, v: Int, bytes: Int) { for (i in 0 until bytes) b[at + i] = (v shr (8 * i)).toByte() }
        "RIFF".encodeToByteArray().copyInto(b, 0); put(4, 36 + n * 2, 4); "WAVEfmt ".encodeToByteArray().copyInto(b, 8); put(16, 16, 4); put(20, 1, 2); put(22, 1, 2); put(24, rate, 4); put(28, rate * 2, 4); put(32, 2, 2); put(34, 16, 2); "data".encodeToByteArray().copyInto(b, 36); put(40, n * 2, 4)
        for (i in 0 until n) put(44 + i * 2, (sin(2 * PI * 440 * i / rate) * if (i < n / 2) 800 else 12_000).toInt(), 2)
        val path = NSTemporaryDirectory() + name; assertTrue(b.data().writeToFile(path, true)); return IosSongs.read(path)
    }

    @Test fun readsAFile() { val s = tone("Mori - Night Drive.wav", 3); assertEquals("Night Drive", s.title); assertEquals("Mori", s.artist); assertTrue(s.durationMs in 2_900..3_100, "length ${s.durationMs}") }
    @Test fun measuresTheWave() = runBlocking { val w = assertNotNull(IosSongs.measure(tone("wave.wav", 4))); assertTrue(w[30] < 0.3f && w[200] > 0.8f, "quiet ${w[30]} loud ${w[200]}") }
    /** Only Apple's player, without the queue around it. */
    @Test fun theDeckPlays() {
        val d = IosDeck(); d.load(tone("deck.wav", 20)); d.play()
        assertTrue(until(20.0) { d.positionMs > 500 }, "it should play. ${d.about()}, main thread ${NSThread.isMainThread}")
        d.pause(); wait(0.5); val at = d.positionMs; wait(0.8); assertEquals(at, d.positionMs, "it should stand still. ${d.about()}")
        d.seek(12_000); assertTrue(until(10.0) { d.positionMs in 11_900..12_500 }, "it should jump. ${d.about()}"); d.stop()
    }
    @Test fun theQueueGoesOn() {
        val d = IosDeck(); val s = Session(d, MainScope()); s.play(listOf(tone("one.wav", 3), tone("two.wav", 30))); fun say() = "queue ${s.state.value.let { "${it.index} on ${it.on} at ${it.positionMs}" }}; ${d.about()}"
        assertTrue(until(20.0) { s.state.value.positionMs > 500 }, "the time should move. ${say()}")
        s.pause(); assertTrue(!s.state.value.on, "paused. ${say()}"); s.resume()
        assertTrue(until(20.0) { s.state.value.index == 1 && s.state.value.positionMs > 300 }, "the next song should come by itself. ${say()}")
        s.seek(20_000); assertTrue(until(10.0) { s.state.value.positionMs in 20_000..24_000 }, "seek. ${say()}"); s.close()
    }
}
