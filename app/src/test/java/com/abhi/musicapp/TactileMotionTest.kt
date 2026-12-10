package com.abhi.musicapp

import androidx.compose.ui.geometry.Offset
import com.abhi.musicapp.ui.components.playPauseQuads
import com.abhi.musicapp.ui.screens.dialNotchCrossed
import com.abhi.musicapp.ui.screens.releaseLanding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TactileMotionTest {

    @Test fun pauseIsTwoUprightBars() {
        val (l, r) = playPauseQuads(0f)
        assertEquals(listOf(Offset(0.10f, 0f), Offset(0.40f, 0f), Offset(0.40f, 1f), Offset(0.10f, 1f)), l)
        assertEquals(listOf(Offset(0.60f, 0f), Offset(0.90f, 0f), Offset(0.90f, 1f), Offset(0.60f, 1f)), r)
    }

    @Test fun playHalvesMeetAndPointRight() {
        val (l, r) = playPauseQuads(1f)
        // The two halves share the split edge, so the triangle has no seam.
        assertEquals(l[1], r[0]); assertEquals(l[2], r[3])
        // The tip is a single point at the right, vertically centred.
        assertEquals(Offset(1f, 0.5f), r[1]); assertEquals(r[1], r[2])
    }

    @Test fun morphMidpointLiesBetweenShapes() {
        val mid = playPauseQuads(0.5f)[1][1]
        assertEquals((0.90f + 1f) / 2f, mid.x, 1e-5f)
        assertEquals(0.25f, mid.y, 1e-5f)
    }

    @Test fun notchFiresOnAnchorCrossingOnly() {
        assertFalse(dialNotchCrossed(0.10f, 0.11f))           // inside one 15-degree step
        assertTrue(dialNotchCrossed(0.40f, 0.43f))            // crosses 10/24
        assertTrue(dialNotchCrossed(0.43f, 0.40f))            // and back
        assertTrue(dialNotchCrossed(0.01f, 0f))               // reaches the start
        assertFalse(dialNotchCrossed(0f, 0f))                 // held at the start: no repeat buzz
        assertTrue(dialNotchCrossed(0.99f, 1f))               // reaches the end
        assertFalse(dialNotchCrossed(1f, 1f))
    }

    @Test fun releaseCarriesAFlickButNotFar() {
        assertEquals(0.5f, releaseLanding(0.5f, emptyList()), 0f)
        // Slow drag: tiny carry.
        val slow = releaseLanding(0.5f, listOf(0L to 0.49f, 100L to 0.5f))
        assertEquals(0.5f + 0.1f * 0.08f, slow, 1e-4f)
        // Fast flick: capped at 2% of the track.
        assertEquals(0.52f, releaseLanding(0.5f, listOf(0L to 0.3f, 50L to 0.5f)), 1e-5f)
        // Never past either end.
        assertEquals(1f, releaseLanding(0.995f, listOf(0L to 0.9f, 50L to 0.995f)), 0f)
    }
}
