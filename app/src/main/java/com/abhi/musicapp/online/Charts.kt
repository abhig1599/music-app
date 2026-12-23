package com.abhi.musicapp.online

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.abhi.musicapp.download.SongMatch
import android.content.Context
import android.telephony.TelephonyManager
import com.abhi.musicapp.download.DownloadException
import com.abhi.musicapp.download.DownloadEngine
import com.abhi.musicapp.download.RemoteTrack
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/**
 * What everyone is listening to, and a search over nearly every released song. The names, covers and 30-second previews come
 * from Apple's public charts and iTunes Search; the Top 100 lists are YouTube's own public playlists. No account or key.
 * The songs themselves play in YouTube's player.
 */
object Charts {
    /** [genre] is Apple's genre number; [list] a YouTube playlist. Neither: the most played songs of the country. */
    data class Chart(val label: String, val genre: Int? = null, val list: String? = null)

    private const val YT_INDIA = "PL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq"
    private const val YT_US = "PL4fGSI1pDJn6O1LS0XSdF3RyO0Rq_LDeI"
    private const val YT_WORLD = "PL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kM"

    /** The country of the SIM or network, else the phone's region: charts differ a lot between countries. */
    fun country(ctx: Context): String {
        val t = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        return listOf(t?.networkCountryIso, t?.simCountryIso, java.util.Locale.getDefault().country).firstOrNull { it?.length == 2 }?.lowercase() ?: "us"
    }

    fun forCountry(cc: String): List<Chart> {
        val india = listOf(Chart("Bollywood", 1263), Chart("Tamil", 1264), Chart("Telugu", 1265), Chart("Devotional", 1267))
        val all = listOf(Chart("Pop", 14), Chart("Hip-hop", 18), Chart("K-pop", 51), Chart("Electronic", 7), Chart("Rock", 21))
        val local = when (cc) { "in" -> YT_INDIA; "us" -> YT_US; else -> null }
        return listOfNotNull(local?.let { Chart("YouTube Top 100", list = it) }, Chart("Most played"), Chart("Worldwide", list = YT_WORLD)) + (if (cc == "in") india + all else all)
    }

    /** The songs of [c]. For a YouTube list, the first 15 arrive at once through [first]; the full 100 takes a few seconds more. */
    suspend fun songs(ctx: Context, c: Chart, cc: String, first: (List<OnlineTrack>) -> Unit = {}): List<OnlineTrack> = when {
        c.list != null -> {
            val top = runCatching { parseFeed(Net.text("https://www.youtube.com/feeds/videos.xml?playlist_id=${c.list}", "YouTube")) }.getOrDefault(emptyList())
            if (top.isNotEmpty()) first(top)
            try { YouTubeData.read(ctx, "https://www.youtube.com/playlist?list=${c.list}").tracks.map { fromRemote(it) } }
            catch (e: DownloadException) { top.ifEmpty { throw OnlineException(e.message ?: "YouTube's chart can't be read right now.") } }
        }
        c.genre != null -> parseGenre(Net.text("https://itunes.apple.com/$cc/rss/topsongs/limit=100/genre=${c.genre}/json", "The chart"))
        else -> {
            val a = runCatching { JSONObject(Net.text("https://rss.marketingtools.apple.com/api/v2/$cc/music/most-played/100/songs.json", "The chart")).getJSONObject("feed").getJSONArray("results") }
                .getOrElse { if (it is OnlineException) throw it; throw OnlineException("The chart can't be read right now.") }
            byId((0 until a.length()).map { a.getJSONObject(it).getString("id") }, cc)
        }
    }

    suspend fun search(q: String, cc: String): List<OnlineTrack> =
        parseSongs(Net.text("https://itunes.apple.com/search?media=music&entity=song&limit=50&country=$cc&term=" + Net.q(q), "The song search"))

    /** Songs by Apple's song numbers, in the order given. */
    suspend fun byId(ids: List<String>, cc: String): List<OnlineTrack> = coroutineScope {
        val found = ids.distinct().chunked(150).map { part -> async { parseSongs(Net.text("https://itunes.apple.com/lookup?country=$cc&id=" + part.joinToString(","), "The song list")) } }.awaitAll().flatten()
        val order = ids.withIndex().associate { "it:" + it.value to it.index }
        found.sortedBy { order[it.key] ?: Int.MAX_VALUE }
    }

