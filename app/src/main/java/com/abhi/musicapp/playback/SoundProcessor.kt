package com.abhi.musicapp.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Playback choices from Settings > Sound. All off by default except finding lyrics. */
object SoundPrefs {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("sound", Context.MODE_PRIVATE)
    fun evenVolume(c: Context) = p(c).getBoolean("even_volume", false)
    fun setEvenVolume(c: Context, on: Boolean) { p(c).edit().putBoolean("even_volume", on).apply(); SoundProcessor.evenVolume = on }
    fun skipSilence(c: Context) = p(c).getBoolean("skip_silence", false)
    fun setSkipSilence(c: Context, on: Boolean) = p(c).edit().putBoolean("skip_silence", on).apply()
    fun onlineLyrics(c: Context) = p(c).getBoolean("online_lyrics", true)
    fun setOnlineLyrics(c: Context, on: Boolean) = p(c).edit().putBoolean("online_lyrics", on).apply()

    /** The level each song turned out to need, so it starts right the next time it plays. */
    fun knownGain(c: Context, id: Long): Float? = c.applicationContext.getSharedPreferences("loudness", Context.MODE_PRIVATE)
        .let { if (it.contains(id.toString())) it.getFloat(id.toString(), 0f) else null }
    fun keepGain(c: Context, id: Long, db: Float) = c.applicationContext.getSharedPreferences("loudness", Context.MODE_PRIVATE).edit().putFloat(id.toString(), db).apply()
}

/** One correction filter of a headphone profile. */
data class EqFilter(val type: Type, val hz: Double, val gainDb: Double, val q: Double) { enum class Type { PEAK, LOW_SHELF, HIGH_SHELF } }

/** A headphone's correction: overall cut that leaves room for the boosts, then the filters. */
data class HeadphoneProfile(val name: String, val preampDb: Double, val filters: List<EqFilter>)

/** Standard second-order filter (RBJ Audio EQ Cookbook), one per channel per band. */
internal class Biquad(f: EqFilter, rate: Int) {
    private val b0: Double; private val b1: Double; private val b2: Double; private val a1: Double; private val a2: Double
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
    init {
        val a = 10.0.pow(f.gainDb / 40); val w = 2 * PI * min(f.hz, rate * 0.49) / rate
        val cs = cos(w); val al = sin(w) / (2 * f.q); val r = 2 * sqrt(a) * al
        val n = when (f.type) {
            EqFilter.Type.PEAK -> doubleArrayOf(1 + al * a, -2 * cs, 1 - al * a, 1 + al / a, -2 * cs, 1 - al / a)
            EqFilter.Type.LOW_SHELF -> doubleArrayOf(a * ((a + 1) - (a - 1) * cs + r), 2 * a * ((a - 1) - (a + 1) * cs), a * ((a + 1) - (a - 1) * cs - r),
                (a + 1) + (a - 1) * cs + r, -2 * ((a - 1) + (a + 1) * cs), (a + 1) + (a - 1) * cs - r)
            EqFilter.Type.HIGH_SHELF -> doubleArrayOf(a * ((a + 1) + (a - 1) * cs + r), -2 * a * ((a - 1) + (a + 1) * cs), a * ((a + 1) + (a - 1) * cs - r),
                (a + 1) - (a - 1) * cs + r, 2 * ((a - 1) - (a + 1) * cs), (a + 1) - (a - 1) * cs - r)
        }
        b0 = n[0] / n[3]; b1 = n[1] / n[3]; b2 = n[2] / n[3]; a1 = n[4] / n[3]; a2 = n[5] / n[3]
    }
    fun run(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = if (abs(y) < 1e-15) 0.0 else y
        return y
    }
}

/**
 * How loud a song is overall, measured while it plays: 400 ms blocks, silence left out, and quiet passages more than
 * 10 dB under the average left out too, so an intro doesn't make a loud song count as quiet.
 */
internal class LoudnessMeter {
    private val bins = IntArray(80) // 1 dB steps, -80..0
    private var sum = 0.0; private var n = 0; private var blockLen = 17_640
    var blocks = 0; private set

    fun reset(rate: Int = 44_100) { bins.fill(0); sum = 0.0; n = 0; blocks = 0; blockLen = (rate * 0.4).toInt() }

    /** One sample frame, already mixed to mono and with the deep bass taken off. */
    fun add(x: Double) {
        sum += x * x
        if (++n >= blockLen) {
            val db = 10 * log10(sum / n + 1e-12)
            if (db > -55) { bins[(db + 80).toInt().coerceIn(0, 79)]++; blocks++ }
            sum = 0.0; n = 0
        }
    }

    fun loudnessDb(): Double? {
        if (blocks < 5) return null
        fun mean(from: Int): Double { var e = 0.0; var c = 0; for (i in from until 80) if (bins[i] > 0) { e += bins[i] * 10.0.pow((i - 79.5) / 10); c += bins[i] }; return 10 * log10(e / c) }
        return mean((mean(0) - 10 + 80).toInt().coerceIn(0, 79))
    }
}

/**
 * The app's own sound stage, one per player: the headphone tuning (see [HeadphoneSound]), then "Even volume" (quiet songs up, loud songs
 * down) with a limiter so nothing clips. Passes the sound through untouched when both are off.
 */
