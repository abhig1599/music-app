package com.abhi.musicapp.library

import android.content.Context
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.SavedOnline
import com.abhi.musicapp.online.onlineTrackFrom
import com.abhi.musicapp.online.toJson
import org.json.JSONArray
import org.json.JSONObject

/**
 * One file with everything the user made in the app: playlists, saved online songs, listening history, play counts,
 * corrected song names and settings. Songs themselves are not in it, and neither are passwords, keys or logins.
 * Songs are described by name, artist and length, so playlists find them again on a new phone.
 */
object Backup {
    private const val KIND = "just-music-backup"
    private val PREFS = listOf("music_app_prefs", "sound", "eq", "headphones", "transitions", "visibility", "mine")
    /** Belongs to this installation rather than to the user. */
    private val SKIP = setOf("onboarding_done", "update_checked_at", "usage_ms", "usage_days")

    data class Result(val playlists: Int, val songsFound: Int, val songsMissing: Int, val listens: Int)

    fun create(c: Context): String {
        val songs = LibraryRepository.queryRaw(c).associateBy { it.id }
        fun ref(id: Long): JSONObject? = OnlineTracks.get(id)?.let { JSONObject().put("online", it.toJson()) }
            ?: songs[id]?.let { JSONObject().put("t", it.title).put("a", it.artist).put("d", it.durationMs) }
        val o = JSONObject().put("kind", KIND).put("version", 1).put("made", System.currentTimeMillis())
        o.put("playlists", JSONArray().also { a -> PlaylistStore(c).load().forEach { p ->
            a.put(JSONObject().put("name", p.name).put("songs", JSONArray().also { s -> p.songIds.forEach { id -> ref(id)?.let { s.put(it) } } })) } })
        o.put("saved", JSONArray().also { a -> SavedOnline.load(c).forEach { a.put(it.toJson()) } })
        o.put("synced", JSONArray().also { a -> com.abhi.musicapp.online.SyncedPlaylists.load(c).forEach { a.put(it.toJson()) } })
        o.put("listens", ListenLog.raw(c))
        o.put("plays", JSONArray().also { a -> songs.keys.forEach { id -> val n = PlayCounts.get(c, id); if (n > 0) a.put(ref(id)!!.put("n", n)) } })
        o.put("details", JSONArray().also { a -> SongDetails.all(c).forEach { (id, f) -> ref(id)?.let { a.put(it.put("ft", f.title).put("fa", f.artist).put("fal", f.album)) } } })
        o.put("settings", JSONObject().also { all -> PREFS.forEach { name ->
            val p = JSONObject()
            c.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) -> if (k !in SKIP) when (v) {
                is Boolean -> p.put(k, JSONArray().put("b").put(v)); is Int -> p.put(k, JSONArray().put("i").put(v)); is Long -> p.put(k, JSONArray().put("l").put(v))
                is Float -> p.put(k, JSONArray().put("f").put(v.toDouble())); is String -> p.put(k, JSONArray().put("s").put(v))
                is Set<*> -> p.put(k, JSONArray().put("set").put(JSONArray(v.map { it.toString() })))
            } }
            all.put(name, p)
        } })
        return o.toString()
    }

    /** Puts a backup back. Playlists are merged into the ones here, never replaced; history is taken only when there is none here. */
    fun restore(c: Context, text: String): Result {
        val o = runCatching { JSONObject(text) }.getOrNull()?.takeIf { it.optString("kind") == KIND } ?: throw IllegalArgumentException("This isn't a Just Music backup.")
        if (o.optInt("version") > 1) throw IllegalArgumentException("This backup is from a newer version of the app. Update the app first.")
        val lib = LibraryRepository.queryRaw(c); var found = 0; var missing = 0
        val byName = lib.groupBy { key(it.title, it.artist) }
        fun find(r: JSONObject): Long? {
            r.optJSONObject("online")?.let { j -> val t = onlineTrackFrom(j) ?: return null; PlaylistOnline.keep(c, t); return t.id }
            val d = r.optLong("d")
            return byName[key(r.optString("t"), r.optString("a"))]?.minByOrNull { kotlin.math.abs(it.durationMs - d) }?.takeIf { kotlin.math.abs(it.durationMs - d) < 5_000 }?.id
        }
        val details = o.optJSONArray("details") ?: JSONArray()
        val fixes = HashMap(SongDetails.all(c))
        for (r in list(details)) find(r)?.let { fixes.putIfAbsent(it, SongDetails.Fix(r.getString("ft"), r.optString("fa"), r.optString("fal"))) }
        if (fixes.isNotEmpty()) SongDetails.saveAll(c, fixes)
        val store = PlaylistStore(c); val lists = list(o.optJSONArray("playlists") ?: JSONArray())
        lists.forEach { p ->
            val ids = list(p.getJSONArray("songs")).mapNotNull { r -> find(r).also { if (it == null) missing++ else found++ } }
            val name = p.getString("name"); val have = store.load().firstOrNull { it.name == name }?.songIds
            if (have == null) store.create(name)
            store.addSongs(name, ids.filter { it !in have.orEmpty() })
        }
        val saved = SavedOnline.load(c); val back = list(o.optJSONArray("saved") ?: JSONArray()).mapNotNull { onlineTrackFrom(it) }
        SavedOnline.save(c, (saved + back).distinctBy { it.id })
        list(o.optJSONArray("synced") ?: JSONArray()).mapNotNull { com.abhi.musicapp.online.syncedFrom(it) }.let { com.abhi.musicapp.online.SyncedPlaylists.merge(c, it) }
        val history = o.optString("listens"); val took = history.isNotBlank() && ListenLog.load(c).isEmpty()
        if (took) ListenLog.restore(c, history)
        val plays = c.getSharedPreferences("play_counts", Context.MODE_PRIVATE)
        list(o.optJSONArray("plays") ?: JSONArray()).forEach { r -> find(r)?.let { id -> if (PlayCounts.get(c, id) < r.optInt("n")) PlayCounts.set(plays, id, r.optInt("n")) } }
        o.optJSONObject("settings")?.let { all -> PREFS.forEach { name -> all.optJSONObject(name)?.let { p ->
            val e = c.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            p.keys().forEach { k -> if (k !in SKIP) { val v = p.getJSONArray(k); when (v.getString(0)) {
                "b" -> e.putBoolean(k, v.getBoolean(1)); "i" -> e.putInt(k, v.getInt(1)); "l" -> e.putLong(k, v.getLong(1)); "f" -> e.putFloat(k, v.getDouble(1).toFloat())
                "s" -> e.putString(k, v.getString(1)); "set" -> e.putStringSet(k, v.getJSONArray(1).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }) } } }
            e.commit()
        } } }
        return Result(lists.size, found, missing, if (took) ListenLog.load(c).size else 0)
    }

    private fun list(a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    private fun key(t: String, a: String) = t.trim().lowercase() + "|" + a.trim().lowercase()
}

/** Online songs that were added to a playlist: what a playlist needs to show and play them again. */
object PlaylistOnline {
    private fun file(c: Context) = java.io.File(c.applicationContext.filesDir, "playlist_online.json")
    private fun load(c: Context) = runCatching { val a = JSONArray(file(c).readText()); (0 until a.length()).mapNotNull { onlineTrackFrom(a.getJSONObject(it)) } }.getOrDefault(emptyList())

    @Synchronized fun keep(c: Context, t: com.abhi.musicapp.online.OnlineTrack) {
        val l = load(c); if (l.any { it.id == t.id }) return
        val a = JSONArray(); (l + t).forEach { a.put(it.toJson()) }
        file(c).writeText(a.toString())
    }

    fun songs(c: Context): List<Song> = load(c).mapNotNull { if (it.source == com.abhi.musicapp.online.OnlineSource.SERVER) com.abhi.musicapp.online.HomeServer.refresh(c, it) else it }
        .also { OnlineTracks.remember(it) }.map { it.toSong() }
}
