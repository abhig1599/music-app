package com.abhi.musicapp.analysis

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri

/**
 * Decodes up to [MAX_SECONDS] of a local file to mono floats and runs [TempoAnalyzer]. Results (including "unknown") are cached per
 * file key in SharedPreferences "tempo". Nothing calls this from playback yet; it is a prototype that needs real songs to judge.
 * Local only, no network. Not hardware-verified: decoding was never run in CI.
 */
object TempoCache {
    const val MAX_SECONDS = 60
    internal const val CACHE_VERSION = 2
    private fun cacheKey(key: Key) = "v$CACHE_VERSION:${key.value}"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("tempo", Context.MODE_PRIVATE)

    /**
     * Cache key for one song file. [value] is the MediaStore id plus the file's size and last-modified time, so a replaced file
     * that keeps its id does not inherit a stale tempo. [persistable] is false when no file metadata could be read (dead uri,
     * missing columns): a bare id CAN go stale across replacement, so such results are kept in memory for the session only and
     * never written to disk. A non-persistable key therefore costs one analysis per session, never a wrong BPM from disk.
     */
    class Key(val value: String, val persistable: Boolean)

    fun keyFor(c: Context, uri: android.net.Uri?, mediaId: String): Key {
        if (uri == null) return Key(mediaId, false)
        return try {
            c.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE, android.provider.MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)?.use { cur ->
                if (!cur.moveToFirst()) return Key(mediaId, false)
                val si = cur.getColumnIndex(android.provider.OpenableColumns.SIZE)
                val mi = cur.getColumnIndex(android.provider.MediaStore.MediaColumns.DATE_MODIFIED)
                if (si < 0 && mi < 0) return Key(mediaId, false)
                val sz = if (si >= 0) cur.getLong(si) else -1L
                val mt = if (mi >= 0) cur.getLong(mi) else -1L
                Key("$mediaId:$sz:$mt", sz >= 0L && mt > 0L)
            } ?: Key(mediaId, false)
        } catch (e: Exception) { Key(mediaId, false) }
    }

    /** Session-only results for keys whose file metadata could not be read; never written to disk. */
    private val memory = java.util.concurrent.ConcurrentHashMap<String, TempoResult>()

    /** Versioned results retain measured confidence; old BPM-only entries are deliberately ignored. */
    fun cachedResult(c: Context, key: Key): TempoResult? {
        val k = cacheKey(key)
        if (!key.persistable) return memory[k]
        val p = prefs(c)
        if (!p.contains(k)) return null
        val bpm = p.getFloat(k, -1f)
        val conf = p.getFloat("$k:confidence", 0f).coerceIn(0f, 1f)
        return TempoResult(bpm.takeIf { it.isFinite() && it > 0f && conf >= TempoAnalyzer.MIN_CONFIDENCE }, conf)
    }

    /** Compatibility view: null = not analyzed; negative = analyzed but unknown. */
    fun cached(c: Context, key: Key): Float? = cachedResult(c, key)?.let { it.bpm ?: -1f }

    /** Blocking, off the main thread. Cancellation never poisons the cache. */
    fun analyse(c: Context, uri: Uri, key: Key, cancelled: () -> Boolean = { false }): Float? {
        cachedResult(c, key)?.let { return it.bpm }
        val decoded = try { decode(c, uri, cancelled) } catch (e: Exception) { null }
        if (cancelled()) return null
        val result = decoded?.let { TempoAnalyzer.analyze(it.first, it.second) } ?: TempoResult(null, 0f)
        val k = cacheKey(key)
        if (key.persistable) prefs(c).edit().putFloat(k, result.bpm ?: -1f).putFloat("$k:confidence", result.confidence).apply()
        else memory[k] = result
        return result.bpm
    }

    /** Background tempo prefetch for the next queued song. Off by default and has no setting in the UI; nothing audible uses the result. */
    fun prefetchEnabled(c: Context) = prefs(c).getBoolean("prefetch_on", false)

    /** Analysis-only decoded window. Timeline offset remains explicit so tail beats cannot be mistaken for head beats. */
    data class DecodedWindow(val samples: FloatArray, val sampleRate: Int, val startMs: Long)
    fun decodeWindow(c: Context, uri: Uri, startMs: Long, seconds: Int = MAX_SECONDS, cancelled: () -> Boolean = { false }): DecodedWindow? =
        try { decodeRange(c, uri, startMs.coerceAtLeast(0L), seconds.coerceIn(1, MAX_SECONDS), cancelled)?.takeUnless { cancelled() } }
        catch (e: Exception) { android.util.Log.w("TempoDecode", "decode failed: ${e.javaClass.simpleName}: ${e.message}"); null }

    private fun decode(c: Context, uri: Uri, cancelled: () -> Boolean): Pair<FloatArray, Int>? =
        decodeWindow(c, uri, 0L, MAX_SECONDS, cancelled)?.let { it.samples to it.sampleRate }

    private fun decodeRange(c: Context, uri: Uri, startMs: Long, seconds: Int, cancelled: () -> Boolean): DecodedWindow? {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(c, uri, null)
            val idx = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null.also { decodeWhy("no audio track") }
            ex.selectTrack(idx)
            val fmt = ex.getTrackFormat(idx)
            val startUs = Math.multiplyExact(startMs, 1000L)
            if (startUs > 0L) ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (sr !in 8000..192000) return null
            var encoding = android.media.AudioFormat.ENCODING_PCM_16BIT
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            var out = FloatArray(sr * seconds); var n = 0
            val deadline = android.os.SystemClock.elapsedRealtime() + 30_000L
            var firstSampleUs: Long? = null
            try {
            codec.configure(fmt, null, null, 0); codec.start()
            val info = MediaCodec.BufferInfo(); var inDone = false; var outDone = false
            while (!outDone && n < out.size && !cancelled() && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val sz = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (sz < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    val buffer = codec.getOutputBuffer(o)
                    if (buffer != null && info.size > 0) {
                        val mono = PcmWindow.mono(buffer, info.offset, info.size, ch, encoding)
                        val skip = skipFramesBeforeStart(info.presentationTimeUs, startUs, sr, mono.size)
                        val count = minOf(mono.size - skip, out.size - n)
                        if (count > 0) {
                            val sampleUs = info.presentationTimeUs + skip * 1_000_000L / sr
                            val first = firstSampleUs
                            if (sampleUs < 0 || (first != null && !PcmTimeline.isContinuous(first, n, sampleUs, sr))) return null.also { decodeWhy("timestamp gap at ${sampleUs}us after $n samples (first ${first}us, rate $sr)") }
                            if (first == null) firstSampleUs = sampleUs
                            mono.copyInto(out, n, skip, skip + count); n += count
                        }
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = codec.outputFormat
                    ch = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (ch !in 1..32) return null
                    val actualRate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (actualRate !in 8000..192000 || (n > 0 && actualRate != sr)) return null
                    if (actualRate != sr) { sr = actualRate; out = FloatArray(sr * seconds) }
                    encoding = if (actual.containsKey(MediaFormat.KEY_PCM_ENCODING)) actual.getInteger(MediaFormat.KEY_PCM_ENCODING) else android.media.AudioFormat.ENCODING_PCM_16BIT
                    if (encoding != PcmWindow.PCM16 && encoding != PcmWindow.FLOAT32) return null
                }
            }
            } finally { try { codec.stop() } catch (e: Exception) {}; codec.release() } // always freed, also on error or cancel
            if (cancelled() || android.os.SystemClock.elapsedRealtime() >= deadline || n == 0) return null.also { decodeWhy("cancelled=${cancelled()} n=$n deadline=${android.os.SystemClock.elapsedRealtime() >= deadline}") }
            return DecodedWindow(out.copyOf(n), sr, (firstSampleUs ?: startUs) / 1000L)
        } finally { ex.release() }
    }
    /** Decoded tail window for content-end detection: interleaved per-channel samples plus actual coverage bounds. */
    data class TailWindow(val interleaved: FloatArray, val sampleRate: Int, val channels: Int, val windowStartMs: Long, val coverEndMs: Long)

    /**
     * Decodes the last [seconds] of [uri] (file duration [durationMs]) WITHOUT downmixing, so quiet-content
     * analysis sees every channel. Returns null - and the caller abstains - on ANY irregularity: discontinuity,
     * unsupported format, cancellation, deadline, or the buffer filling before end-of-stream (incomplete tail
     * coverage can never count as quiet). [TailWindow.coverEndMs] is the end of the last decoded sample on the
     * file timeline, derived from codec timestamps - not the requested end.
     */
    fun decodeTailWindow(c: Context, uri: Uri, durationMs: Long, seconds: Int, cancelled: () -> Boolean = { false }): TailWindow? {
        if (durationMs <= 0 || seconds <= 0) return null
        val startMs = (durationMs - seconds * 1000L).coerceAtLeast(0L)
        val ex = MediaExtractor()
        try {
            ex.setDataSource(c, uri, null)
            val idx = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null.also { decodeWhy("no audio track") }
            ex.selectTrack(idx)
            val fmt = ex.getTrackFormat(idx)
            val startUs = Math.multiplyExact(startMs, 1000L)
            if (startUs > 0L) ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (sr !in 8000..192000) return null
            var encoding = android.media.AudioFormat.ENCODING_PCM_16BIT
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            if (ch !in 1..32) return null
            val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            var out = FloatArray(sr * (seconds + 2) * ch); var n = 0 // headroom for sync-seek landing early
            val deadline = android.os.SystemClock.elapsedRealtime() + 30_000L
            var firstSampleUs: Long? = null
            var coverEndUs: Long? = null
            var outDone = false
            try {
            codec.configure(fmt, null, null, 0); codec.start()
            val info = MediaCodec.BufferInfo(); var inDone = false
            while (!outDone && !cancelled() && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val sz = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (sz < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    val buffer = codec.getOutputBuffer(o)
                    if (buffer != null && info.size > 0) {
                        val raw = PcmWindow.interleaved(buffer, info.offset, info.size, ch, encoding)
                        val frames = raw.size / ch
                        val skip = skipFramesBeforeStart(info.presentationTimeUs, startUs, sr, frames)
                        val takeFrames = minOf(frames - skip, (out.size - n) / ch)
                        if (takeFrames > 0) {
                            val sampleUs = info.presentationTimeUs + skip * 1_000_000L / sr
                            val first = firstSampleUs
                            if (sampleUs < 0 || (first != null && !PcmTimeline.isContinuous(first, n / ch, sampleUs, sr))) return null
                            if (first == null) firstSampleUs = sampleUs
                            raw.copyInto(out, n, skip * ch, skip * ch + takeFrames * ch); n += takeFrames * ch
                        }
                        coverEndUs = info.presentationTimeUs + frames.toLong() * 1_000_000L / sr
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = codec.outputFormat
                    ch = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (ch !in 1..32) return null
                    val actualRate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (actualRate !in 8000..192000 || (n > 0 && actualRate != sr)) return null
                    if (actualRate != sr) { sr = actualRate; out = FloatArray(sr * (seconds + 2) * ch) }
                    encoding = if (actual.containsKey(MediaFormat.KEY_PCM_ENCODING)) actual.getInteger(MediaFormat.KEY_PCM_ENCODING) else android.media.AudioFormat.ENCODING_PCM_16BIT
                    if (encoding != PcmWindow.PCM16 && encoding != PcmWindow.FLOAT32) return null
                }
            }
            } finally { try { codec.stop() } catch (e: Exception) {}; codec.release() } // always freed, also on error or cancel
            if (cancelled() || android.os.SystemClock.elapsedRealtime() >= deadline || n == 0 || !outDone) return null
            val first = firstSampleUs ?: return null
            val cover = coverEndUs ?: return null
            // outDone is the coverage proof: the codec signaled end-of-stream, so [coverEndUs] (last sample
            // timestamp + its frames) IS the actual media end. The detector decides whether that end matches
            // the declared duration closely enough; nothing here excuses an unseen tail.
            return TailWindow(out.copyOf(n), sr, ch, first / 1000L, cover / 1000L)
        } finally { ex.release() }
    }

    internal fun skipFramesBeforeStart(bufferUs: Long, requestedUs: Long, rate: Int, frames: Int): Int {
        if (bufferUs >= requestedUs) return 0
        val delta = requestedUs - bufferUs
        if (delta > (frames.toLong() * 1_000_000L / rate) + 1L) return frames
        return ((delta * rate + 999_999L) / 1_000_000L).coerceIn(0L, frames.toLong()).toInt()
    }


    private fun decodeWhy(reason: String) { android.util.Log.i("TempoDecode", "window dropped: $reason") }
}
