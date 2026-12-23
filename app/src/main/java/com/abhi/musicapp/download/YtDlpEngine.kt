package com.abhi.musicapp.download

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * [DownloadEngine] backed by yt-dlp (github.com/yt-dlp/yt-dlp) running on a bundled Python (youtubedl-android,
 * GPL-3.0). This file is the only place that library is used.
 *
 * Staying working when YouTube changes: yt-dlp itself is updated from its official GitHub releases (stable
 * channel) at most once a day, before use. An update failure is not fatal; the installed copy is used.
 * Audio is saved in YouTube's own audio format (m4a, else opus/webm), so no ffmpeg is needed.
 */
internal object YtDlpEngine : DownloadEngine {
    private const val PREFS = "downloads"
    private const val KEY_UPDATED = "ytdlp_updated_at"
    private val lock = Mutex()
    @Volatile private var ready = false

    override suspend fun prepare(ctx: Context) = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!ready) {
                try { YoutubeDL.getInstance().init(ctx.applicationContext); ready = true }
                catch (e: Throwable) { throw DownloadException("The downloader could not start on this phone (${e.message ?: e.javaClass.simpleName}).") }
            }
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - p.getLong(KEY_UPDATED, 0L) > 24 * 3600_000L) {
                runCatching { YoutubeDL.getInstance().updateYoutubeDL(ctx.applicationContext, YoutubeDL.UpdateChannel._STABLE) }
                    .onSuccess { p.edit().putLong(KEY_UPDATED, now).apply() }
            }
        }
    }

    override suspend fun inspect(ctx: Context, url: String): RemotePlaylist = read(ctx, url, null)

    /** The first [n] songs of the mix YouTube makes for a video. */
    suspend fun mix(ctx: Context, video: String, n: Int): List<RemoteTrack> = read(ctx, "https://www.youtube.com/watch?v=$video&list=RD$video", n).tracks

    private suspend fun read(ctx: Context, url: String, max: Int?): RemotePlaylist = withContext(Dispatchers.IO) {
        prepare(ctx)
        val req = YoutubeDLRequest(url).also { if (max != null) it.addOption("--playlist-end", max.toString()).addOption("--yes-playlist") }.addOption("--flat-playlist").addOption("-J").addOption("--no-warnings")
        val res = try { YoutubeDL.getInstance().execute(req) } catch (e: Throwable) { throw DownloadException(friendly(e.message)) }
        val json = runCatching { JSONObject(res.out) }.getOrNull() ?: throw DownloadException("That link didn't return a playlist or video.")
        val entries = json.optJSONArray("entries")
        if (entries == null) {
            // A single video link: a one-song list.
            val t = track(json) ?: throw DownloadException("That link didn't return a playable video.")
            return@withContext RemotePlaylist(json.optString("title", t.title), listOf(t))
        }
        val tracks = (0 until entries.length()).mapNotNull { entries.optJSONObject(it)?.let(::track) }
        if (tracks.isEmpty()) throw DownloadException("That playlist is empty or private.")
        RemotePlaylist(json.optString("title").ifBlank { "YouTube playlist" }, tracks)
    }

    override suspend fun download(ctx: Context, track: RemoteTrack, dir: File, wantLyrics: Boolean, onProgress: (Float) -> Unit): DownloadedFiles =
        withContext(Dispatchers.IO) {
            prepare(ctx)
            dir.mkdirs()
            dir.listFiles()?.filter { it.name.startsWith(track.id + ".") }?.forEach { it.delete() }
            // A Spotify song: find its YouTube upload first (see SongMatch).
            val url = if (SongMatch.isMatch(track.url)) resolveMatch(track) else track.url
            val req = YoutubeDLRequest(url)
                .addOption("-f", "bestaudio[ext=m4a]/bestaudio")
                .addOption("-o", File(dir, "${track.id}.%(ext)s").absolutePath)
                .addOption("--no-playlist").addOption("--no-mtime").addOption("--no-warnings")
            if (wantLyrics) req.addOption("--write-subs").addOption("--sub-langs", "en.*,.*orig").addOption("--sub-format", "vtt")
            try {
                YoutubeDL.getInstance().execute(req, track.id) { progress, _, _ -> onProgress((progress / 100f).coerceIn(0f, 1f)) }
            } catch (e: YoutubeDL.CanceledException) { throw kotlinx.coroutines.CancellationException("cancelled")
            } catch (e: Throwable) { throw DownloadException(friendly(e.message)) }
            val files = dir.listFiles()?.filter { it.name.startsWith(track.id + ".") }.orEmpty()
            val audio = files.firstOrNull { it.extension.lowercase() in AUDIO_EXT } ?: throw DownloadException("No audio was saved for this song.")
            val lrc = if (wantLyrics) files.firstOrNull { it.extension.equals("vtt", true) }?.let { vttToLrc(it.readText()) } else null
            files.filter { it != audio }.forEach { it.delete() }
            DownloadedFiles(audio, lrc)
        }

    /** The YouTube address of a song known by name, artist and length. Only the address: it is played by YouTube's own player. */
    suspend fun find(ctx: Context, title: String, artist: String, durationSec: Int): String = withContext(Dispatchers.IO) {
        prepare(ctx)
        resolveMatch(RemoteTrack("find_" + title.hashCode(), title, artist, durationSec, SongMatch.matchUrl(title, artist.split(",", "&").first().trim(), durationSec)))
    }

    /** Searches YouTube for the song and returns the best match's address. */
    private fun resolveMatch(track: RemoteTrack): String {
        val w = SongMatch.parse(track.url) ?: throw DownloadException("This song's details are missing.")
        val req = YoutubeDLRequest("ytsearch8:" + SongMatch.query(w)).addOption("--flat-playlist").addOption("-J").addOption("--no-warnings")
        val res = try { YoutubeDL.getInstance().execute(req, track.id) }
            catch (e: YoutubeDL.CanceledException) { throw kotlinx.coroutines.CancellationException("cancelled") }
            catch (e: Throwable) { throw DownloadException(friendly(e.message)) }
        val entries = runCatching { JSONObject(res.out).optJSONArray("entries") }.getOrNull()
        val candidates = (0 until (entries?.length() ?: 0)).mapNotNull { i ->
            val o = entries!!.optJSONObject(i) ?: return@mapNotNull null
            val t = track(o) ?: return@mapNotNull null
            SongMatch.Candidate(t.url, t.title, o.optString("channel").ifBlank { o.optString("uploader") }, t.durationSec)
        }
        return SongMatch.pick(candidates, w)?.url ?: throw DownloadException("Couldn't find this song on YouTube.")
    }

    override fun cancel(trackId: String) { runCatching { YoutubeDL.getInstance().destroyProcessById(trackId) } }

    private val AUDIO_EXT = setOf("m4a", "mp4", "webm", "opus", "ogg", "mp3", "aac")

    private fun track(o: JSONObject): RemoteTrack? {
        val id = o.optString("id").ifBlank { return null }
        val title = o.optString("title").ifBlank { return null }
        if (title == "[Private video]" || title == "[Deleted video]") return null
        val artist = (o.optString("artist").ifBlank { o.optString("uploader").ifBlank { o.optString("channel") } })
            .removeSuffix(" - Topic").removeSuffix("VEVO").trim()
        val url = o.optString("webpage_url").ifBlank { o.optString("url").ifBlank { "https://www.youtube.com/watch?v=$id" } }
            .let { if (it.startsWith("http")) it else "https://www.youtube.com/watch?v=$id" }
        return RemoteTrack(id, title, artist, o.optInt("duration", 0), url)
    }

    /** yt-dlp's last error line, without its prefixes. */
    private fun friendly(raw: String?): String {
        val line = raw?.lines()?.lastOrNull { it.contains("ERROR", true) } ?: raw?.lines()?.lastOrNull { it.isNotBlank() } ?: return "The download failed."
        val clean = line.substringAfter("ERROR:").replace(Regex("\\[[^]]+]\\s*"), "").trim()
        return when {
            clean.contains("Sign in", true) || clean.contains("private", true) -> "This video or playlist is private or needs sign-in."
            clean.contains("Unsupported URL", true) -> "That link isn't a YouTube video or playlist."
            clean.contains("Unable to download", true) || clean.contains("network", true) -> "No connection to YouTube. Check the internet and try again."
            else -> clean.take(160).ifBlank { "The download failed." }
        }
    }
}
