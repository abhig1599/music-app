package com.abhi.musicapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.abhi.musicapp.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Directions of the five tendrils (radians, 0 = right, -PI/2 = up): one tall arm up the middle, two beside it and two
 * lower ones, unevenly spaced so the shape never looks like a badge.
 */
internal val FERRO_ARMS = floatArrayOf(-1.57f, -2.30f, -0.80f, -3.05f, 0.05f)
/** Share of the reach each arm can take: the centre arm is tallest. */
private val ARM_REACH = floatArrayOf(1.0f, 0.78f, 0.84f, 0.55f, 0.6f)
/** Which slice of the spectrum drives each arm (fractions of the band list). */
private val ARM_BANDS = arrayOf(0f to 0.12f, 0.08f to 0.25f, 0.18f to 0.4f, 0.35f to 0.6f, 0.5f to 0.85f)

/**
 * Targets for the springs: [0..4] arm heights 0..1, [5] body swell 0..1. Quiet music leaves a smooth drop (each arm
 * has a threshold, like real ferrofluid that only peaks past a critical field); bass and beats raise the arms.
 */
internal fun ferroTargets(levels: FloatArray?, beat: Float): FloatArray {
    fun avg(from: Float, to: Float): Float {
        if (levels == null || levels.isEmpty()) return 0f
        val lo = (from * levels.size).toInt(); val hi = (to * levels.size).toInt().coerceAtLeast(lo + 1)
        var s = 0f; for (k in lo until hi) s += levels[k.coerceIn(0, levels.size - 1)]; return s / (hi - lo)
    }
    val b = beat.coerceIn(0f, 1f)
    val out = FloatArray(FERRO_ARMS.size + 1)
    for (i in FERRO_ARMS.indices) {
        val (lo, hi) = ARM_BANDS[i]
        val drive = avg(lo, hi) * (if (i == 0) 1f else 0.9f) + 0.35f * b * (if (i == 0) 1f else 0.6f)
        out[i] = ((drive - 0.18f) / 0.6f).coerceIn(0f, 1f) * ARM_REACH[i]
    }
    out[FERRO_ARMS.size] = (avg(0f, 0.15f) * 0.6f + 0.5f * b).coerceIn(0f, 1f)
    return out
}

/** Liquid springs: arms ~3.2 Hz, lightly damped (they surge, overshoot a little and sag back); the body bounces faster. */
internal class FerroSprings(n: Int) {
    val x = FloatArray(n)
    private val v = FloatArray(n)
    private var last = Long.MIN_VALUE
    fun step(target: FloatArray, nowNs: Long): FloatArray {
        if (last == Long.MIN_VALUE) { last = nowNs; return x }
        var dt = ((nowNs - last) / 1e9f).coerceIn(0f, 0.1f)
        last = nowNs
        while (dt > 0f) {
            val s = minOf(dt, 0.004f); dt -= s
            for (i in x.indices) {
                val body = i == x.size - 1
                val w = 2f * PI.toFloat() * (if (body) 5f else 3.2f); val z = if (body) 0.35f else 0.48f
                val a = w * w * (target[i] - x[i]) - 2f * z * w * v[i]
                v[i] += a * s; x[i] = (x[i] + v[i] * s).coerceIn(-0.2f, 1.3f)
            }
        }
        return x
    }
}

/**
 * Radius of the blob at angle [t] (fraction of the disc radius): a round body plus five smooth, round-tipped arms.
 * Each arm is a cos^3 bump, so its tip is rounded and its base flows into the body (no needles).
 */
internal fun ferroRadius(t: Float, state: FloatArray): Float {
    val swell = state[FERRO_ARMS.size].coerceIn(-0.2f, 1.3f)
    var r = 0.40f + 0.04f * swell
    for (i in FERRO_ARMS.indices) {
        var d = abs(t - FERRO_ARMS[i]); if (d > PI) d = (2 * PI).toFloat() - d
        val w = 0.52f
        if (d < w) r += 0.48f * state[i].coerceAtLeast(0f) * cos(PI.toFloat() / 2f * d / w).pow(3)
    }
    return r.coerceAtMost(0.92f)
}

/**
 * Ferrofluid centre, after the "symbiote" dancing-ferrofluid speakers: one solid blob (no dish, no gloss) in the
 * theme's accent while playing and a soft grey when paused. While playing it is never still: the body breathes,
 * the arms sway and slowly drift round, and the music pushes them out (bass the tall centre arm, higher bands the
 * side arms) with liquid springs. Paused, it eases back to a round drop. Without [tick] (fixtures, reduced motion)
 * it is drawn at rest-plus-audio targets with no idle motion.
 */
@Composable
fun FerrofluidPool(levels: (() -> FloatArray?)?, tick: State<Long>?, beat: (() -> Float)? = null, isPlaying: Boolean = true) {
    val springs = remember { FerroSprings(FERRO_ARMS.size + 1) }
    val color by androidx.compose.animation.animateColorAsState(
        if (isPlaying) com.abhi.musicapp.ui.theme.Orangs else Palette.inkMuted.copy(alpha = 0.55f),
        androidx.compose.animation.core.tween(420), label = "ferroColour",
    )
    val start = remember { System.nanoTime() }
    Canvas(Modifier.fillMaxSize()) {
        tick?.value
        val sec = if (tick == null) 0f else ((System.nanoTime() - start) / 1e9).toFloat()
        val live = tick != null && isPlaying
        val targets = ferroTargets(levels?.invoke(), beat?.invoke() ?: 0f)
        if (live) for (i in FERRO_ARMS.indices) {
            // Idle life: every arm sways on its own slow rhythm so the blob keeps moving between beats.
            targets[i] = (targets[i] + 0.10f + 0.08f * sin(sec * (1.3f + 0.37f * i) + i * 1.9f)).coerceIn(0f, 1.1f)
        }
        if (live) targets[FERRO_ARMS.size] += 0.12f * sin(sec * 2.1f)
        val state = if (tick == null) targets else springs.step(targets, System.nanoTime())
        // Arms slowly drift round the body while playing.
        val drift = if (live) 0.22f * sin(sec * 0.35f) else 0f
        drawFerrofluid(state, color, drift)
    }
}

internal fun DrawScope.drawFerrofluid(state: FloatArray, color: Color, drift: Float = 0f) {
    val c = center
    val R = size.minDimension / 2f
    val swell = state[FERRO_ARMS.size]
    val origin = Offset(c.x, c.y + R * (0.06f - 0.05f * swell))
    val stretch = 1f + 0.06f * swell
    val path = Path()
    val n = 144
    for (k in 0..n) {
        val t = (-PI + 2 * PI * k / n).toFloat()
        val rr = ferroRadius(t - drift, state) * R
        val x = origin.x + rr * cos(t)
        val y = origin.y + rr * sin(t) * stretch
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}
