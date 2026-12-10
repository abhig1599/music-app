package com.abhi.musicapp.reader

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** A request the reader API refused or could not answer, with a message the user can act on. */
class ReaderApiException(message: String, val code: Int = 0) : Exception(message) {
    /** Temporary trouble on the service side (busy, overloaded, rate-limited): worth waiting and trying again. */
    val transient: Boolean get() = code == 429 || code == 500 || code == 502 || code == 503 || code == 504 || code == -1
}

/**
 * Talks to the configured reader API. Gemini (Google AI Studio key) can read PDFs and text and speak; a custom
 * OpenAI-compatible service speaks text (PDFs need Gemini, since the app has no PDF text extractor of its own).
 * All audio comes back as 16-bit mono PCM at 24 kHz so chunks can be joined into one track.
 */
internal object ReaderApiClient {
    const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
    /** Fallbacks only: the models actually used are read from the key's model list (Google retires names often). */
    const val GEMINI_TEXT_MODEL = "gemini-3.5-flash-lite"
    const val GEMINI_TTS_MODEL = "gemini-2.5-flash-preview-tts"
    const val GEMINI_VOICE = "Kore"
    const val SAMPLE_RATE = 24_000
    /** Larger files go through Gemini's file upload instead of inside the request. */
    private const val INLINE_LIMIT = 14L * 1024 * 1024

    /** Check that the key works before saving it. Throws with a readable reason if not. */
    fun verify(api: ReaderApi) {
        when (api.kind) {
            ReaderKind.GEMINI -> request("GET", "$GEMINI_BASE/models?pageSize=1", api, null)
            ReaderKind.CUSTOM -> request("GET", api.baseUrl.trimEnd('/') + "/models", api, null)
        }
    }

