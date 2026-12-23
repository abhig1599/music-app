package com.abhi.musicapp.online

import android.content.Context
import com.abhi.musicapp.download.DownloadEngine
import com.abhi.musicapp.download.DownloadException
import com.abhi.musicapp.library.ListenLog
import com.abhi.musicapp.library.Mine
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.time.LocalDate

data class ArtistHit(val id: String, val name: String, val genre: String)
data class AlbumHit(val id: String, val title: String, val artist: String, val date: String, val songs: Int, val artUrl: String?) { val year get() = date.take(4) }

/** Artists and albums of nearly every released song, from iTunes Search (names, covers, track lists; no account). */
object Catalogue {
    private const val API = "https://itunes.apple.com"
    private fun list(json: String) = runCatching { JSONObject(json).getJSONArray("results") }.getOrNull()?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } ?: throw OnlineException("The catalogue sent an answer the app can't read.")

    internal fun parseArtists(json: String) = list(json).filter { it.optString("wrapperType") == "artist" }.map { ArtistHit(it.optLong("artistId").toString(), it.optString("artistName"), it.optString("primaryGenreName")) }
    internal fun parseAlbums(json: String) = list(json).filter { it.optString("wrapperType") == "collection" }.map {
        AlbumHit(it.optLong("collectionId").toString(), it.optString("collectionName").removeSuffix(" - Single").removeSuffix(" - EP"), it.optString("artistName"), it.optString("releaseDate").take(10), it.optInt("trackCount"), it.optString("artworkUrl100").ifBlank { null }?.replace("100x100bb", "400x400bb"))
    }.distinctBy { (it.title + "|" + it.artist).lowercase() }

    suspend fun artists(q: String, cc: String, n: Int = 3) = parseArtists(Net.text("$API/search?entity=musicArtist&limit=$n&country=$cc&term=" + Net.q(q), "The catalogue"))
    suspend fun albums(q: String, cc: String, n: Int = 6) = parseAlbums(Net.text("$API/search?media=music&entity=album&limit=$n&country=$cc&term=" + Net.q(q), "The catalogue"))

    /** The artist's best known songs, and their albums, newest first. */
    suspend fun artist(id: String, cc: String): Pair<List<OnlineTrack>, List<AlbumHit>> = coroutineScope {
        val songs = async { Charts.parseSongs(Net.text("$API/lookup?id=$id&entity=song&limit=30&country=$cc", "The catalogue")) }
        val albums = async { parseAlbums(Net.text("$API/lookup?id=$id&entity=album&limit=40&sort=recent&country=$cc", "The catalogue")).sortedByDescending { it.date } }
        songs.await() to albums.await()
    }
    suspend fun album(id: String, cc: String) = Charts.parseSongs(Net.text("$API/lookup?id=$id&entity=song&limit=100&country=$cc", "The catalogue"))

    /** Songs that go with this one: YouTube's own mix for it, cut to [n]. A list with an end, made only when asked for. */
    suspend fun like(ctx: Context, t: OnlineTrack, n: Int = 25): List<OnlineTrack> {
        val video = YouTube.find(ctx, t)
        val l = try { DownloadEngine.related(ctx, video, n + 1) } catch (e: DownloadException) { throw OnlineException(e.message ?: "Couldn't make a list for this song.") }
        return l.map { Charts.fromRemote(it) }.filter { it.key != "yt:$video" }.distinctBy { it.id }.take(n).ifEmpty { throw OnlineException("YouTube has no mix for this song.") }
    }

    /** Releases of the last 60 days by the artists the user follows and plays most (six at most). Asked for by opening the page, never announced. */
    suspend fun news(ctx: Context, cc: String, today: LocalDate = LocalDate.now()): List<AlbumHit> = coroutineScope {
        val ids = Mine.followed(ctx).keys.toList().take(6)
        val top = if (ids.size >= 6) emptyList() else ListenLog.stats(ListenLog.load(ctx), ListenLog.Range.YEAR, today).topArtists.map { it.name }.filter { it.isNotBlank() && !it.contains("unknown", true) }.take(6 - ids.size)
        val found = top.map { n -> async { runCatching { artists(n.split(",", "&").first().trim(), cc, 1).firstOrNull()?.id }.getOrNull() } }.mapNotNull { it.await() }
        val since = today.minusDays(60).toString()
        (ids + found).distinct().map { id -> async { runCatching { parseAlbums(Net.text("$API/lookup?id=$id&entity=album&limit=6&sort=recent&country=$cc", "The catalogue")) }.getOrDefault(emptyList()) } }
            .flatMap { it.await() }.filter { it.date >= since && it.date <= today.toString() }.sortedByDescending { it.date }.distinctBy { it.id }
    }
}
