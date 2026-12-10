package com.abhi.musicapp.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.ui.reducedMotion
import com.abhi.musicapp.ui.theme.Orangs
import kotlin.math.PI
import kotlin.math.sin

/** Resting bar widths of the Figma "playing" mark: a symmetric stack of horizontal strokes. */
private val REST = floatArrayOf(0.50f, 0.82f, 1.00f, 0.82f, 0.50f)

/**
 * The orange "this one is playing" mark from the Figma Queue and Home rows. While audio plays the strokes breathe
 * slowly out of phase; paused (or with reduced motion) they rest at the Figma shape.
 */
@Composable
fun NowPlayingGlyph(playing: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val color = Orangs
    val still = !playing || reducedMotion()
    // The looping clock exists only while it moves, so a paused row (and every render test) stays idle.
    val phase = if (still) 0f else rememberInfiniteTransition(label = "nowPlaying").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    ).value
    Canvas(modifier.size(size).semantics { contentDescription = if (playing) "Playing" else "Current song, paused" }) {
        val box = this.size.minDimension * 0.75f
        val left = (this.size.width - box) / 2f
        val gap = box / (REST.size - 1)
        val stroke = this.size.minDimension * 0.085f
        REST.forEachIndexed { i, rest ->
            val wobble = if (still) 0f else 0.18f * sin(2f * PI.toFloat() * (phase + i * 0.17f))
            val w = (rest + wobble).coerceIn(0.3f, 1f) * box
            val y = left + i * gap
            val cx = this.size.width / 2f
            drawLine(color, Offset(cx - w / 2f, y), Offset(cx + w / 2f, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}
