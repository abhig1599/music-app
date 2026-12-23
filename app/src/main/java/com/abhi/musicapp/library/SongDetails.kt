package com.abhi.musicapp.library

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Corrected song names. The app always shows the correction; MP3 files get it written inside too (see [Id3Writer]). */
object SongDetails {
    data class Fix(val title: String, val artist: String, val album: String)
    private fun file(c: Context) = File(c.applicationContext.filesDir, "song_details.json")
    @Volatile private var cache: Map<Long, Fix>? = null

    fun all(c: Context): Map<Long, Fix> = cache ?: runCatching {
        val o = JSONObject(file(c).readText())
        o.keys().asSequence().associate { k -> val f = o.getJSONObject(k); k.toLong() to Fix(f.getString("t"), f.optString("a"), f.optString("al")) }
    }.getOrDefault(emptyMap()).also { cache = it }

    @Synchronized fun save(c: Context, id: Long, fix: Fix) = saveAll(c, all(c) + (id to fix))

    @Synchronized fun saveAll(c: Context, m: Map<Long, Fix>) {
        val o = JSONObject(); m.forEach { (k, f) -> o.put(k.toString(), JSONObject().put("t", f.title).put("a", f.artist).put("al", f.album)) }
        file(c).writeText(o.toString()); cache = m
    }

    fun apply(c: Context, songs: List<Song>): List<Song> {
        val m = all(c); if (m.isEmpty()) return songs
        return songs.map { s -> m[s.id]?.let { s.copy(title = it.title, artist = it.artist, album = it.album) } ?: s }
    }

    enum class Written { FILE, APP_ONLY, FAILED }

    /**
     * Writes [fix] into the song file when it is an MP3. The new file is built and checked in the app's own space first,
     * and a copy of the original is put back if writing fails part-way. Needs write access to [uri] already granted.
     */
    fun writeToFile(c: Context, uri: Uri, fix: Fix): Written {
        val dir = File(c.cacheDir, "tags").apply { mkdirs() }
        val old = File(dir, "original"); val new = File(dir, "edited")
        fun put(from: File) = c.contentResolver.openOutputStream(uri, "rwt")!!.use { o -> from.inputStream().use { it.copyTo(o, 256 * 1024) } }
        try {
            c.contentResolver.openInputStream(uri)?.use { i -> old.outputStream().use { i.copyTo(it, 256 * 1024) } } ?: return Written.FAILED
            if (!Id3Writer.rewrite(old, new, fix)) return Written.APP_ONLY
            try { put(new) } catch (e: Exception) { runCatching { put(old) }; return Written.FAILED }
            val size = c.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (size != new.length()) { runCatching { put(old) }; return Written.FAILED }
            return Written.FILE
        } catch (e: Exception) { return Written.FAILED
        } finally { old.delete(); new.delete() }
    }
}

/** Replaces title, artist and album in an MP3's ID3v2.3/2.4 tag, keeping every other frame (cover, lyrics, year) and the sound itself byte for byte. */
internal object Id3Writer {
    /** False when [src] isn't an MP3 this can safely change; [dst] is then not written. */
    fun rewrite(src: File, dst: File, fix: SongDetails.Fix): Boolean {
        src.inputStream().buffered().use { ins ->
            val head = ByteArray(10); if (read(ins, head) < 10) return false
            var ver = 3; val kept = ByteArrayOutputStream(); var first = ByteArray(0)
            if (head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
                ver = head[3].toInt()
                if (ver != 3 && ver != 4 || head[5].toInt() != 0) return false // unsynchronised or extended tags: leave the file alone
                val size = syncsafe(head, 6); if (size > 20_000_000) return false
                val tag = ByteArray(size); if (read(ins, tag) < size) return false
                var p = 0
                while (p + 10 <= size && tag[p].toInt() != 0) {
                    val id = String(tag, p, 4, Charsets.ISO_8859_1); if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) return false
                    val n = if (ver == 4) syncsafe(tag, p + 4) else plain(tag, p + 4)
                    if (n < 0 || p + 10 + n > size) return false
                    if (id != "TIT2" && id != "TPE1" && id != "TALB") kept.write(tag, p, 10 + n)
                    p += 10 + n
                }
            } else {
                // No tag yet: only when the sound starts right away with an MPEG layer III frame.
                if (head[0] != 0xFF.toByte() || (head[1].toInt() and 0xE6) != 0xE2) return false
                first = head
            }
            val body = ByteArrayOutputStream()
            listOf("TIT2" to fix.title, "TPE1" to fix.artist, "TALB" to fix.album).forEach { (id, v) ->
                if (v.isNotBlank()) {
                    val text = byteArrayOf(1, 0xFF.toByte(), 0xFE.toByte()) + v.toByteArray(Charsets.UTF_16LE)
                    body.write(id.toByteArray(Charsets.ISO_8859_1)); body.write(if (ver == 4) safe(text.size) else be(text.size)); body.write(byteArrayOf(0, 0)); body.write(text)
                }
            }
            kept.writeTo(body); body.write(ByteArray(1024)) // a little room, as other taggers leave
            dst.outputStream().buffered().use { o ->
                o.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), ver.toByte(), 0, 0)); o.write(safe(body.size())); body.writeTo(o)
                o.write(first); ins.copyTo(o, 256 * 1024)
            }
        }
        return true
    }

    private fun read(i: java.io.InputStream, b: ByteArray): Int { var g = 0; while (g < b.size) { val n = i.read(b, g, b.size - g); if (n < 0) break; g += n }; return g }
    private fun syncsafe(b: ByteArray, o: Int) = (b[o].toInt() and 0x7f shl 21) or (b[o + 1].toInt() and 0x7f shl 14) or (b[o + 2].toInt() and 0x7f shl 7) or (b[o + 3].toInt() and 0x7f)
    private fun plain(b: ByteArray, o: Int) = (b[o].toInt() and 0xff shl 24) or (b[o + 1].toInt() and 0xff shl 16) or (b[o + 2].toInt() and 0xff shl 8) or (b[o + 3].toInt() and 0xff)
    private fun safe(n: Int) = byteArrayOf((n shr 21 and 0x7f).toByte(), (n shr 14 and 0x7f).toByte(), (n shr 7 and 0x7f).toByte(), (n and 0x7f).toByte())
    private fun be(n: Int) = byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())
}