    internal fun parseSongs(json: String): List<OnlineTrack> {
        val a = runCatching { JSONObject(json).getJSONArray("results") }.getOrNull() ?: throw OnlineException("The song search sent an answer the app can't read.")
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i)?.takeIf { it.optString("kind") == "song" } ?: return@mapNotNull null
            OnlineTrack(OnlineSource.YOUTUBE, "it:" + o.optLong("trackId"), o.optString("trackName"), o.optString("artistName"), (o.optLong("trackTimeMillis") / 1000).toInt(),
                o.optString("previewUrl"), artUrl = cover(o.optString("artworkUrl100")), pageUrl = o.optString("trackViewUrl").ifBlank { null })
        }.distinctBy { (it.title + "|" + it.artist).lowercase() } // the same recording on a single and an album
    }

    internal fun parseGenre(json: String): List<OnlineTrack> {
        val a = runCatching { JSONObject(json).getJSONObject("feed").optJSONArray("entry") }.getOrElse { throw OnlineException("The chart can't be read right now.") } ?: return emptyList()
        fun JSONObject.label(k: String) = optJSONObject(k)?.optString("label").orEmpty()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val id = o.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")?.ifBlank { null } ?: return@mapNotNull null
            val links = o.optJSONArray("link"); var preview = ""; var page: String? = null
            for (k in 0 until (links?.length() ?: 0)) links!!.optJSONObject(k)?.optJSONObject("attributes")?.let { l -> if (l.optString("type").startsWith("audio")) preview = l.optString("href") else page = l.optString("href") }
            val art = o.optJSONArray("im:image")?.let { it.optJSONObject(it.length() - 1)?.optString("label") }
            OnlineTrack(OnlineSource.YOUTUBE, "it:$id", o.label("im:name"), o.label("im:artist"), 0, preview, artUrl = cover(art.orEmpty()), pageUrl = page)
        }.distinctBy { (it.title + "|" + it.artist).lowercase() }
    }

    /** YouTube's public feed of a playlist: its first 15 videos. */
    internal fun parseFeed(xml: String): List<OnlineTrack> = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml).mapNotNull { m ->
        fun tag(t: String) = Regex("<$t>(.*?)</$t>", RegexOption.DOT_MATCHES_ALL).find(m.groupValues[1])?.groupValues?.get(1)?.trim()?.let { unescape(it) }
        val id = tag("yt:videoId") ?: return@mapNotNull null
        fromRemote(RemoteTrack(id, tag("title") ?: return@mapNotNull null, tag("name").orEmpty(), 0, YouTube.watch(id)))
    }.toList()

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
    private fun cover(url: String) = url.ifBlank { null }?.replace(Regex("/\\d+x\\d+bb"), "/400x400bb")

    /** A playlist entry read by the link reader, as a song that plays in YouTube's player. */
    internal fun fromRemote(t: RemoteTrack): OnlineTrack {
        val video = YouTube.videoId(t.url)
        return OnlineTrack(OnlineSource.YOUTUBE, if (video != null) "yt:$video" else t.id, t.title, t.artist, t.durationSec, "", artUrl = video?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
            pageUrl = video?.let { YouTube.watch(it) } ?: t.id.takeIf { it.startsWith("sp_") }?.let { "https://open.spotify.com/track/" + it.removePrefix("sp_") })
    }
}

/** YouTube addresses, and finding the video of a song. */
object YouTube {
    fun watch(id: String) = "https://www.youtube.com/watch?v=$id"
    private val HOST = Regex("""^(https?://)?([a-z0-9-]+\.)?(youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE)

    fun videoId(link: String): String? = if (!HOST.containsMatchIn(link.trim())) null else
        Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])""").find(link)?.groupValues?.get(1)

    /** A saved playlist's id. The endless mixes YouTube makes up (RD…) are not playlists: they differ for everyone. */
    fun playlistId(link: String): String? = if (!HOST.containsMatchIn(link.trim())) null else
        Regex("""[?&]list=([A-Za-z0-9_-]{10,})""").find(link)?.groupValues?.get(1)?.takeIf { !it.startsWith("RD") }

    private fun prefs(c: Context) = c.getSharedPreferences("video_ids", Context.MODE_PRIVATE)

