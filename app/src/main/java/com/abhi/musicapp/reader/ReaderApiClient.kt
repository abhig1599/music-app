package com.abhi.musicapp.reader

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** A request the reader API refused or could not answer, with a message the user can act on. */
class ReaderApiException(message: String) : Exception(message)

/**
 * Talks to the configured reader API. Gemini (Google AI Studio key) can read PDFs and text and speak; a custom
 * OpenAI-compatible service speaks text (PDFs need Gemini, since the app has no PDF text extractor of its own).
 * All audio comes back as 16-bit mono PCM at 24 kHz so chunks can be joined into one track.
 */
internal object ReaderApiClient {
    const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
    const val GEMINI_TEXT_MODEL = "gemini-2.5-flash"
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
        if (api.kind != ReaderKind.GEMINI) throw ReaderApiException("PDFs need a Gemini API. With a custom API, use a .txt file.")
        val part = if (bytes.size <= INLINE_LIMIT) JSONObject().put("inline_data", JSONObject().put("mime_type", mime).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
            else JSONObject().put("file_data", JSONObject().put("mime_type", mime).put("file_uri", uploadToGemini(api, bytes, mime)))
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
            .put(part)
            .put(JSONObject().put("text", "Return the full readable text of this document, in reading order, as plain text for reading aloud. " +
                "Keep every sentence. Leave out page numbers, running headers and footers. No commentary, no markdown.")))))
        val res = JSONObject(request("POST", "$GEMINI_BASE/models/$GEMINI_TEXT_MODEL:generateContent", api, body.toString()))
        return geminiParts(res).joinToString("") { it.optString("text") }.trim()
            .ifEmpty { throw ReaderApiException("No readable text was found in this document.") }
    }

    /** Speech for one chunk of text as raw PCM (16-bit, mono, 24 kHz). */
    fun speak(api: ReaderApi, text: String): ByteArray = when (api.kind) {
        ReaderKind.GEMINI -> {
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
                .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", GEMINI_VOICE)))))
            val res = JSONObject(request("POST", "$GEMINI_BASE/models/$GEMINI_TTS_MODEL:generateContent", api, body.toString()))
            val data = geminiParts(res).firstOrNull { it.has("inlineData") }?.getJSONObject("inlineData")?.optString("data")
                ?: throw ReaderApiException("The speech model returned no audio.")
            Base64.decode(data, Base64.DEFAULT)
        }
        ReaderKind.CUSTOM -> {
            val body = JSONObject().put("model", api.modelId).put("input", text).put("voice", "alloy").put("response_format", "pcm")
            requestBytes("POST", api.baseUrl.trimEnd('/') + "/audio/speech", api, body.toString())
        }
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
        } catch (e: java.io.IOException) { throw ReaderApiException("The connection failed: ${e.message ?: "network error"}.")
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
            429 -> "The API's rate limit or free quota was reached. Try again later."
            else -> msg ?: "The API answered with an error ($code)."
        })
    }
}
