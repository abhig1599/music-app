package com.abhi.musicapp.library

import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import android.content.Context
import com.abhi.musicapp.download.DownloadedLyrics
import com.abhi.musicapp.online.Net
import org.json.JSONArray
import kotlin.math.abs

/**
 * Lyrics from LRCLIB (lrclib.net), a free community library with no account and no ads. Only the song's title and
 * artist are sent. What is found is kept on the phone, so it shows at once and offline the next time.
 */
object OnlineLyrics {
    private const val WHO = "The lyrics library"

    suspend fun find(ctx: Context, mediaId: Long, title: String, artist: String, durationMs: Long): String? {
        val (t, a) = clean(title, artist)
        if (t.isBlank()) return null
        suspend fun ask(words: String) = Net.text("https://lrclib.net/api/search?$words", WHO)
        var found = pick(ask("track_name=${Net.q(t)}" + if (a.isBlank()) "" else "&artist_name=${Net.q(a)}"), t, a, durationMs) ?: pick(ask("q=${Net.q("$t $a".trim())}"), t, a, durationMs)
        // Videos are often listed under the record company, with the singer in the title ("@Singer - Song"), or the other way round.
        for ((song, who) in otherWays(t, a)) { if (found != null) break; found = pick(ask("q=${Net.q("$song $who")}"), song, who, durationMs, sure = true) }
        if (found == null) found = kotlinx.coroutines.coroutineScope { songNames(title).map { n -> async { n to runCatching { ask("track_name=${Net.q(n)}") }.getOrDefault("[]") } }.map { it.await() } }
            .firstNotNullOfOrNull { (n, json) -> pickNamed(json, n, "$title $artist", durationMs) }
        if (found != null && mediaId != -1L) DownloadedLyrics.save(ctx, mediaId, found)
        return found
    }

