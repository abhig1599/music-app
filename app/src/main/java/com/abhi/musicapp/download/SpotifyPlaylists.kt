package com.abhi.musicapp.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads a Spotify playlist from its public embed page (open.spotify.com/embed/playlist/{id}), the page Spotify serves
 * for showing a playlist on any website. No key, no login: paste a link and go. The page carries the song list
 * (title, artists, length) as JSON; Spotify includes up to the first 100 songs there.
 * Only the song list is read here; the audio comes from YouTube, matched per song by [SongMatch] when it downloads.
 */
object SpotifyPlaylists {
    /** Spotify's embed page lists at most this many songs. */
    const val EMBED_LIMIT = 100

    /** The playlist id from an open.spotify.com link (any locale prefix, query string) or a spotify:playlist: URI. */
    fun playlistId(link: String): String? =
        Regex("""playlist[/:]([A-Za-z0-9]{22})""").find(link.trim())?.groupValues?.get(1)

    fun isSpotifyLink(link: String) = link.contains("spotify.com", true) || link.contains("spotify.link", true) || link.startsWith("spotify:", true)

    suspend fun read(link: String): RemotePlaylist = withContext(Dispatchers.IO) {
        val id = playlistId(resolveShortLink(link))
            ?: throw DownloadException("That isn't a Spotify playlist link. In Spotify open the playlist, tap Share > Copy link.")
        parseEmbed(fetch("https://open.spotify.com/embed/playlist/$id"))
    }

    /** The playlist name and songs from the embed page's __NEXT_DATA__ JSON. */
    internal fun parseEmbed(html: String): RemotePlaylist {
        val json = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1) ?: throw DownloadException("Spotify didn't share this playlist. It must be public.")
        val entity = runCatching {
            JSONObject(json).getJSONObject("props").getJSONObject("pageProps").getJSONObject("state").getJSONObject("data").getJSONObject("entity")
        }.getOrNull() ?: throw DownloadException("Spotify didn't share this playlist. It must be public.")
        val list = entity.optJSONArray("trackList")
        val tracks = (0 until (list?.length() ?: 0)).mapNotNull { parseTrack(list!!.optJSONObject(it)) }.distinctBy { it.id }
        if (tracks.isEmpty()) throw DownloadException("That playlist has no songs that can be downloaded.")
        return RemotePlaylist(entity.optString("name").ifBlank { entity.optString("title") }.ifBlank { "Spotify playlist" }, tracks)
    }

    /** One embed list entry: songs only (no podcast episodes). */
    internal fun parseTrack(t: JSONObject?): RemoteTrack? {
        t ?: return null
        val uri = t.optString("uri")
        if (!uri.startsWith("spotify:track:") || t.optString("entityType", "track") != "track") return null
        val title = t.optString("title").ifBlank { return null }
        val artists = t.optString("subtitle").replace(' ', ' ').trim()
        val sec = (t.optLong("duration") / 1000).toInt()
        return RemoteTrack("sp_" + uri.removePrefix("spotify:track:"), title, artists, sec,
            SongMatch.matchUrl(title, artists.split(",").first().trim(), sec))
    }

    /** spotify.link/… short links redirect to the open.spotify.com playlist page. */
    private fun resolveShortLink(link: String): String {
        if (!link.contains("spotify.link", true)) return link
        return runCatching {
            val c = URL(link.trim()).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false; c.connectTimeout = 10_000; c.readTimeout = 10_000
            c.getHeaderField("Location").also { c.disconnect() }
        }.getOrNull() ?: link
    }

    private fun fetch(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36")
            c.setRequestProperty("Accept-Language", "en")
            when (val code = c.responseCode) {
                404 -> throw DownloadException("Spotify can't find that playlist. Check the link, and that the playlist is public.")
                429 -> throw DownloadException("Spotify asked to slow down. Try again in a minute.")
                !in 200..299 -> throw DownloadException("Spotify returned error $code. Try again.")
            }
            return c.inputStream.bufferedReader().readText()
        } catch (e: java.io.IOException) {
            throw DownloadException("No connection to Spotify. Check the internet and try again.")
        } finally { c.disconnect() }
    }
}
