package com.abhi.justmusic

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Draws the real screens at the size of an iPhone 16 and uses them. Pictures: build/screens. */
class ScreensTest {
    private val own = listOf("Monsoon Radio" to "Kabir & June", "Glass Garden" to "Lune", "Copper Sky" to "Noor").mapIndexed { i, (t, a) -> Song(-4L - i, t, a, "", 200_000L) }
    private val songs = Tunes.all { it } + own + Song(7L, "A file without a cover", "", "", 100_000L)
    private val deck = FakeDeck(); private val scope = CoroutineScope(Dispatchers.Unconfined); private val session = Session(deck, scope)
    private var clock = 0L

    private fun scene(dark: Boolean, w: Int = 393, h: Int = 852, body: ImageComposeScene.() -> Unit) {
        val s = ImageComposeScene(w * 2, h * 2, Density(2f)) { App(Phone(session, today = { "thursday evening" }, songs = { songs }, wave = { Waves.drawn(-41) }), dark = dark) }
        try { s.settle(); s.body() } finally { s.close(); scope.cancel() }
    }
    private fun ImageComposeScene.settle() { repeat(45) { clock += 33_000_000; render(clock); Thread.sleep(12) } }
    private fun ImageComposeScene.tap(x: Int, y: Int) { val o = Offset(x * 2f, y * 2f); sendPointerEvent(PointerEventType.Press, o); clock += 30_000_000; render(clock); sendPointerEvent(PointerEventType.Release, o); settle() }
    private fun ImageComposeScene.shot(name: String) { clock += 33_000_000; val f = File("build/screens/$name.png"); f.parentFile.mkdirs(); f.writeBytes(render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes); assertTrue(f.length() > 20_000, "$name is empty") }

    @Test fun homeAndPlayer() = scene(true) {
        shot("home"); tap(80, 250); assertEquals(-1L, deck.loaded?.id, "a tap on the mix plays it"); assertTrue(deck.playing)
        deck.positionMs = 14_000; Thread.sleep(300); settle(); shot("player")
        tap(196, 656); assertTrue(!deck.playing, "the big button pauses"); tap(196, 656); assertTrue(deck.playing)
        tap(275, 656); assertEquals(-2L, deck.loaded?.id, "next"); settle(); shot("player_next")
        tap(32, 25); shot("home_playing"); tap(355, 820); assertTrue(!deck.playing, "the button under Home pauses")
    }
    @Test fun light() = scene(false) { shot("home_light"); tap(80, 250); deck.positionMs = 20_000; Thread.sleep(300); settle(); shot("player_light") }
    @Test fun smallPhone() = scene(true, 320, 568) { shot("home_small"); tap(80, 250); shot("player_small") }
}
