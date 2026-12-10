package com.abhi.musicapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.ui.components.FerrofluidPool
import com.abhi.musicapp.ui.components.ferroTargets
import com.abhi.musicapp.ui.theme.MusicAppTheme
import com.abhi.musicapp.ui.theme.Palette
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w600dp-h300dp")
class FerrofluidRenderTest {
    @get:Rule val rule = createComposeRule()

    @Test fun quietMusicKeepsASmoothDrop() {
        // Quiet music: no arm rises (the body may breathe a little).
        assertTrue(ferroTargets(FloatArray(48) { 0.1f }, 0f).take(5).all { it == 0f })
        assertTrue(ferroTargets(null, 0f).all { it == 0f })
    }

    @Test fun bassRaisesTheCentreArmFirst() {
        val t = ferroTargets(FloatArray(48) { if (it < 10) 0.55f else 0f }, 0f)
        assertTrue(t[0] > 0f)
        assertTrue("the centre arm follows the bass, the low side arms follow higher bands", t[0] > t[3])
        assertEquals(6, t.size)
    }

    @Test fun armsHaveRoundTipsNotNeedles() {
        val s = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f)
        fun r(d: Float) = com.abhi.musicapp.ui.components.ferroRadius(-1.57f + d, s)
        val tipSlope = r(0f) - r(0.05f)
        val flankSlope = r(0.3f) - r(0.35f)
        assertTrue("tip ($tipSlope) should be much flatter than the flank ($flankSlope)", tipSlope < flankSlope * 0.3f)
    }

    /** Rest, mid and a hard hit, side by side (static: no frame clock, so spikes sit at their targets). */
    @Test fun ferrofluidStates() {
        val states = listOf(0f to 0f, 0.45f to 0.2f, 0.9f to 1f)
        rule.setContent {
            MusicAppTheme {
                Row(Modifier.background(Palette.bg)) {
                    states.forEach { (bass, beat) ->
                        Box(Modifier.size(164.dp).clip(CircleShape)) {
                            FerrofluidPool(levels = { FloatArray(48) { if (it < 10) bass else bass * 0.5f } }, tick = null, beat = { beat })
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/ferrofluid_states.png")
    }
}