    /** Readable text of a document, in reading order, for speaking aloud. */
    fun documentText(api: ReaderApi, bytes: ByteArray, mime: String): String {
        val isText = mime.startsWith("text/")
        if (isText) return String(bytes, Charsets.UTF_8)
        if (api.kind != ReaderKind.GEMINI) throw ReaderApiException("PDFs need a Gemini API. With a custom API, use a Word, Google Docs, OpenDocument, RTF or text file.")
        val part = if (bytes.size <= INLINE_LIMIT) JSONObject().put("inline_data", JSONObject().put("mime_type", mime).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
            else JSONObject().put("file_data", JSONObject().put("mime_type", mime).put("file_uri", uploadToGemini(api, bytes, mime)))
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
            .put(part)
            .put(JSONObject().put("text", "Return the full readable text of this document, in reading order, as plain text for reading aloud. " +
                "Keep every sentence. Skip images, figures, charts, photos and their captions or alt text. Leave out page numbers, running headers and footers. No commentary, no markdown.")))))
        val res = JSONObject(geminiGenerate(api, speech = false, body.toString()))
        return geminiParts(res).joinToString("") { it.optString("text") }.trim()
            .ifEmpty { throw ReaderApiException("No readable text was found in this document.") }
    }

    /** Speech for one chunk of text as raw PCM (16-bit, mono, 24 kHz). */
    /** Speech for [text]. [fast]: give up quickly when Gemini is busy so the caller can use the phone voice instead. */
    fun speak(api: ReaderApi, text: String, fast: Boolean = true): ByteArray = when (api.kind) {
        ReaderKind.GEMINI -> {
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
                .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", GEMINI_VOICE)))))
            val res = JSONObject(geminiGenerate(api, speech = true, body.toString(), fast))
            val data = geminiParts(res).firstOrNull { it.has("inlineData") }?.getJSONObject("inlineData")?.optString("data")
                ?: throw ReaderApiException("The speech model returned no audio.")
            Base64.decode(data, Base64.DEFAULT)
        }
        ReaderKind.CUSTOM -> {
            val body = JSONObject().put("model", api.modelId).put("input", text).put("voice", "alloy").put("response_format", "pcm")
            requestBytes("POST", api.baseUrl.trimEnd('/') + "/audio/speech", api, body.toString())
        }
    }

    /** Ranked models per key: (text candidates, speech candidates), best first, from the key's own model list. */
    @Volatile private var ranked: Triple<String, List<String>, List<String>>? = null

    private fun models(api: ReaderApi): Pair<List<String>, List<String>> {
        ranked?.takeIf { it.first == api.key }?.let { return it.second to it.third }
        val names = runCatching {
            val a = JSONObject(request("GET", "$GEMINI_BASE/models?pageSize=1000", api, null)).optJSONArray("models")
            (0 until (a?.length() ?: 0)).mapNotNull { i -> a!!.optJSONObject(i)?.takeIf { m ->
                val g = m.optJSONArray("supportedGenerationMethods"); g != null && (0 until g.length()).any { g.optString(it) == "generateContent" }
            }?.optString("name")?.removePrefix("models/") }
        }.getOrDefault(emptyList())
        val r = rankGeminiModels(names)
        if (names.isNotEmpty()) ranked = Triple(api.key, r.first, r.second)
        return r
    }

    /**
     * generateContent that keeps going when Gemini is busy: each model gets up to three tries with growing waits
     * (about 1 s, 3 s, 7 s) on "high demand" / rate-limit / server errors, then the next model the key can use is
     * tried (up to four). A retired model that names its replacement switches to it. Key or request errors stop at once.
     */
    private fun geminiGenerate(api: ReaderApi, speech: Boolean, body: String, fast: Boolean = false): String {
        val (texts, ttss) = models(api)
        val queue = ArrayDeque((if (speech) ttss else texts).take(if (fast) 2 else 4))
        val tries = if (fast) 2 else 3
        var last: ReaderApiException? = null
        while (queue.isNotEmpty()) {
            val model = queue.removeFirst()
            for (attempt in 0 until tries) {
                try { return request("POST", "$GEMINI_BASE/models/$model:generateContent", api, body) }
                catch (e: ReaderApiException) {
                    last = e
                    val msg = e.message.orEmpty()
                    val retired = e.code == 404 || msg.contains("no longer available", true) || msg.contains("deprecated", true)
                    if (retired) {
                        Regex("""models/([A-Za-z0-9._-]+)""").findAll(msg).map { it.groupValues[1] }
                            .firstOrNull { it != model && speech == it.contains("tts") && it !in queue }?.let { queue.addFirst(it) }
                        ranked = null // re-read the model list next time
                        break
                    }
                    if (!e.transient) throw e
                    if (attempt < tries - 1) Thread.sleep(if (fast) 800L else longArrayOf(1000L, 3000L, 7000L)[attempt])
                }
            }
        }
        throw last ?: ReaderApiException("Gemini could not be reached.", -1)
    }

    private fun geminiParts(res: JSONObject): List<JSONObject> {
        val parts = res.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw ReaderApiException(res.optJSONObject("promptFeedback")?.optString("blockReason")?.let { "Gemini declined this document ($it)." } ?: "Gemini returned an empty answer.")
        return (0 until parts.length()).map { parts.getJSONObject(it) }
    }

    /** Gemini resumable upload for files too big to send inline; returns the file URI to reference. */
    private fun uploadToGemini(api: ReaderApi, bytes: ByteArray, mime: String): String {
        val start = open("POST", "https://generativelanguage.googleapis.com/upload/v1beta/files", api).apply {
            setRequestProperty("X-Goog-Upload-Protocol", "resumable")
            setRequestProperty("X-Goog-Upload-Command", "start")
            setRequestProperty("X-Goog-Upload-Header-Content-Length", bytes.size.toString())
            setRequestProperty("X-Goog-Upload-Header-Content-Type", mime)
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        start.outputStream.use { it.write("""{"file":{"display_name":"document"}}""".toByteArray()) }
        check(start)
        val uploadUrl = start.getHeaderField("x-goog-upload-url") ?: throw ReaderApiException("Gemini did not accept the upload.")
        start.disconnect()
        val up = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20_000; readTimeout = 120_000; doOutput = true
            setRequestProperty("X-Goog-Upload-Offset", "0")
            setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
            setFixedLengthStreamingMode(bytes.size)
        }
        up.outputStream.use { it.write(bytes) }
        check(up)
        val res = JSONObject(up.inputStream.bufferedReader().use { it.readText() })
        up.disconnect()
        return res.optJSONObject("file")?.optString("uri")?.takeIf { it.isNotEmpty() } ?: throw ReaderApiException("Gemini did not return the uploaded file.")
    }

    private fun open(method: String, url: String, api: ReaderApi): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 20_000; readTimeout = 120_000
            when (api.kind) {
                ReaderKind.GEMINI -> setRequestProperty("x-goog-api-key", api.key)
                ReaderKind.CUSTOM -> setRequestProperty("Authorization", "Bearer " + api.key)
            }
        }

    private fun request(method: String, url: String, api: ReaderApi, json: String?): String = String(requestBytes(method, url, api, json), Charsets.UTF_8)

    private fun requestBytes(method: String, url: String, api: ReaderApi, json: String?): ByteArray {
        val c = try { open(method, url, api) } catch (e: Exception) { throw ReaderApiException("That address could not be opened. Check the base URL.") }
        try {
            if (json != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
            check(c)
            val out = ByteArrayOutputStream()
            c.inputStream.use { it.copyTo(out) }
            return out.toByteArray()
        } catch (e: ReaderApiException) { throw e
        } catch (e: java.net.UnknownHostException) { throw ReaderApiException("No internet connection, or the address is wrong.")
        } catch (e: java.net.SocketTimeoutException) { throw ReaderApiException("The API took too long to answer.", -1)
        } catch (e: java.io.IOException) { throw ReaderApiException("The connection failed: ${e.message ?: "network error"}.", -1)
        } finally { c.disconnect() }
    }

    private fun check(c: HttpURLConnection) {
        val code = c.responseCode
        if (code in 200..299) return
        val detail = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
        val msg = runCatching { JSONObject(detail ?: "").optJSONObject("error")?.optString("message") }.getOrNull()?.takeIf { it.isNotBlank() }
        throw ReaderApiException(when (code) {
            400 -> msg ?: "The API rejected the request."
            401, 403 -> "The API key was not accepted. Check it, or create a new one."
            404 -> msg ?: "The model or address was not found."
            429 -> msg ?: "The API's rate limit or free quota was reached. Try again later."
            else -> msg ?: "The API answered with an error ($code)."
        }, code)
    }
}

