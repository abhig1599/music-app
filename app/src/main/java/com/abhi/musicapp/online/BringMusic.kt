package com.abhi.musicapp.online

import android.content.Context
import android.net.Uri
import com.abhi.musicapp.download.RemoteTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.zip.ZipInputStream

/**
 * Lists from files: the copy of a library that Spotify ("Download your data") and Google (Takeout) hand to its owner, and the
 * song tables that export tools make. This is how liked songs come over: they are private, so no link leads to them. The files
 * are read on the phone; no login is involved.
 */
object BringMusic {
    /** [ids]: a YouTube list that names its videos by number only; their titles are asked for afterwards. */
    class Found(val name: String, val platform: String, val songs: List<RemoteTrack>, val ids: List<String> = emptyList())

    /** Everything that looks like a playlist link in [text], each once. */
    fun links(text: String): List<String> = Regex("""(https?://|spotify:)\S+""").findAll(text).map { it.value.trimEnd(',', ';', ')') }.filter { SyncedPlaylists.platform(it) != null }.map { SyncedPlaylists.tidy(it) }.distinct().toList()

    /** Reads the picked files and keeps their lists. Returns the lists that were kept. */
    suspend fun files(c: Context, uris: List<Uri>, onStep: (String) -> Unit = {}): List<SyncedPlaylist> = withContext(Dispatchers.IO) {
        val found = uris.flatMap { u -> val name = nameOf(c, u); try { c.contentResolver.openInputStream(u)?.use { read(name, it) }.orEmpty() } catch (_: java.io.IOException) { emptyList() } }
        if (found.isEmpty()) throw OnlineException("No songs were found in there. Pick the zip from Spotify, Google or Apple, or a .json or .csv song list.")
        found.mapNotNull { f ->
            val named = if (f.ids.isEmpty()) emptyList() else { onStep("${f.name}: reading ${f.ids.size} names"); names(f.ids) }
            val tracks = f.songs.map(Charts::fromRemote) + named; if (tracks.isEmpty()) return@mapNotNull null
            SyncedPlaylist(SyncedPlaylists.FILE + f.platform + "/" + f.name, f.platform, f.name, System.currentTimeMillis(), tracks.distinctBy { it.id }).also { SyncedPlaylists.keep(c, it) }
        }.ifEmpty { throw OnlineException("The songs in there couldn't be read.") }
    }

