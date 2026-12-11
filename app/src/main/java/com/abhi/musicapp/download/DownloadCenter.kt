package com.abhi.musicapp.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One song in the download list. */
data class DownloadJob(
    val trackId: String, val url: String, val title: String, val artist: String, val playlist: String,
    val status: Status = Status.PENDING, val progress: Float = 0f, val error: String? = null, val mediaId: Long = -1L,
    /** True when it came from a playlist link: the songs are also grouped as an app playlist. */
    val asPlaylist: Boolean = true,
) {
    enum class Status { PENDING, DOWNLOADING, DONE, FAILED }
}

/**
 * The download queue (Figma "Download Detail"): songs wait, download one at a time in [DownloadService] (so it keeps
 * going with the screen off), and each finished file is saved to Music/just music/<playlist> and added to the app
 * playlist of the same name. Timed lyrics, when the video has them, are kept for the lyrics sheet. The list is saved,
 * so it survives the app closing; anything that was mid-download starts again as pending.
 */
object DownloadCenter {
    private const val PREFS = "downloads"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _jobs = MutableStateFlow<List<DownloadJob>>(emptyList())
    val jobs: StateFlow<List<DownloadJob>> = _jobs
    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused
    private var loaded = false
    private var worker: Job? = null

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _paused.value = p.getBoolean("paused", false)
        _jobs.value = runCatching {
            val a = JSONArray(p.getString("jobs", "[]"))
            (0 until a.length()).map { i -> val o = a.getJSONObject(i)
                DownloadJob(o.getString("id"), o.getString("url"), o.getString("t"), o.optString("a"), o.optString("p"),
                    DownloadJob.Status.valueOf(o.getString("s")).let { if (it == DownloadJob.Status.DOWNLOADING) DownloadJob.Status.PENDING else it },
                    if (o.getString("s") == "DONE") 1f else 0f, o.optString("e").ifBlank { null }, o.optLong("m", -1L), o.optBoolean("ap", true))
            }
        }.getOrDefault(emptyList())
    }

    private fun save(ctx: Context) {
        val a = JSONArray()
        _jobs.value.forEach { j -> a.put(JSONObject().put("id", j.trackId).put("url", j.url).put("t", j.title).put("a", j.artist).put("p", j.playlist).put("ap", j.asPlaylist)
            .put("s", j.status.name).put("e", j.error ?: "").put("m", j.mediaId)) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("jobs", a.toString()).putBoolean("paused", _paused.value).apply()
    }

    /** Queue these songs (skipping ones already queued or downloaded) and start. */
    fun enqueue(ctx: Context, playlist: String, tracks: List<RemoteTrack>) {
        load(ctx)
        val have = _jobs.value.associateBy { it.trackId }
        val add = tracks.filter { have[it.id]?.status.let { s -> s == null || s == DownloadJob.Status.FAILED } }
        _jobs.value = _jobs.value.filterNot { j -> add.any { it.id == j.trackId } } +
            add.map { DownloadJob(it.id, it.url, it.title, it.artist, playlist, asPlaylist = tracks.size > 1) }
        _paused.value = false
        save(ctx); DownloadService.start(ctx)
    }

    fun retry(ctx: Context, trackId: String) { update(ctx, trackId) { it.copy(status = DownloadJob.Status.PENDING, error = null, progress = 0f) }; DownloadService.start(ctx) }

    /** Remove from the list (cancels it if it is downloading). A finished song stays in your library. */
    fun remove(ctx: Context, trackId: String) {
        if (_jobs.value.firstOrNull { it.trackId == trackId }?.status == DownloadJob.Status.DOWNLOADING) DownloadEngine.current.cancel(trackId)
        _jobs.value = _jobs.value.filterNot { it.trackId == trackId }; save(ctx)
    }

    fun clearFinished(ctx: Context) { _jobs.value = _jobs.value.filterNot { it.status == DownloadJob.Status.DONE }; save(ctx) }

    fun pauseAll(ctx: Context) {
        _paused.value = true
        _jobs.value.firstOrNull { it.status == DownloadJob.Status.DOWNLOADING }?.let { DownloadEngine.current.cancel(it.trackId) }
        _jobs.value = _jobs.value.map { if (it.status == DownloadJob.Status.DOWNLOADING) it.copy(status = DownloadJob.Status.PENDING, progress = 0f) else it }
        save(ctx)
    }

    fun resumeAll(ctx: Context) { _paused.value = false; save(ctx); DownloadService.start(ctx) }

    /** Overall progress of the current batch (finished + current fraction) / batch size, for the Home ring. Null when idle. */
    fun overallProgress(list: List<DownloadJob>): Float? {
        val active = list.filter { it.status != DownloadJob.Status.FAILED }
        if (active.none { it.status != DownloadJob.Status.DONE }) return null
        return active.sumOf { (if (it.status == DownloadJob.Status.DONE) 1f else it.progress).toDouble() }.toFloat() / active.size
    }

    private fun update(ctx: Context, id: String, f: (DownloadJob) -> DownloadJob) {
        _jobs.value = _jobs.value.map { if (it.trackId == id) f(it) else it }; save(ctx)
    }

    /** Runs the queue until it is empty or paused. Called by [DownloadService]; [onChange] refreshes its notification. */
    internal fun runQueue(ctx: Context, onChange: () -> Unit, onIdle: () -> Unit) {
        load(ctx)
        if (worker?.isActive == true) return
        worker = scope.launch {
            val engine = DownloadEngine.current
            val cache = File(ctx.cacheDir, "downloads")
            while (isActive && !_paused.value) {
                val next = _jobs.value.firstOrNull { it.status == DownloadJob.Status.PENDING } ?: break
                update(ctx, next.trackId) { it.copy(status = DownloadJob.Status.DOWNLOADING, progress = 0f, error = null) }; onChange()
                val result = runCatching {
                    var lastShown = -1
                    val files = engine.download(ctx, next, cache, wantLyrics = true) { p ->
                        val pct = (p * 100).toInt()
                        if (pct != lastShown) { lastShown = pct; scope.launch { update(ctx, next.trackId) { j -> if (j.status == DownloadJob.Status.DOWNLOADING) j.copy(progress = p) else j }; onChange() } }
                    }
                    kotlinx.coroutines.withContext(Dispatchers.IO) { saveToLibrary(ctx, next, files) }
                }
                if (_paused.value) break
                result.fold(
                    { id -> update(ctx, next.trackId) { it.copy(status = DownloadJob.Status.DONE, progress = 1f, mediaId = id) } },
                    { e -> if (_jobs.value.any { it.trackId == next.trackId })
                        update(ctx, next.trackId) { it.copy(status = DownloadJob.Status.FAILED, error = (e as? DownloadException)?.message ?: e.message ?: "The download failed.") } },
                )
                onChange()
            }
            onIdle()
        }
    }

    private suspend fun DownloadEngine.download(ctx: Context, j: DownloadJob, dir: File, wantLyrics: Boolean, p: (Float) -> Unit) =
        download(ctx, RemoteTrack(j.trackId, j.title, j.artist, 0, j.url), dir, wantLyrics, p)

    /** Move the downloaded file into Music/just music/Downloads, add it to the app playlist when it came from one, keep its lyrics. Returns the media id. */
    private fun saveToLibrary(ctx: Context, job: DownloadJob, files: DownloadedFiles): Long {
        val ext = files.audio.extension.lowercase()
        val mime = when (ext) { "m4a", "mp4", "aac" -> "audio/mp4"; "webm" -> "audio/webm"; "opus", "ogg" -> "audio/ogg"; "mp3" -> "audio/mpeg"; else -> "audio/*" }
        val name = (job.title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(90).ifBlank { job.trackId }) + "." + ext
        val id: Long
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name); put(MediaStore.Audio.Media.TITLE, job.title)
                put(MediaStore.Audio.Media.ARTIST, job.artist.ifBlank { null }); put(MediaStore.Audio.Media.ALBUM, job.playlist)
                put(MediaStore.Audio.Media.MIME_TYPE, mime); put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/just music/Downloads")
                put(MediaStore.Audio.Media.IS_MUSIC, 1); put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: throw DownloadException("The song could not be saved to Music.")
            ctx.contentResolver.openOutputStream(uri)?.use { out -> files.audio.inputStream().use { it.copyTo(out) } } ?: throw DownloadException("The song could not be saved to Music.")
            ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            id = uri.lastPathSegment?.toLongOrNull() ?: -1L
        } else {
            @Suppress("DEPRECATION")
            val dir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "just music/Downloads").apply { mkdirs() }
            val f = File(dir, name); files.audio.copyTo(f, overwrite = true)
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), arrayOf(mime), null)
            id = -1L
        }
        files.audio.delete()
        if (id >= 0) {
            files.lyricsLrc?.let { DownloadedLyrics.save(ctx, id, it) }
            // Every download lands in the Downloads folder; a playlist download is also kept together as a playlist.
            if (job.asPlaylist) {
                val store = com.abhi.musicapp.library.PlaylistStore(ctx)
                if (store.load().none { it.name == job.playlist }) store.create(job.playlist)
                store.addSong(job.playlist, id)
            }
        }
        return id
    }
}

/** Timed lyrics that came with a download, by media id (files in the app's private storage). */
object DownloadedLyrics {
    private fun file(ctx: Context, id: Long) = File(File(ctx.filesDir, "lyrics").apply { mkdirs() }, "$id.lrc")
    fun save(ctx: Context, id: Long, lrc: String) { file(ctx, id).writeText(lrc) }
    fun read(ctx: Context, id: Long): String? = file(ctx, id).takeIf { it.exists() }?.readText()
}