    /** The video for [t]: known from its address, from last time, or searched for now (about a second). */
    suspend fun find(ctx: Context, t: OnlineTrack): String {
        if (t.key.startsWith("yt:")) return t.key.removePrefix("yt:")
        prefs(ctx).getString(t.key, null)?.let { return it }
        val fast = try { withContext(Dispatchers.IO) { val w = SongMatch.Wanted(t.title, t.artist.split(",", "&").first().trim(), t.durationSec); SongMatch.pick(YouTubeData.search(SongMatch.query(w)), w)?.url } }
            catch (_: OnlineException) { null } catch (_: org.json.JSONException) { null }
        val url = fast ?: try { DownloadEngine.findVideo(ctx, t.title, t.artist, t.durationSec) } catch (e: DownloadException) { throw OnlineException(e.message ?: "Couldn't find this song on YouTube.") }
        val id = videoId(url) ?: throw OnlineException("Couldn't find this song on YouTube.")
        prefs(ctx).edit().putString(t.key, id).apply()
        return id
    }

    /** The song behind a pasted video link. */
    suspend fun song(id: String): OnlineTrack {
        val o = runCatching { JSONObject(Net.text("https://www.youtube.com/oembed?format=json&url=" + Net.q(watch(id)), "YouTube")) }.getOrElse { throw OnlineException("YouTube couldn't open that video. It may be private.") }
        return Charts.fromRemote(RemoteTrack(id, o.optString("title"), o.optString("author_name"), 0, watch(id)))
    }
}

/** The songs being played in YouTube's player. Kept while the app is open. */
object VideoQueue {
    enum class Repeat { OFF, ALL, ONE }
    data class State(val tracks: List<OnlineTrack> = emptyList(), val index: Int = 0, val shuffled: Boolean = false, val repeat: Repeat = Repeat.OFF) { val now get() = tracks.getOrNull(index) }
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(State())
    val state: kotlinx.coroutines.flow.StateFlow<State> = _state
    /** The list as it was before shuffling. */
    private var inOrder: List<OnlineTrack> = emptyList()

    fun start(tracks: List<OnlineTrack>, index: Int) { inOrder = tracks; _state.value = State(tracks, index, repeat = _state.value.repeat) }
    /** The rest of a chart arrived while its first songs play: put it behind them. */
    fun grow(all: List<OnlineTrack>) {
        val s = _state.value; val had = inOrder
        if (had.isEmpty() || all.size <= had.size || had.indices.any { all[it].id != had[it].id }) return
        inOrder = all; val more = all.drop(had.size)
        _state.value = s.copy(tracks = s.tracks + if (s.shuffled) more.shuffled() else more)
    }
    fun go(index: Int) { val s = _state.value; if (index in s.tracks.indices) _state.value = s.copy(index = index) }
    fun hasNext(): Boolean { val s = _state.value; return s.index + 1 < s.tracks.size || s.repeat == Repeat.ALL && s.tracks.size > 1 }
    fun next() { val s = _state.value; if (hasNext()) go((s.index + 1) % s.tracks.size) }
    fun previous() { val s = _state.value; if (s.index > 0) go(s.index - 1) }
    /** Mixes what comes after the current song, or puts everything back in order. The current song plays on. */
    fun toggleShuffle() {
        val s = _state.value; val now = s.now ?: return
        _state.value = if (s.shuffled) s.copy(tracks = inOrder, index = inOrder.indexOfFirst { it.id == now.id }.coerceAtLeast(0), shuffled = false)
            else s.copy(tracks = listOf(now) + inOrder.filter { it.id != now.id }.shuffled(), index = 0, shuffled = true)
    }
    fun insertNext(t: OnlineTrack) { val s = _state.value; val l = s.tracks.toMutableList().also { it.add(s.index + 1, t) }; if (!s.shuffled) inOrder = l; _state.value = s.copy(tracks = l) }
    fun append(t: OnlineTrack) { val s = _state.value; inOrder = inOrder + t; _state.value = s.copy(tracks = s.tracks + t) }
    fun cutAfterCurrent(): List<OnlineTrack> { val s = _state.value; val rest = s.tracks.drop(s.index + 1); inOrder = s.tracks.take(s.index + 1); _state.value = s.copy(tracks = inOrder, shuffled = false); return rest }
    fun clear() { inOrder = emptyList(); _state.value = State() }
    fun cycleRepeat() { val s = _state.value; _state.value = s.copy(repeat = Repeat.entries[(s.repeat.ordinal + 1) % 3]) }
}
