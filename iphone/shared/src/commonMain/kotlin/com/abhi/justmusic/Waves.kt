package com.abhi.justmusic

import kotlin.math.sqrt
import kotlin.random.Random

/** The shape of a song, as in the Android app (playback/Waveforms.kt): the same bars, stretched the same way. */
object Waves {
    const val BARS = 240

    /** Loudness per bar, stretched so that quiet and loud parts of this song can be told apart by eye. */
    fun shape(sum: DoubleArray, count: IntArray): FloatArray? {
        val v = DoubleArray(sum.size) { if (count[it] == 0) 0.0 else sqrt(sum[it] / count[it]) }
        for (i in 1 until v.size) if (count[i] == 0) v[i] = v[i - 1]
        val order = v.sorted(); val top = order[(order.size * 0.98).toInt().coerceAtMost(order.size - 1)]; if (top < 1e-5) return null
        val low = order[(order.size * 0.05).toInt()] * 0.7
        return FloatArray(v.size) { val x = ((v[it] - low) / (top - low)).coerceIn(0.0, 1.0); (0.06 + 0.94 * x * sqrt(x)).toFloat() }
    }

    /** A pattern for a song that can't be measured: always the same for the same song. */
    fun drawn(seed: Long): FloatArray {
        val r = Random(seed * 31 + 7); val parts = List(9) { 0.3f + 0.6f * r.nextFloat() }
        return FloatArray(BARS) { i ->
            val x = i * (parts.size - 1f) / BARS; val k = x.toInt(); val level = parts[k] + (parts[k + 1] - parts[k]) * (x - k)
            ((0.35f + 0.65f * r.nextFloat()) * level * minOf(1f, i / 8f, (BARS - i) / 10f)).coerceIn(0.05f, 1f)
        }
    }
}

fun clock(ms: Long): String { val s = ms.coerceAtLeast(0) / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }
