package com.abhi.musicapp.online

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import android.content.Context
import com.abhi.musicapp.download.DownloadException
import com.abhi.musicapp.download.SpotifyPlaylists
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A playlist that lives on another service. The app keeps a copy of its song list and brings it up to date by itself. */
data class SyncedPlaylist(val link: String, val platform: String, val title: String, val updatedAt: Long, val tracks: List<OnlineTrack>) {
    fun toJson(): JSONObject = JSONObject().put("link", link).put("p", platform).put("t", title).put("at", updatedAt).put("s", JSONArray().also { a -> tracks.forEach { a.put(it.toJson()) } })
}

internal fun syncedFrom(o: JSONObject): SyncedPlaylist? = runCatching {
    val a = o.getJSONArray("s")
    SyncedPlaylist(o.getString("link"), o.getString("p"), o.getString("t"), o.optLong("at"), (0 until a.length()).mapNotNull { onlineTrackFrom(a.getJSONObject(it)) })
}.getOrNull()

/** Public or link-shared playlists from YouTube, YouTube Music, Spotify and Apple Music. Reading only: nothing is changed there, and no login is asked for. */
object SyncedPlaylists {
    /** Starts the "link" of a list that came from a file: there is nothing to bring it up to date from. */
    const val FILE = "file:"
    /** Older than this, a copy is brought up to date when the app is opened; [CLOSED_MS] while it is closed. */
    const val STALE_MS = 10 * 60_000L
    const val CLOSED_MS = 3 * 3600_000L
    /** Goes up when a list changed, so open pages read it again. */
    val version = androidx.compose.runtime.mutableIntStateOf(0)
    private val one = kotlinx.coroutines.sync.Mutex()
    /** Whether [p] comes from a link and so can be kept in step. */
    fun live(p: SyncedPlaylist) = !p.link.startsWith(FILE)
    private fun file(c: Context) = File(c.filesDir, "synced_playlists.json")

    @Synchronized fun load(c: Context): List<SyncedPlaylist> = runCatching {
        val a = JSONArray(file(c).readText()); (0 until a.length()).mapNotNull { syncedFrom(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized private fun save(c: Context, l: List<SyncedPlaylist>) {
        val tmp = File(c.filesDir, "synced_playlists.tmp"); tmp.writeText(JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()); tmp.renameTo(file(c))
    }

    @Synchronized fun remove(c: Context, link: String) = save(c, load(c).filterNot { it.link == link })
    /** Adds the ones not here yet (from a backup). */
    @Synchronized fun merge(c: Context, more: List<SyncedPlaylist>) { if (more.isNotEmpty()) { val have = load(c); save(c, have + more.filter { m -> have.none { it.link == m.link } }) } }

    /** Which service a playlist link belongs to, or null when it isn't one the app can read. */
    fun platform(link: String): String? = when {
        SpotifyPlaylists.isSpotifyLink(link) && (SpotifyPlaylists.playlistId(link) != null || link.contains("spotify.link", true)) -> "Spotify"
        applePlaylist(link) != null -> "Apple Music"
        YouTube.playlistId(link) != null -> if (link.contains("music.youtube", true)) "YouTube Music" else "YouTube"
        else -> null
    }

    private fun applePlaylist(link: String) = Regex("""music\.apple\.com/([a-z]{2})/playlist/(?:[^/?#]+/)?(pl\.[A-Za-z0-9.-]+)""", RegexOption.IGNORE_CASE).find(link)

    /** One address per playlist, whatever extras the share link carries, so adding it twice doesn't make two. */
    internal fun tidy(link: String): String = when (platform(link)) {
        "Spotify" -> SpotifyPlaylists.playlistId(link)?.let { "https://open.spotify.com/playlist/$it" } ?: link.trim()
        "Apple Music" -> applePlaylist(link)!!.let { "https://music.apple.com/${it.groupValues[1].lowercase()}/playlist/${it.groupValues[2]}" }
        "YouTube Music" -> "https://music.youtube.com/playlist?list=" + YouTube.playlistId(link)
        "YouTube" -> "https://www.youtube.com/playlist?list=" + YouTube.playlistId(link)
        else -> link.trim()
    }

    /** Reads the playlist from its service and keeps it. Used for adding and for bringing up to date. */
    suspend fun sync(c: Context, link: String): SyncedPlaylist {
        val at = tidy(link); val from = platform(at) ?: throw OnlineException("That isn't a playlist link the app can read.")
        val (title, tracks) = try {
            when (from) {
                "Spotify" -> SpotifyPlaylists.read(at).let { it.title to it.tracks.map(Charts::fromRemote) }
                "Apple Music" -> apple(at)
                // The same reader handles both; the plain YouTube address is the one it knows best.
                else -> YouTubeData.read(c, "https://www.youtube.com/playlist?list=" + YouTube.playlistId(at)).let { it.title to it.tracks.map(Charts::fromRemote) }
            }
        } catch (e: DownloadException) { throw OnlineException(e.message ?: "That playlist can't be read.") }
        if (tracks.isEmpty()) throw OnlineException("That playlist is empty or private.")
        val p = SyncedPlaylist(at, from, title.ifBlank { "$from playlist" }, System.currentTimeMillis(), tracks.distinctBy { it.id })
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { put(c, p) }
        return p
    }

    /** What came in: how many songs, and in which list (its name, when it was only one). */
    data class News(val songs: Int, val lists: Int, val name: String)

    /** Brings up to date the lists whose copy is older than [olderMs]. One that can't be read now keeps its copy and is tried again next time. */
    suspend fun refreshStale(c: Context, olderMs: Long = STALE_MS): News = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { one.withLock {
        var songs = 0; val names = ArrayList<String>()
        load(c).filter { live(it) && System.currentTimeMillis() - it.updatedAt > olderMs }.forEach { p ->
            try { val new = added(p, sync(c, p.link)); if (new > 0) { songs += new; names += p.title } } catch (_: OnlineException) { }
        }
        News(songs, names.size, names.firstOrNull().orEmpty())
    } }
    internal fun added(old: SyncedPlaylist, now: SyncedPlaylist): Int { val had = old.tracks.mapTo(HashSet()) { it.id }; return now.tracks.count { it.id !in had } }

    internal fun keep(c: Context, p: SyncedPlaylist) = put(c, p)
    @Synchronized private fun put(c: Context, p: SyncedPlaylist) { val l = load(c); val had = l.firstOrNull { it.link == p.link }; save(c, if (had != null) l.map { if (it.link == p.link) p else it } else listOf(p) + l) ; if (had == null || had.tracks.map { it.id } != p.tracks.map { it.id }) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { version.intValue++ } }

    private suspend fun apple(link: String): Pair<String, List<OnlineTrack>> {
        val cc = applePlaylist(link)!!.groupValues[1].lowercase()
        val (title, ids) = parseApple(Net.text(link, "Apple Music"))
        return title to Charts.byId(ids, cc)
    }

    /** Apple's playlist page describes itself for search engines: its name and the address of each song. */
    internal fun parseApple(html: String): Pair<String, List<String>> {
        val o = Regex("""<script[^>]*application/ld\+json[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).findAll(html)
            .mapNotNull { m -> runCatching { JSONObject(m.groupValues[1].trim()) }.getOrNull() }.firstOrNull { it.optString("@type") == "MusicPlaylist" }
            ?: throw OnlineException("Apple Music didn't share this playlist. It must be public.")
        val a = o.optJSONArray("track") ?: JSONArray()
        return o.optString("name") to (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.optString("url")?.let { Regex("""(\d+)(?:[?#].*)?$""").find(it)?.groupValues?.get(1) } }
    }
}