    /** What the song may be called, from a video's long title: each part of it without the words videos add. */
    internal fun songNames(title: String): List<String> {
        val extra = Regex("""(?i)\b(official|music|full|lyrics?|lyrical|video|audio|song|4k|8k|hd|visuali[sz]er|special edition|new|bhojpuri|haryanvi|punjabi|hindi|tamil|telugu|kannada|malayalam|version|dj|20\d\d)\b""")
        return title.replace(Regex("""[(\[][^)\]]*[)\]]"""), "|").split("|", " - ", ": ", "\u2013").take(4)
            .map { p -> p.replace(extra, " ").replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s'&.,-]"), " ").replace(Regex("\\s+"), " ").trim(' ', '-', ',', '.') }
            .filter { it.length > 2 }.distinctBy { it.lowercase() }.take(4)
    }

    /** A song of that very name whose singer is named somewhere in [all]: the video's title or channel. */
    internal fun pickNamed(json: String, name: String, all: String, durationMs: Long): String? {
        val a = runCatching { JSONArray(json) }.getOrNull() ?: return null
        fun flat(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), "")
        val want = flat(name); val hay = flat(all)
        val fit = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { o -> flat(o.optString("trackName").replace(Regex("""[(\[].*"""), "")) == want &&
            o.optString("artistName").split(Regex("""\s*(,|&|;|/| feat\.? | ft\.? | x )\s*"""), 0).map { flat(it) }.any { it.length > 3 && it in hay && it != want } }
        fun off(o: org.json.JSONObject) = if (durationMs > 0) abs(o.optDouble("duration", 0.0) - durationMs / 1000.0) else 99.0
        fun text(o: org.json.JSONObject, k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" }
        fit.filter { off(it) <= 4 }.sortedBy { off(it) }.firstNotNullOfOrNull { text(it, "syncedLyrics") }?.let { return it.trim() }
        return fit.firstNotNullOfOrNull { text(it, "plainLyrics") ?: text(it, "syncedLyrics")?.lines()?.joinToString("\n") { l -> l.replace(Regex("""\[[^]]*]\s*"""), "") } }?.trim()
    }

    /** Title and singer read from "one - two" when neither is the artist given. */
    internal fun otherWays(title: String, artist: String): List<Pair<String, String>> {
        val p = title.split(" - ", limit = 3).map { it.trim().removePrefix("@").replace(Regex("(?<=[a-z])(?=[A-Z])"), " ") }.filter { it.isNotBlank() }
        return if (p.size < 2 || p[0].equals(artist, true)) emptyList() else listOf(p[1] to p[0], p[0] to p[1])
    }

    /** Title and artist without the extras file names carry: "(Official Video)", "[HD]", "| Label", "- Full Song", "feat. X". */
    internal fun clean(title: String, artist: String): Pair<String, String> {
        val junk = Regex("""(?i)\b(official|video|audio|lyrics?|lyrical|visuali[sz]er|full song|hd|hq|4k|remaster(ed)?|explicit|mv|from)\b""")
        var t = title.replace(Regex("""[(\[]([^)\]]*)[)\]]""")) { if (junk.containsMatchIn(it.value)) "" else it.value }
        t = t.substringBefore(" | ").replace(Regex("""(?i)\s*-\s*(full song|official.*|lyrics?.*|audio|video)$"""), "").replace(Regex("""(?i)\s+(feat|ft)\.?\s.*$"""), "")
            .replace(Regex("""(?i)\.(mp3|m4a|flac|wav|ogg|opus)$"""), "").replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        var a = artist.trim().takeUnless { it.equals("<unknown>", true) || it.equals("unknown artist", true) }.orEmpty()
        a = a.removeSuffix(" - Topic").split(Regex("""\s*(,|;|&| feat\.? | ft\.? )\s*"""))[0].trim()
        val dash = t.split(" - ", limit = 2)
        if (dash.size == 2 && (a.isBlank() || dash[0].trim().equals(a, true))) { a = dash[0].trim(); t = dash[1].trim() }
        return t to a
    }

    /** The best answer for this song: the title must match, and timed lyrics must be for a recording of about the same length. */
    internal fun pick(json: String, title: String, artist: String, durationMs: Long, /** Only with the right singer. */ sure: Boolean = false): String? {
        val a = runCatching { JSONArray(json) }.getOrNull() ?: return null
        fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        val want = norm(title); val by = norm(artist)
        val secs = durationMs / 1000.0
        data class Hit(val text: String, val timed: Boolean, val score: Double)
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
            val name = norm(o.optString("trackName")); val who = norm(o.optString("artistName"))
            if (name.isEmpty() || !(name == want || name.startsWith("$want ") || want.startsWith("$name "))) return@mapNotNull null
            val sameArtist = by.isNotEmpty() && who.isNotEmpty() && who.replace(" ", "").let { w -> val b = by.replace(" ", ""); w.contains(b) || b.contains(w) }; if (sure && !sameArtist) return@mapNotNull null
            if (by.isNotEmpty() && !sameArtist && name != want) return@mapNotNull null
            val off = if (secs > 0) abs(o.optDouble("duration", 0.0) - secs) else 0.0
            val synced = o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            val plain = o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
            // Timed lines for a different cut would run out of step: use the words without the timing instead.
            val timed = synced != null && off <= 4
            val text = (if (timed) synced else plain ?: synced?.let { s -> s.lines().joinToString("\n") { it.replace(Regex("""\[[^]]*]\s*"""), "") } }) ?: return@mapNotNull null
            Hit(text.trim(), timed, (if (timed) 40.0 else 0.0) + (if (sameArtist) 100.0 else 0.0) + (if (name == want) 20.0 else 0.0) - minOf(off, 30.0))
        }.filter { by.isEmpty() || it.score >= 60 || it.timed }.maxByOrNull { it.score }?.text
    }
}

/** The words of the song playing now, looked for as soon as it starts: in the file, on the phone, then online. */
object SongLyrics {
    class Words(val text: String?, val problem: String? = null, internal val asked: Boolean = false) { val timed: List<Pair<Long, String>> = text?.let { com.abhi.musicapp.ui.screens.parseLrc(it) }.orEmpty() }
    private val kept = android.util.LruCache<String, Words>(30)
    private val one = kotlinx.coroutines.sync.Mutex()
    private fun key(id: Long, title: String, artist: String) = "$id|$title|$artist"
    suspend fun load(c: Context, id: Long, title: String, artist: String, durationMs: Long, online: Boolean): Words = one.withLock {
        kept.get(key(id, title, artist))?.let { if (it.text != null || it.asked || !online) return@withLock it }
        val here = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            (if (id < 0) null else EmbeddedLyrics.read(c, android.content.ContentUris.withAppendedId(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id))) ?: DownloadedLyrics.read(c, id)
        }
        val w = if (here != null || !online || id == -1L) Words(here) else try { Words(OnlineLyrics.find(c, id, title, artist, durationMs), asked = true) } catch (e: com.abhi.musicapp.online.OnlineException) { Words(null, e.message) }
        if (w.problem == null) kept.put(key(id, title, artist), w)
        w
    }
    /** The line being sung at [at], or "" between lines. */
    fun line(w: Words?, at: Long): String { val t = w?.timed.orEmpty(); val i = t.indexOfLast { it.first <= at }; return if (i < 0) "" else t[i].second.trim() }
}
