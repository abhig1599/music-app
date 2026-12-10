package com.abhi.musicapp.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The phone's own text-to-speech, used when every Gemini speech model is busy or unavailable, so a document is
 * always read. Works offline with the installed voice. Produces 16-bit mono PCM at the engine's rate.
 */
internal class LocalSpeech private constructor(private val tts: TextToSpeech) {
    /** PCM for [text] and its sample rate. */
    suspend fun speak(ctx: Context, text: String): Pair<ByteArray, Int> = withContext(Dispatchers.IO) {
        val f = File.createTempFile("tts", ".wav", ctx.cacheDir)
        try {
            withTimeout(120_000) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val id = "u" + System.nanoTime()
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resumeWithException(ReaderApiException("The phone's voice could not read this part.")) }
                        override fun onError(utteranceId: String?, errorCode: Int) { if (utteranceId == id && cont.isActive) cont.resumeWithException(ReaderApiException("The phone's voice could not read this part ($errorCode).")) }
                    })
                    if (tts.synthesizeToFile(text, null, f, id) != TextToSpeech.SUCCESS && cont.isActive)
                        cont.resumeWithException(ReaderApiException("The phone's voice could not start."))
                }
            }
            wavToPcmMono16(f.readBytes())
        } finally { f.delete() }
    }

    fun close() { runCatching { tts.shutdown() } }

    companion object {
        /** Start the engine (English, else the phone's language). Throws if the phone has no text-to-speech. */
        suspend fun open(ctx: Context): LocalSpeech = withContext(Dispatchers.Main) {
            withTimeout(15_000) {
                suspendCancellableCoroutine { cont ->
                    var engine: TextToSpeech? = null
                    engine = TextToSpeech(ctx.applicationContext) { status ->
                        val t = engine!!
                        if (status == TextToSpeech.SUCCESS) {
                            if (t.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) t.setLanguage(Locale.getDefault())
                            // An on-phone voice: network voices download every sentence and are far slower.
                            runCatching {
                                val lang = t.voice?.locale?.language
                                t.voices?.filter { it.locale.language == lang && !it.isNetworkConnectionRequired && android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
                                    ?.maxByOrNull { it.quality }?.let { t.voice = it }
                            }
                            if (cont.isActive) cont.resume(LocalSpeech(t))
                        } else { t.shutdown(); if (cont.isActive) cont.resumeWithException(ReaderApiException("This phone has no text-to-speech voice installed.")) }
                    }
                }
            }
        }
    }
}

/** 16-bit mono PCM and sample rate from a WAV file (other channel counts are downmixed by taking the first channel). */
internal fun wavToPcmMono16(wav: ByteArray): Pair<ByteArray, Int> {
    val b = java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    if (wav.size < 44 || String(wav, 0, 4) != "RIFF" || String(wav, 8, 4) != "WAVE") throw ReaderApiException("The phone's voice returned no audio.")
    var pos = 12; var rate = 22050; var channels = 1; var bits = 16
    var data: ByteArray? = null
    while (pos + 8 <= wav.size) {
        val id = String(wav, pos, 4); val len = b.getInt(pos + 4).coerceAtLeast(0)
        val body = pos + 8
        if (id == "fmt ") { channels = b.getShort(body + 2).toInt(); rate = b.getInt(body + 4); bits = b.getShort(body + 14).toInt() }
        if (id == "data") { data = wav.copyOfRange(body, minOf(wav.size, body + len)); break }
        pos = body + len + (len and 1)
    }
    val pcm = data ?: throw ReaderApiException("The phone's voice returned no audio.")
    if (bits != 16) throw ReaderApiException("The phone's voice used an unsupported format.")
    if (channels <= 1) return pcm to rate
    val frame = 2 * channels; val out = ByteArray(pcm.size / frame * 2)
    var o = 0; var i = 0
    while (i + 1 < pcm.size && o + 1 < out.size) { out[o] = pcm[i]; out[o + 1] = pcm[i + 1]; o += 2; i += frame }
    return out to rate
}

/** Linear resample of 16-bit mono PCM, so phone-voice parts join Gemini parts at one sample rate. */
internal fun resamplePcm16(pcm: ByteArray, from: Int, to: Int): ByteArray {
    if (from == to || pcm.size < 4) return pcm
    val b = java.nio.ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    val n = b.remaining(); val m = (n.toLong() * to / from).toInt()
    val out = java.nio.ByteBuffer.allocate(m * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    for (j in 0 until m) {
        val x = j.toDouble() * from / to; val i = x.toInt().coerceAtMost(n - 1); val f = x - i
        val a = b.get(i); val c = b.get(minOf(i + 1, n - 1))
        out.putShort((a + (c - a) * f).toInt().toShort())
    }
    return out.array()
}
