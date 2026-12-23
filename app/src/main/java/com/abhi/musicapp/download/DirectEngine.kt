package com.abhi.musicapp.download

import android.content.Context
import com.abhi.musicapp.online.HomeServer
import com.abhi.musicapp.online.Net
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.online.OnlineTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Saves a file straight from its web address: the songs in Discover that their artist, licence or owner lets people
 * keep. Queue entries carry "direct:<address>", which is how [DownloadEngine.of] tells them from playlist links.
 */
internal object DirectEngine : DownloadEngine {
    private const val PREFIX = "direct:"
    private val cancelled: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun handles(url: String) = url.startsWith(PREFIX)

    fun idOf(t: OnlineTrack) = "on_" + java.lang.Long.toHexString(t.id)

    /** The queue entry for an online song, or null when it may not be saved. */
    fun entry(t: OnlineTrack): RemoteTrack? = t.downloadUrl?.let { RemoteTrack(idOf(t), t.title, t.artist, t.durationSec, PREFIX + it) }

    override suspend fun prepare(ctx: Context) {}
    override suspend fun inspect(ctx: Context, url: String): RemotePlaylist = throw DownloadException("That link can't be opened here.")
    override fun cancel(trackId: String) { cancelled += trackId }

    override suspend fun download(ctx: Context, track: RemoteTrack, dir: File, wantLyrics: Boolean, onProgress: (Float) -> Unit): DownloadedFiles =
        withContext(Dispatchers.IO) {
            cancelled -= track.id
            dir.mkdirs()
            val part = File(dir, track.id + ".part")
            try {
                val ref = track.url.removePrefix(PREFIX)
                val c = Net.open(if (ref.startsWith("server:")) HomeServer.downloadAddress(ctx, ref) else ref)
                try {
                    if (c.responseCode !in 200..299) throw DownloadException("This song can't be saved right now (error ${c.responseCode}).")
                    val total = c.contentLengthLong
                    val head = ByteArray(12); var got = 0L
                    c.inputStream.use { ins -> part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (track.id in cancelled) throw CancellationException("cancelled")
                            val n = ins.read(buf); if (n < 0) break
                            if (got < head.size) System.arraycopy(buf, 0, head, got.toInt(), minOf(n, head.size - got.toInt()))
                            out.write(buf, 0, n); got += n
                            if (total > 0) onProgress((got.toFloat() / total).coerceIn(0f, 1f))
                        }
                    } }
                    if (got < 10_000 || (total > 0 && got < total)) throw DownloadException("The download stopped early. Try again.")
                    val ext = extensionOf(head, c.contentType.orEmpty()) ?: throw DownloadException("The site didn't send an audio file.")
                    val done = File(dir, "${track.id}.$ext"); done.delete()
                    if (!part.renameTo(done)) throw DownloadException("The song could not be saved.")
                    DownloadedFiles(done, null)
                } finally { c.disconnect() }
            } catch (e: OnlineException) { throw DownloadException(e.message ?: "The download failed.")
            } catch (e: java.io.IOException) { throw DownloadException("The connection dropped. Check the internet and try again.")
            } finally { part.delete() }
        }

    /** File type from the file's own first bytes, falling back to what the site says; null when it isn't audio. */
    internal fun extensionOf(head: ByteArray, type: String): String? {
        fun at(i: Int, s: String) = head.size >= i + s.length && s.indices.all { head[i + it] == s[it].code.toByte() }
        return when {
            at(0, "ID3") -> "mp3"
            at(0, "fLaC") -> "flac"
            at(0, "OggS") -> "ogg"
            at(0, "RIFF") && at(8, "WAVE") -> "wav"
            at(4, "ftyp") -> "m4a"
            head.size > 1 && head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0 -> if ((head[1].toInt() and 0x06) == 0) "aac" else "mp3"
            type.startsWith("audio/mpeg") -> "mp3"
            type.startsWith("audio/mp4") || type.startsWith("audio/x-m4a") -> "m4a"
            else -> null
        }
    }
}
