package com.abhi.musicapp.online

import android.content.Context
import android.net.Uri
import com.abhi.musicapp.library.Song
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Where an online song comes from. All but the last two offer their audio for free listening, or are the user's own server.
 * YOUTUBE songs are commercial releases: they have no stream or download here and play in YouTube's own player
 * (ui/screens/YouTubePlayer). PREVIEW is the 30-second sample the record labels give out through Apple's catalogue.
 */
enum class OnlineSource(val label: String) {
    AUDIUS("Audius"), ARCHIVE("Internet Archive"), PODCAST("Podcast"), SERVER("My server"),
    YOUTUBE("YouTube"), PREVIEW("30-second preview")
}

/**
 * One song (or episode) that plays from the internet. [downloadUrl] is set only when the artist or licence allows
 * saving it; without it the app shows no download button. [pageUrl] is where it lives on the web.
 */
data class OnlineTrack(
    val source: OnlineSource,
    val key: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val streamUrl: String,
    val artUrl: String? = null,
    val downloadUrl: String? = null,
    val pageUrl: String? = null,
    val licence: String? = null,
) {
    /** Player and lyrics id. Always below -1000, so it can never be mistaken for a song in the phone's library (ids >= 0) or "none" (-1). */
    val id: Long get() = idFor(source, key)

    fun toSong(): Song = Song(id, title, artist, durationSec * 1000L, Uri.parse(streamUrl), folder = source.label)

    companion object {
        fun idFor(source: OnlineSource, key: String): Long {
            var h = -0x340d631b7bdddcdbL // FNV-1a, 64 bit: the same song has the same id on every launch
            for (c in "${source.name}:$key") { h = h xor c.code.toLong(); h *= 0x100000001b3L }
            return -(1_001L + (h ushr 13)) // 51 bits: exact in the browser party player too
        }
    }
}

/** An album, podcast or playlist that opens into its own list of songs. */
data class OnlineCollection(
    val source: OnlineSource, val key: String, val title: String, val subtitle: String, val artUrl: String?, val licence: String? = null,
)

/** Something went wrong online, in words a person can act on. */
class OnlineException(message: String) : Exception(message)

/** Online songs seen since the app started plus the ones in the saved queue, looked up by player id (cover art, downloads, lyrics). */
object OnlineTracks {
    private val byId = ConcurrentHashMap<Long, OnlineTrack>()

    fun isOnline(id: Long) = id < -1000L
    fun remember(tracks: Collection<OnlineTrack>) = tracks.forEach { byId[it.id] = it }
    fun get(id: Long): OnlineTrack? = byId[id]
}

internal fun OnlineTrack.toJson(): JSONObject = JSONObject().put("s", source.name).put("k", key).put("t", title).put("a", artist)
    .put("d", durationSec).put("u", if (source == OnlineSource.SERVER) "" else streamUrl) // a server address carries the login: rebuilt on load
    .put("art", if (source == OnlineSource.SERVER) "" else artUrl.orEmpty()).put("dl", downloadUrl.orEmpty()).put("p", pageUrl.orEmpty()).put("l", licence.orEmpty())

internal fun onlineTrackFrom(o: JSONObject): OnlineTrack? = runCatching {
    OnlineTrack(OnlineSource.valueOf(o.getString("s")), o.getString("k"), o.getString("t"), o.optString("a"), o.optInt("d"), o.getString("u"),
        o.optString("art").ifBlank { null }, o.optString("dl").ifBlank { null }, o.optString("p").ifBlank { null }, o.optString("l").ifBlank { null })
}.getOrNull()

/** Songs kept with the heart in Discover. They stream again from here; nothing is stored but the list. */
object SavedOnline {
    private fun file(ctx: Context) = File(ctx.filesDir, "online_saved.json")

    fun load(ctx: Context): List<OnlineTrack> = runCatching {
        val a = JSONArray(file(ctx).readText())
        (0 until a.length()).mapNotNull { onlineTrackFrom(a.getJSONObject(it)) }
    }.getOrDefault(emptyList()).mapNotNull { t -> if (t.source == OnlineSource.SERVER) HomeServer.refresh(ctx, t) else t }

    /** Saves or removes [t]; returns whether it is saved now. */
    fun toggle(ctx: Context, t: OnlineTrack): Boolean {
        val cur = load(ctx)
        val had = cur.any { it.id == t.id }
        save(ctx, if (had) cur.filterNot { it.id == t.id } else listOf(t) + cur)
        return !had
    }

    fun save(ctx: Context, list: List<OnlineTrack>) {
        val a = JSONArray(); list.forEach { a.put(it.toJson()) }
        file(ctx).writeText(a.toString())
    }
}
