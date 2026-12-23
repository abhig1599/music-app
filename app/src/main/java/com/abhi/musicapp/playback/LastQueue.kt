package com.abhi.musicapp.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.online.HomeServer
import com.abhi.musicapp.online.OnlineSource
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.onlineTrackFrom
import com.abhi.musicapp.online.toJson
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The player's item for a song, from the phone or online. */
internal fun mediaItemOf(s: Song): MediaItem = MediaItem.Builder()
    .setUri(s.uri)
    .setMediaId(s.id.toString())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(s.title)
            .setArtist(s.artist)
            .setAlbumTitle(s.album.ifEmpty { null })
            .setTrackNumber(if (s.track > 0) s.track else null)
            .setArtworkUri(OnlineTracks.get(s.id)?.artUrl?.let { Uri.parse(it) })
            .setIsPlayable(true).setIsBrowsable(false)
            .build()
    )
    .build()

/** What was playing when the app was last used, so play picks up from there: after a restart, from the widget, or from a headset button. */
object LastQueue {
    data class Saved(val songs: List<Song>, val index: Int, val positionMs: Long)
    private const val MAX = 300
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun file(c: Context) = File(c.applicationContext.filesDir, "last_queue.json")
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("last_queue", Context.MODE_PRIVATE)
    /** First song of the saved window within the player's queue (long queues keep the [MAX] songs around the current one). */
    @Volatile private var offset = 0

    fun saveSongs(c: Context, songs: List<Song>, index: Int) {
        val from = if (songs.size <= MAX) 0 else (index - 20).coerceIn(0, songs.size - MAX)
        offset = from
        val part = songs.subList(from, minOf(songs.size, from + MAX)).toList()
        io.execute { runCatching { file(c).writeText(encode(part)) } }
    }

    fun savePlace(c: Context, index: Int, positionMs: Long) { prefs(c).edit().putInt("i", index - offset).putLong("p", positionMs).apply() }

    /** The user closed the player: nothing to come back to. */
    fun forget(c: Context) { val p = prefs(c); io.execute { file(c).delete(); p.edit().clear().apply() } }

    fun load(c: Context): Saved? = runCatching {
        val songs = decode(file(c).readText()) { t -> if (t.source == OnlineSource.SERVER) HomeServer.refresh(c, t) else t }
        if (songs.isEmpty()) null else Saved(songs, prefs(c).getInt("i", 0).coerceIn(0, songs.size - 1), prefs(c).getLong("p", 0L).coerceAtLeast(0L))
    }.getOrNull()

    internal fun encode(songs: List<Song>): String {
        val a = JSONArray()
        songs.forEach { s ->
            val on = OnlineTracks.get(s.id)
            a.put(if (on != null) JSONObject().put("on", on.toJson())
                else JSONObject().put("i", s.id).put("t", s.title).put("a", s.artist).put("d", s.durationMs).put("u", s.uri.toString()).put("f", s.folder).put("al", s.album).put("n", s.track))
        }
        return a.toString()
    }

    internal fun decode(json: String, refresh: (com.abhi.musicapp.online.OnlineTrack) -> com.abhi.musicapp.online.OnlineTrack? = { it }): List<Song> {
        val a = JSONArray(json)
        return (0 until a.length()).mapNotNull { k ->
            val o = a.getJSONObject(k)
            o.optJSONObject("on")?.let { j -> return@mapNotNull onlineTrackFrom(j)?.let(refresh)?.also { OnlineTracks.remember(listOf(it)) }?.toSong() }
            if (o.optLong("i", -1L) < 0) null
            else Song(o.getLong("i"), o.getString("t"), o.optString("a"), o.optLong("d"), Uri.parse(o.getString("u")), o.optString("f"), album = o.optString("al"), track = o.optInt("n"))
        }
    }
}
