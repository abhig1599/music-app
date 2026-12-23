package com.abhi.musicapp.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Small GET helper for the online catalogues. Sends no account, device or user details. */
internal object Net {
    const val AGENT = "AndroidMusicPlayer/1.0"

    fun q(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    suspend fun text(url: String, who: String, maxBytes: Int = 6_000_000): String = withContext(Dispatchers.IO) {
        String(bytes(url, who, maxBytes), Charsets.UTF_8)
    }

    /** Sends [json] and returns the answer. Blocking. */
    fun post(url: String, json: String, who: String): String = String(read(who, 6_000_000) {
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 8_000; readTimeout = 12_000
            setRequestProperty("User-Agent", AGENT); setRequestProperty("Content-Type", "application/json")
            outputStream.use { it.write(json.toByteArray()) }
        }
    }, Charsets.UTF_8)

    /** Blocking. Reads at most [maxBytes], so a wrong address can't fill the memory. */
    fun bytes(url: String, who: String, maxBytes: Int): ByteArray = read(who, maxBytes) { open(url) }

    private fun read(who: String, maxBytes: Int, start: () -> HttpURLConnection): ByteArray {
        var c: HttpURLConnection? = null
        try {
            c = start()
            when (val code = c.responseCode) {
                in 200..299 -> {}
                404 -> throw OnlineException("$who couldn't find that.")
                401, 403 -> throw OnlineException("$who refused the request.")
                429 -> throw OnlineException("$who asked to slow down. Try again in a minute.")
                else -> throw OnlineException("$who is having trouble (error $code). Try again later.")
            }
            c.inputStream.use { ins ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16_384)
                while (out.size() < maxBytes) { val n = ins.read(buf); if (n < 0) break; out.write(buf, 0, minOf(n, maxBytes - out.size())) }
                return out.toByteArray()
            }
        } catch (e: java.io.IOException) {
            throw OnlineException("Can't reach $who. Check your internet and try again.")
        } catch (e: IllegalArgumentException) {
            throw OnlineException("That address isn't valid.")
        } finally { c?.disconnect() }
    }

    /** Opens [url], following redirects between http and https too (podcast hosts use them; Java alone does not). */
    fun open(url: String, range: String? = null): HttpURLConnection {
        var at = url
        repeat(8) {
            val c = URL(at).openConnection() as? HttpURLConnection ?: throw OnlineException("That address isn't valid.")
            c.connectTimeout = 12_000; c.readTimeout = 20_000; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", AGENT)
            if (range != null) { c.setRequestProperty("Range", range); c.setRequestProperty("Accept-Encoding", "identity") }
            if (c.responseCode !in setOf(301, 302, 303, 307, 308)) return c
            val next = c.getHeaderField("Location") ?: return c
            c.disconnect()
            at = URL(URL(at), next).toString()
        }
        throw java.io.IOException("too many redirects")
    }
}