@UnstableApi
class SoundProcessor : BaseAudioProcessor() {
    companion object {
        @Volatile var evenVolume = false
        @Volatile var profile: HeadphoneProfile? = null
        /** A little of each side is heard by the other ear, late and dull, as from speakers: easier on the ears over a long time. */
        @Volatile var crossfeed = false
        internal const val TARGET_DB = -16.0
        internal fun gainFor(loudnessDb: Double): Double = (TARGET_DB - loudnessDb).coerceIn(-12.0, 6.0)
        private const val CEILING = 0.97
    }

    private val meter = LoudnessMeter()
    @Volatile private var startGain: Float? = null
    @Volatile private var newTrack = false
    /** The level the current song needs so far (dB); null until about 20 s have been heard. */
    @Volatile var learnedGain: Float? = null
        private set
    private var gainDb = 0.0; private var limiter = 1.0; private var low = 0.0
    private var applied: HeadphoneProfile? = null
    private var bank: Array<Array<Biquad>> = emptyArray()
    private var preamp = 1.0
    private val lateL = DoubleArray(64); private val lateR = DoubleArray(64); private var lateAt = 0; private var dullL = 0.0; private var dullR = 0.0
    private var noise = 0x2545F491; private fun dither(): Double { noise = noise xor (noise shl 13); noise = noise xor (noise ushr 17); noise = noise xor (noise shl 5); return noise / 4294967296.0 } // -0.5..0.5 of one step

    /** A new song starts: measure afresh, beginning from [knownGain] when it has been heard before. */
    fun startTrack(knownGain: Float?) { startGain = knownGain; learnedGain = null; newTrack = true }

    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (f.encoding == C.ENCODING_PCM_16BIT) f else AudioProcessor.AudioFormat.NOT_SET // other formats pass by untouched

    override fun onFlush() { limiter = 1.0; low = 0.0; lateL.fill(0.0); lateR.fill(0.0); dullL = 0.0; dullR = 0.0; applied = null; bank = emptyArray() }
    override fun onReset() { meter.reset(); applied = null; bank = emptyArray() }

    override fun queueInput(input: ByteBuffer) {
        val size = input.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val even = evenVolume; val prof = profile
        val rate = inputAudioFormat.sampleRate; val ch = inputAudioFormat.channelCount
        if (newTrack) { newTrack = false; meter.reset(rate); gainDb = startGain?.toDouble() ?: 0.0 }
        val feed = crossfeed && ch == 2
        if (!even && prof == null && !feed) { out.put(input); out.flip(); return }
        if (prof !== applied) {
            applied = prof
            bank = if (prof == null) emptyArray() else Array(ch) { Array(prof.filters.size) { i -> Biquad(prof.filters[i], rate) } }
            preamp = if (prof == null) 1.0 else 10.0.pow(prof.preampDb / 20)
        }
        val known = startGain
        val want = if (!even) 0.0 else meter.loudnessDb()?.takeIf { meter.blocks >= 8 && (known == null || meter.blocks >= 50) }?.let { gainFor(it) } ?: known?.toDouble() ?: 0.0
        if (meter.blocks >= 50) learnedGain = meter.loudnessDb()?.let { gainFor(it).toFloat() }
        val frames = size / (2 * ch)
        // At most 2 dB a second, so a correction is never heard as a jump.
        val step = 2.0 / rate
        val release = 1.0 / (rate * 0.15); val lowK = 2 * PI * 90 / rate; val feedK = 1 - kotlin.math.exp(-2 * PI * 700 / rate)
        val frame = DoubleArray(ch)
        var gain = 10.0.pow(gainDb / 20)
        for (i in 0 until frames) {
            var mono = 0.0
            for (c in 0 until ch) { val x = input.short / 32768.0; frame[c] = x; mono += x }
            if (even) {
                mono /= ch; low += lowK * (mono - low); meter.add(mono - low)
                if (gainDb != want) { gainDb = if (gainDb < want) min(want, gainDb + step) else maxOf(want, gainDb - step); if (i and 63 == 0) gain = 10.0.pow(gainDb / 20) }
            }
            var peak = 0.0
            for (c in 0 until ch) {
                var x = frame[c]
                if (bank.isNotEmpty()) { x *= preamp; for (b in bank[c]) x = b.run(x) }
                if (even) x *= gain
                frame[c] = x; if (abs(x) > peak) peak = abs(x)
            }
            if (feed) {
                val d = (rate * 0.0003).toInt().coerceIn(1, 63); val from = (lateAt - d) and 63 // 0.3 ms: the way round the head
                dullL += feedK * (lateL[from] - dullL); dullR += feedK * (lateR[from] - dullR)
                lateL[lateAt] = frame[0]; lateR[lateAt] = frame[1]; lateAt = (lateAt + 1) and 63
                frame[0] = (frame[0] + 0.32 * dullR) * 0.82; frame[1] = (frame[1] + 0.32 * dullL) * 0.82
                peak = maxOf(abs(frame[0]), abs(frame[1]))
            }
            limiter = min(1.0, limiter + (1.0 - limiter) * release)
            if (peak * limiter > CEILING) limiter = CEILING / peak
            for (c in 0 until ch) // Rounded with a breath of noise (dither), so fades and quiet tails stay smooth after the maths.
                out.putShort(Math.round(frame[c] * limiter * 32768.0 + dither() + dither()).toInt().coerceIn(-32768, 32767).toShort())
        }
        while (input.hasRemaining()) out.put(input.get())
        out.flip()
    }
}