    private suspend fun names(ids: List<String>): List<OnlineTrack> = ids.distinct().take(1_000).chunked(8).flatMap { part -> coroutineScope { part.map { id -> async { try { YouTube.song(id) } catch (_: OnlineException) { null } } }.awaitAll() } }.filterNotNull()
    private fun nameOf(c: Context, u: Uri): String = runCatching { c.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: u.lastPathSegment.orEmpty()

    private const val MOST = 30_000_000 // no song list is bigger
    internal fun read(name: String, input: java.io.InputStream): List<Found> { val apple = Apple(); return read(name, input, apple, 0) + apple.found() }
    private fun read(name: String, input: java.io.InputStream, apple: Apple, deep: Int): List<Found> {
        if (!name.endsWith(".zip", true)) return part(name, text(input), apple)
        val out = ArrayList<Found>(); val z = ZipInputStream(input)
        while (true) { val e = z.nextEntry ?: break; val n = e.name.substringAfterLast('/'); if (e.isDirectory || n.startsWith("StreamingHistory", true)) continue
            if (n.endsWith(".zip", true)) { if (deep < 3) out += read(n, z, apple, deep + 1) } // Apple packs zips inside its zip
            else if (n.endsWith(".json", true) || n.endsWith(".csv", true)) out += part(n, text(z), apple) }
        return out
    }
    /** Apple's export ("Apple Media Services information"): the library's songs, and playlists that name them by number. */
    private class Apple {
        private val songs = LinkedHashMap<RemoteTrack, List<String>>(); private val lists = ArrayList<Pair<String, List<String>>>()
        fun take(a: org.json.JSONArray) { for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue
            val items = o.optJSONArray("Playlist Item Identifiers")
            if (items != null) lists += o.optString("Title") to (0 until items.length()).map { items.opt(it).toString() }
            else song(o.optString("Title"), o.optString("Artist"), "")?.let { t -> if (o.has("Artist")) songs[t] = o.keys().asSequence().filter { it.contains("Identifier", true) }.map { o.opt(it).toString() }.toList() } } }
        fun found(): List<Found> { val by = HashMap<String, RemoteTrack>(); songs.forEach { (t, ids) -> ids.forEach { by[it] = t } }
            return listOfNotNull(songs.keys.toList().takeIf { it.isNotEmpty() }?.let { Found("Library songs", "Apple Music", it) }) + lists.mapNotNull { (n, ids) -> ids.mapNotNull { by[it] }.takeIf { it.isNotEmpty() }?.let { Found(n.ifBlank { "Apple Music playlist" }, "Apple Music", it) } } }
    }
    private fun text(i: java.io.InputStream): String { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16_384); while (o.size() < MOST) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n) }; return o.toString("UTF-8").removePrefix("\uFEFF") }
    private fun part(name: String, text: String, apple: Apple): List<Found> = runCatching { if (text.trimStart().startsWith("[")) { apple.take(org.json.JSONArray(text)); emptyList() } else if (text.trimStart().startsWith("{")) spotify(JSONObject(text)) else listOfNotNull(table(name, text)) }.getOrDefault(emptyList())

    private fun song(title: String, artist: String, uri: String): RemoteTrack? {
        if (title.isBlank()) return null
        val sp = Regex("""track[:/]([A-Za-z0-9]{22})""").find(uri)?.groupValues?.get(1)
        return RemoteTrack(if (sp != null) "sp_$sp" else "li_" + Integer.toHexString((title + "|" + artist).lowercase().hashCode()), title.trim(), artist.trim(), 0, "")
    }

    /** Spotify's own export: YourLibrary.json (liked songs) and Playlist1.json (every playlist). */
    internal fun spotify(o: JSONObject): List<Found> {
        val out = ArrayList<Found>()
        o.optJSONArray("tracks")?.let { a -> val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { song(it.optString("track"), it.optString("artist"), it.optString("uri")) }; if (l.isNotEmpty()) out += Found("Liked songs", "Spotify", l) }
        o.optJSONArray("playlists")?.let { a -> for (i in 0 until a.length()) { val p = a.optJSONObject(i) ?: continue; val items = p.optJSONArray("items") ?: continue
            val l = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optJSONObject("track") }.mapNotNull { song(it.optString("trackName"), it.optString("artistName"), it.optString("trackUri")) }
            if (l.isNotEmpty()) out += Found(p.optString("name").ifBlank { "Spotify playlist" }, "Spotify", l) } }
        return out
    }

    /** A table with a heading row: Google Takeout's lists, Exportify, and other tools that write title and artist. */
    internal fun table(name: String, text: String): Found? {
        val rows = rows(text); val head = rows.firstOrNull { r -> r.any { it.contains("video id", true) || it.contains("track", true) || it.contains("title", true) || it.contains("song", true) || it.contains("item description", true) } } ?: return null
        val h = head.map { it.trim().lowercase() }; val body = rows.drop(rows.indexOf(head) + 1)
        val liked = h.indexOf("item description"); val pref = h.indexOf("preference")
        if (liked >= 0 && pref >= 0) return body.filter { it.getOrNull(pref).orEmpty().uppercase() in setOf("LIKE", "LOVE", "FAVORITE") }.mapNotNull { row -> val d = row.getOrNull(liked).orEmpty(); song(d.substringAfter(" - ", d), d.substringBefore(" - ", ""), "") }.takeIf { it.isNotEmpty() }?.let { Found("Liked songs", "Apple Music", it) }
        val video = h.indexOf("video id"); val title = h.indexOfFirst { it in setOf("track name", "song title", "title", "track", "song", "name", "song name") }
        val who = h.indexOfFirst { it.startsWith("artist") }; val uri = h.indexOfFirst { it == "track uri" || it == "spotify id" || it == "spotify uri" || it.startsWith("track uri") }
        val google = video >= 0; val label = name.substringBeforeLast('.').replace('_', ' ').removeSuffix("-videos").removeSuffix(" videos").trim().let { if (it.equals("music library songs", true)) "Library songs" else it }.ifBlank { "Playlist" }.replaceFirstChar { it.uppercase() }
        if (google && title < 0) { val ids = body.mapNotNull { r -> r.getOrNull(video)?.trim()?.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) } }; return if (ids.isEmpty()) null else Found(label, "YouTube Music", emptyList(), ids) }
        if (title < 0) return null
        val l = body.mapNotNull { r -> val t = r.getOrNull(title).orEmpty(); val a = r.getOrNull(who).orEmpty(); val v = r.getOrNull(video)?.trim().orEmpty()
            if (google && v.length == 11 && t.isNotBlank()) RemoteTrack(v, t.trim(), a.trim(), 0, YouTube.watch(v)) else song(t, a.replace(";", ", "), r.getOrNull(uri).orEmpty()) }
        return if (l.isEmpty()) null else Found(label, if (google) "YouTube Music" else if (uri >= 0) "Spotify" else "File", l)
    }

    /** Comma-separated rows; quoted fields may hold commas, quotes and line breaks. */
    internal fun rows(text: String): List<List<String>> {
        val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val f = StringBuilder(); var quoted = false; var i = 0
        fun field() { row.add(f.toString()); f.setLength(0) }; fun end() { field(); if (row.any { it.isNotBlank() }) out.add(row); row = ArrayList() }
        while (i < text.length) { val c = text[i]
            when { quoted -> if (c == '"') { if (text.getOrNull(i + 1) == '"') { f.append('"'); i++ } else quoted = false } else f.append(c)
                c == '"' -> quoted = true; c == ',' -> field(); c == '\n' -> end(); c != '\r' -> f.append(c) }
            i++ }
        end(); return out
    }
}
