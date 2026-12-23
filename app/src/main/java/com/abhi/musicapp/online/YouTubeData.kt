package com.abhi.musicapp.online

import android.content.Context
import com.abhi.musicapp.download.DownloadEngine
import com.abhi.musicapp.download.RemotePlaylist
import com.abhi.musicapp.download.RemoteTrack
import com.abhi.musicapp.download.SongMatch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Names and lengths from YouTube in about a second, from the same public service its own pages use. No account, no key. The
 * download engine can read the same things but takes several seconds to start, so it is asked only when this has no answer.
 */
object YouTubeData {
    private const val API = "https://www.youtube.com/youtubei/v1/"
    private fun ask(what: String, body: JSONObject.() -> Unit): String {
        val o = JSONObject().put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20261201.00.00").put("hl", "en"))); o.body()
        return Net.post("$API$what?prettyPrint=false", o.toString(), "YouTube")
    }

    /** Videos for some words, best first. Blocking. */
    internal fun search(words: String): List<SongMatch.Candidate> = parseSearch(ask("search") { put("query", words).put("params", "EgIQAQ==") })

    /** All songs of a playlist: YouTube gives a hundred at a time and says how to ask for the next. True: the last page wasn't reached. Blocking. */
    internal fun playlist(id: String, most: Int = 5_000): Pair<RemotePlaylist, Boolean> {
        val first = ask("browse") { put("browseId", "VL$id") }; val p = parsePlaylist(first).first
        val songs = LinkedHashMap<String, RemoteTrack>(); p.tracks.forEach { songs[it.id] = it }
        val next = ArrayDeque(nextPages(first)); val asked = HashSet<String>(); var pages = 0
        while (next.isNotEmpty() && songs.size < most && pages < 60) {
            val t = next.removeFirst(); if (!asked.add(t)) continue; pages++
            val page = ask("browse") { put("continuation", t) }; val more = parsePlaylist(page).first.tracks.filter { it.id !in songs }
            if (more.isNotEmpty()) { more.forEach { songs[it.id] = it }; next.addAll(nextPages(page)) }
        }
        return RemotePlaylist(p.title, songs.values.toList()) to next.isNotEmpty()
    }
    /** What to ask with for the pages that follow. */
    internal fun nextPages(json: String): List<String> {
        val out = ArrayList<String>()
        walk(JSONObject(json)) { k, v -> if (k == "continuationItemViewModel" || k == "continuationItemRenderer") walk(v) { k2, c -> if (k2 == "continuationCommand") c.optString("token").ifBlank { null }?.let { out += it } } }
        return out.distinct()
    }

    /** What a link holds. A single video needs only its name; a long playlist is finished by the download engine. */
    suspend fun read(c: Context, link: String): RemotePlaylist {
        val list = YouTube.playlistId(link); val video = YouTube.videoId(link)
        try {
            if (list == null && video != null) { val t = YouTube.song(video); return RemotePlaylist(t.title, listOf(RemoteTrack(video, t.title, t.artist, 0, YouTube.watch(video)))) }
            if (list != null) { val (p, more) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { playlist(list) }; if (!more && p.tracks.isNotEmpty()) return p }
        } catch (_: OnlineException) { } catch (_: org.json.JSONException) { }
        return DownloadEngine.current.inspect(c, link)
    }

    private fun walk(o: Any?, f: (String, JSONObject) -> Unit) {
        when (o) {
            is JSONObject -> o.keys().forEach { k -> val v = o.opt(k); if (v is JSONObject) f(k, v); walk(v, f) }
            is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i), f)
        }
    }
    private fun words(o: JSONObject?): String = o?.optString("simpleText")?.ifBlank { null } ?: o?.optJSONArray("runs")?.let { a -> (0 until a.length()).joinToString("") { a.getJSONObject(it).optString("text") } }.orEmpty()
    /** "4:28" or "1:02:03" in seconds; 0 when it is something else ("LIVE"). */
    internal fun seconds(t: String): Int = if (!Regex("""\d{1,2}(:\d{2}){1,2}""").matches(t.trim())) 0 else t.trim().split(":").fold(0) { a, p -> a * 60 + p.toInt() }

    internal fun parseSearch(json: String): List<SongMatch.Candidate> {
        val out = ArrayList<SongMatch.Candidate>()
        walk(JSONObject(json)) { k, v ->
            if (k == "videoRenderer") { val id = v.optString("videoId"); val secs = seconds(words(v.optJSONObject("lengthText")))
                if (id.length == 11 && secs > 0) out += SongMatch.Candidate(YouTube.watch(id), words(v.optJSONObject("title")), words(v.optJSONObject("ownerText")), secs) }
            if (k == "lockupViewModel") song(v)?.takeIf { it.durationSec > 0 }?.let { out += SongMatch.Candidate(it.url, it.title, it.artist, it.durationSec) }
        }
        return out
    }

    internal fun parsePlaylist(json: String): Pair<RemotePlaylist, Boolean> {
        val o = JSONObject(json); val out = ArrayList<RemoteTrack>(); var more = false
        walk(o) { k, v ->
            if (k == "lockupViewModel") song(v)?.let { out += it }
            if (k == "playlistVideoRenderer") { val id = v.optString("videoId"); if (id.length == 11) out += RemoteTrack(id, words(v.optJSONObject("title")), channel(words(v.optJSONObject("shortBylineText"))), v.optString("lengthSeconds").toIntOrNull() ?: 0, YouTube.watch(id)) }
            if (k == "continuationItemRenderer" || k == "continuationItemViewModel") more = true
        }
        val title = o.optJSONObject("metadata")?.optJSONObject("playlistMetadataRenderer")?.optString("title").orEmpty()
        return RemotePlaylist(title.ifBlank { "YouTube playlist" }, out.distinctBy { it.id }) to (more && out.size >= 100)
    }

    private fun song(v: JSONObject): RemoteTrack? {
        val id = v.optString("contentId"); if (id.length != 11 || !v.optString("contentType").endsWith("VIDEO")) return null
        val m = v.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val title = m.optJSONObject("title")?.optString("content").orEmpty(); if (title.isBlank() || title == "[Private video]" || title == "[Deleted video]") return null
        val by = m.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows")?.optJSONObject(0)?.optJSONArray("metadataParts")?.optJSONObject(0)?.optJSONObject("text")?.optString("content").orEmpty()
        var secs = 0; walk(v.optJSONObject("contentImage")) { k, b -> if (k == "thumbnailBadgeViewModel" && secs == 0) secs = seconds(b.optString("text")) }
        return RemoteTrack(id, title, channel(by), secs, YouTube.watch(id))
    }
    private fun channel(s: String) = s.removePrefix("by ").removeSuffix(" - Topic").removeSuffix("VEVO").trim()
}
