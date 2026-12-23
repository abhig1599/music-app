package com.abhi.musicapp.playback

import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * The shape of a song: how loud each part of it is, measured from the file once and kept. Only songs on the phone can be
 * measured; YouTube gives no access to its sound, so online songs get [drawn], a pattern of their own that measures nothing.
 */
object Waveforms {
    const val BARS = 240
    private const val LONGEST_US = 20 * 60_000_000L
    private val kept = android.util.LruCache<Long, FloatArray>(30)
    private val one = Mutex()
    private fun file(c: Context, id: Long) = File(File(c.cacheDir, "waves").apply { mkdirs() }, "$id.bin")

    fun peek(id: Long): FloatArray? = kept.get(id)

    /** 0..1 for each of [BARS] parts, or null when the file can't be measured (or is a very long recording). */
    suspend fun load(c: Context, id: Long): FloatArray? {
        if (id < 0) return null
        kept.get(id)?.let { return it }
        return withContext(Dispatchers.Default) {
            val f = file(c, id)
            (runCatching { f.readBytes() }.getOrNull()?.takeIf { it.size == BARS }?.let { b -> FloatArray(BARS) { (b[it].toInt() and 0xff) / 255f } }
                ?: one.withLock { measure(c, id) }?.also { w -> runCatching { f.writeBytes(ByteArray(BARS) { (w[it] * 255).toInt().toByte() }) } })?.also { kept.put(id, it) }
        }
    }

    private suspend fun measure(c: Context, id: Long): FloatArray? {
        val ex = MediaExtractor(); var codec: MediaCodec? = null
        try {
            ex.setDataSource(c, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), null)
            val n = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val fmt = ex.getTrackFormat(n); val length = fmt.getLong(MediaFormat.KEY_DURATION); if (length <= 0 || length > LONGEST_US) return null
            ex.selectTrack(n)
            val k = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!); codec = k; k.configure(fmt, null, null, 0); k.start()
            val sum = DoubleArray(BARS); val count = IntArray(BARS); val info = MediaCodec.BufferInfo(); var fed = false; var float = false
            while (true) {
                currentCoroutineContext().ensureActive()
                if (!fed) { val i = k.dequeueInputBuffer(5_000); if (i >= 0) { val size = ex.readSampleData(k.getInputBuffer(i)!!, 0)
                    if (size < 0) { k.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { k.queueInputBuffer(i, 0, size, ex.sampleTime, 0); ex.advance() } } }
                val o = k.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { val f = k.outputFormat; float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT }
                if (o >= 0) {
                    val bar = (info.presentationTimeUs * BARS / length).toInt().coerceIn(0, BARS - 1); val b = k.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    // Every eighth value is plenty for how loud a moment is.
                    if (float) { val s = b.asFloatBuffer(); var i = 0; while (i < s.remaining()) { val v = s.get(i).toDouble(); sum[bar] += v * v; count[bar]++; i += 8 } }
                    else { val s = b.asShortBuffer(); var i = 0; while (i < s.remaining()) { val v = s.get(i) / 32768.0; sum[bar] += v * v; count[bar]++; i += 8 } }
                    k.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return shape(sum, count)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (_: Exception) { return null
        } finally { runCatching { codec?.stop() }; codec?.release(); ex.release() }
    }

    /** Loudness per bar, stretched so that quiet and loud parts of this song can be told apart by eye. */
    internal fun shape(sum: DoubleArray, count: IntArray): FloatArray? {
        val v = DoubleArray(sum.size) { if (count[it] == 0) 0.0 else sqrt(sum[it] / count[it]) }
        for (i in 1 until v.size) if (count[i] == 0) v[i] = v[i - 1]
        val order = v.sorted(); val top = order[(order.size * 0.98).toInt().coerceAtMost(order.size - 1)]; if (top < 1e-5) return null
        val low = order[(order.size * 0.05).toInt()] * 0.7
        return FloatArray(v.size) { val x = ((v[it] - low) / (top - low)).coerceIn(0.0, 1.0); (0.06 + 0.94 * x * sqrt(x)).toFloat() }
    }

    /** A pattern for a song that can't be measured: always the same for the same song. */
    fun drawn(seed: Long): FloatArray {
        val r = java.util.Random(seed * 31 + 7); val parts = List(9) { 0.3f + 0.6f * r.nextFloat() }
        return FloatArray(BARS) { i -> val x = i * (parts.size - 1f) / BARS; val k = x.toInt(); val level = parts[k] + (parts[k + 1] - parts[k]) * (x - k)
            val ends = minOf(1f, i / 8f, (BARS - i) / 10f); ((0.35f + 0.65f * r.nextFloat()) * level * ends).coerceIn(0.05f, 1f) }
    }
}
