package com.abhi.musicapp.analysis

import kotlin.math.*

/** Experimental analysis only, never called by playback. Beat positions are not phrase boundaries; bar
 * position is tagged only when BarPhaseAnalyzer finds clear accent evidence, otherwise barPhase is null. */
data class BeatGrid(val timesSeconds: List<Float>, val confidence: Float, val bpm: Float?, val barPhase: BarPhaseAnalyzer.BarPhase? = null)

object BeatGridAnalyzer {
    /** Debug probe hook: receives the reason a grid was rejected. Null in normal use. */
    @Volatile internal var why: ((String) -> Unit)? = null
    private const val HOP = 256
    private const val WIN = 1024
    fun analyze(samples: FloatArray, sampleRate: Int): BeatGrid {
        if (sampleRate <= 0 || samples.any { !it.isFinite() }) return BeatGrid(emptyList(), 0f, null).also { why?.invoke("exit 1") }
        val tempo = TempoAnalyzer.analyze(samples, sampleRate)
        val bpm = tempo.bpm ?: return BeatGrid(emptyList(), 0f, null).also { why?.invoke("exit 2") }
        if (sampleRate <= 0 || samples.size < sampleRate * 8) return BeatGrid(emptyList(), 0f, null).also { why?.invoke("exit 3") }
        // A single global grid must not bridge incompatible local tempi with invented beats.
        // Local BPM checks do not prove phase accuracy, but reject obvious variable-tempo passages.
        // Short-slice tempo estimates often land on a musical relative of the true tempo (half, double, 2/3, 3/2:
        // triplet feel, half-time), so those count as agreeing. A song is variable-tempo only when at least two
        // slices, and a third of them, disagree (a single odd slice used to reject nearly every real song).
        val span = sampleRate * 10
        if (samples.size >= span * 2) {
            var start = 0; var judged = 0; var disagree = 0
            while (start + span <= samples.size) {
                val local = TempoAnalyzer.analyze(samples.copyOfRange(start, start + span), sampleRate)
                if (local.bpm != null && local.confidence >= .5f) {
                    judged++
                    val gap = MUSICAL_RATIOS.minOf { abs(local.bpm * it / bpm - 1f) }
                    if (gap > .06f) disagree++
                }
                start += span / 2
            }
            if (disagree >= 2 && disagree * 3 >= judged) return BeatGrid(emptyList(), 0f, bpm).also { why?.invoke("exit 4") }
        }
        val frames = (samples.size - WIN) / HOP + 1
        val envelope = FloatArray(frames)
        var previous = 0f
        for (i in envelope.indices) {
            var energy = 0.0
            for (j in 0 until WIN) { val v = samples[i * HOP + j]; if (!v.isFinite()) return BeatGrid(emptyList(), 0f, null); energy += v * v }
            val rms = sqrt(energy / WIN).toFloat()
            envelope[i] = max(0f, rms - previous); previous = rms
        }
        val peak = envelope.maxOrNull() ?: 0f
        if (peak < 1e-6f) return BeatGrid(emptyList(), 0f, null).also { why?.invoke("exit 5") }
        // Scale onsets by a typical loud onset (95th percentile), not the single loudest spike: one big hit used to
        // make every other beat look like noise, and the grid found no end beat on most real songs.
        val ref = envelope.copyOf().also { it.sort() }.let { it[((it.size - 1) * 0.95f).toInt()] }.coerceAtLeast(peak * 0.02f)
        val fps = sampleRate.toFloat() / HOP
        val period = 60f * fps / bpm
        val score = FloatArray(frames)
        val back = IntArray(frames) { -1 }
        for (i in 0 until frames) {
            var best = 0f; var predecessor = -1
            val from = max(0, i - (period * 1.5f).roundToInt())
            val until = i - (period * .65f).roundToInt()
            if (until >= from) for (j in from..until) {
                val penalty = 8f * ln((i - j) / period).pow(2)
                val candidate = score[j] - penalty
                if (candidate > best) { best = candidate; predecessor = j }
            }
            score[i] = min(envelope[i] / ref, 3f) + best
            back[i] = predecessor
        }
        // End on an onset in the final two periods; a song that fades out has none there, so then take the best
        // path end within the last four periods (the path still runs through the real beats before the fade).
        val start = max(0, frames - (period * 2).roundToInt())
        val end = (start until frames).filter { envelope[it] >= ref * .3f }.maxByOrNull { score[it] }
            ?: (max(0, frames - (period * 4).roundToInt()) until frames).maxByOrNull { score[it] }
            ?: return BeatGrid(emptyList(), 0f, bpm).also { why?.invoke("exit no-end") }
        val path = ArrayList<Int>(); var i = end
        while (i >= 0) { path.add(i); i = back[i] }
        path.reverse()
        if (path.size < 8) return BeatGrid(emptyList(), 0f, bpm).also { why?.invoke("exit path=${path.size} frames=$frames period=$period") }
        // Energy-rise frames lead the physical onset because windows look ahead. Estimate actual onset inside each window.
        val times = path.map { frame ->
            val lo = frame * HOP
            val hi = min(samples.size, lo + WIN)
            var maximum = 0f
            for (j in lo until hi) maximum = max(maximum, abs(samples[j]))
            val onset = (lo until hi).firstOrNull { abs(samples[it]) >= maximum * .2f } ?: lo
            onset.toFloat() / sampleRate
        }
        val support = path.count { envelope[it] >= ref * .3f }.toFloat() / path.size
        val intervals = times.zipWithNext { a, b -> b - a }
        val target = 60f / bpm
        val error = intervals.map { abs(it / target - 1f) }.average().toFloat()
        // Confidence of THIS grid: how many beats sit on real onsets and how evenly they are spaced. The global tempo
        // confidence only nudges it (it was a hard cap, which rejected clean grids in songs with soft tempo peaks).
        val gridQuality = support * (1f - error.coerceIn(0f, 1f))
        val confidence = (0.75f * gridQuality + 0.25f * tempo.confidence).coerceIn(0f, 1f)
        if (confidence < .6f) why?.invoke("low confidence support=${"%.2f".format(support)} error=${"%.3f".format(error)}")
        return if (confidence >= .6f) BeatGrid(times, confidence, bpm, BarPhaseAnalyzer.analyze(samples, sampleRate, times)) else BeatGrid(emptyList(), confidence, bpm)
    }
    /** Tempo relatives that a short slice may report for the same music. */
    private val MUSICAL_RATIOS = floatArrayOf(.5f, 2f / 3f, 1f, 1.5f, 2f)
}