/**
 * From a key's model list, ranked candidates for reading documents (stable "flash" first, newest first, then
 * flash-lite / preview / pro) and for speech (every "tts" model, newest and flash first). Fixed names are appended as a
 * last resort, so an empty list still yields something to try.
 */
internal fun rankGeminiModels(names: List<String>): Pair<List<String>, List<String>> {
    fun version(n: String) = Regex("""gemini-(\d+(?:\.\d+)?)""").find(n)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
    fun unstable(n: String) = n.contains("preview") || n.contains("exp") || Regex("""-\d{2}-\d{2}$""").containsMatchIn(n)
    val excluded = listOf("tts", "image", "audio", "live", "embedding", "thinking", "native", "computer")
    val text = names.filter { it.startsWith("gemini") && listOf("flash", "pro").any { k -> it.contains(k) } && excluded.none { x -> it.contains(x) } }
        .sortedWith(compareBy<String> { !it.contains("flash") }.thenBy { unstable(it) }.thenBy { it.contains("lite") }.thenByDescending { version(it) }.thenBy { it.length })
    val tts = names.filter { it.startsWith("gemini") && it.contains("tts") }
        .sortedWith(compareByDescending<String> { version(it) }.thenBy { !it.contains("flash") }.thenBy { unstable(it) })
    return (text + ReaderApiClient.GEMINI_TEXT_MODEL).distinct() to (tts + ReaderApiClient.GEMINI_TTS_MODEL).distinct()
}

/** The first choice of each list from [rankGeminiModels]. */
internal fun pickGeminiModels(names: List<String>): Pair<String, String> = rankGeminiModels(names).let { it.first.first() to it.second.first() }
