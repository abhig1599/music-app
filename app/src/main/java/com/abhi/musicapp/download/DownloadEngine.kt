package com.abhi.musicapp.download

import android.content.Context
import java.io.File

/** One song in a remote playlist. [url] is what the engine downloads; [artist] may be blank. */
data class RemoteTrack(val id: String, val title: String, val artist: String, val durationSec: Int, val url: String)

/** A playlist (or a single video, as a one-song list). */
data class RemotePlaylist(val title: String, val tracks: List<RemoteTrack>)

/** What a finished download left on disk: the audio, and a timed lyrics file when the video had lyrics. */
data class DownloadedFiles(val audio: File, val lyricsLrc: String?)

/** A failure with a message a person can act on. */
class DownloadException(message: String) : Exception(message)

/**
 * The only thing the app knows about downloading. Screens, the queue, saving to Music and lyrics all go through
 * this; the library that does the work is confined to one implementation ([YtDlpEngine]). If that library is ever
 * abandoned, a new implementation of this interface replaces it and nothing else in the app changes.
 */
interface DownloadEngine {
    /** Ready the engine (first run unpacks it) and keep it current. Throws [DownloadException] if it cannot start. */
    suspend fun prepare(ctx: Context)

    /** The songs behind a playlist or video link. */
    suspend fun inspect(ctx: Context, url: String): RemotePlaylist

    /** Download one song's audio (and lyrics when [wantLyrics] and available) into [dir]. */
    suspend fun download(ctx: Context, track: RemoteTrack, dir: File, wantLyrics: Boolean, onProgress: (Float) -> Unit): DownloadedFiles

    /** Stop the download of [trackId] if it is running. */
    fun cancel(trackId: String)

    companion object {
        /** The engine in use. Swap this one line to change the implementation. */
        val current: DownloadEngine get() = YtDlpEngine

        /** The YouTube page of a song known by name only. */
        suspend fun findVideo(ctx: Context, title: String, artist: String, durationSec: Int): String = YtDlpEngine.find(ctx, title, artist, durationSec)
        suspend fun related(ctx: Context, video: String, n: Int): List<RemoteTrack> = YtDlpEngine.mix(ctx, video, n)
        /** The engine for one queued song: a plain web address is fetched directly, everything else goes to [current]. */
        fun of(url: String): DownloadEngine = if (DirectEngine.handles(url)) DirectEngine else current
    }
}

/** Turns a WebVTT subtitle file into LRC timed lyrics ("[mm:ss.xx]words"). Null when nothing usable is in it. */
internal fun vttToLrc(vtt: String): String? {
    val cue = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{3})\s*-->""")
    val out = StringBuilder(); var lines = 0; var last = ""
    val blocks = vtt.replace("\r", "").split("\n\n")
    for (b in blocks) {
        val rows = b.lines()
        val timeRow = rows.indexOfFirst { cue.containsMatchIn(it) }
        if (timeRow < 0) continue
        val m = cue.find(rows[timeRow]) ?: continue
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val totalMin = h * 60 + m.groupValues[2].toInt()
        val sec = m.groupValues[3].toInt(); val cs = m.groupValues[4].toInt() / 10
        val text = rows.drop(timeRow + 1).joinToString(" ") { it.replace(Regex("<[^>]+>"), "").trim() }
            .replace(Regex("\\s+"), " ").replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").trim()
        if (text.isEmpty() || text == last) continue
        last = text
        out.append("[%02d:%02d.%02d]%s\n".format(totalMin, sec, cs, text)); lines++
    }
    return if (lines >= 3) out.toString() else null
}
