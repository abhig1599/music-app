package com.abhi.musicapp.library

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Brings the phone's existing playlists into the app, automatically and read-only:
 *  - playlists in Android's media library (made by the system music app, file managers and most players that save
 *    playlists to the phone), and
 *  - .m3u / .m3u8 playlist files sitting in any folder.
 * Each one becomes an app playlist with the same name. Songs added to it on the phone later are added here too; songs
 * are never removed, and a playlist the user deletes in the app is not brought back. Playlists kept privately inside
 * another app (Spotify, YouTube Music and the like) are not visible to other apps and can't be imported.
 */
object PlaylistImport {
    private const val PREFS = "playlist_import"

    data class Found(val key: String, val name: String, val songIds: List<Long>)

    /** Import or update; returns how many playlists changed. Safe to call on every launch. */
    suspend fun run(ctx: Context): Int = withContext(Dispatchers.IO) {
        if (!LibraryRepository.hasAudioPermission(ctx)) return@withContext 0
        val found = runCatching { mediaStorePlaylists(ctx) }.getOrDefault(emptyList()) + runCatching { playlistFiles(ctx) }.getOrDefault(emptyList())
        merge(ctx, found)
    }

    internal fun merge(ctx: Context, found: List<Found>): Int {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val known = prefs.getStringSet("keys", emptySet())!!.toMutableSet()
        val deleted = prefs.getStringSet("deleted", emptySet())!!
        val store = PlaylistStore(ctx)
        var changed = 0
        for (f in found.distinctBy { it.key }) {
            if (f.songIds.isEmpty() || f.key in deleted) continue
            val name = f.name.trim().ifBlank { "Imported playlist" }
            val existing = store.load().firstOrNull { it.name.equals(name, ignoreCase = true) }
            if (existing == null) {
                if (f.key in known) { prefs.edit().putStringSet("deleted", deleted + f.key).apply(); continue } // the user deleted it here
                store.create(name)
            }
            val target = existing?.name ?: name
            val have = store.load().firstOrNull { it.name == target }?.songIds?.toSet() ?: emptySet()
            val add = f.songIds.filter { it !in have }.distinct()
            if (add.isNotEmpty()) { store.addSongs(target, add); changed++ }
            known += f.key
        }
        prefs.edit().putStringSet("keys", known).apply()
        return changed
    }

    @Suppress("DEPRECATION")
    private fun mediaStorePlaylists(ctx: Context): List<Found> {
        val cr = ctx.contentResolver
        val out = ArrayList<Found>()
        cr.query(MediaStore.Audio.Playlists.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Playlists._ID, MediaStore.Audio.Playlists.NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0); val name = c.getString(1) ?: continue
                val members = ArrayList<Long>()
                cr.query(MediaStore.Audio.Playlists.Members.getContentUri("external", id), arrayOf(MediaStore.Audio.Playlists.Members.AUDIO_ID),
                    null, null, MediaStore.Audio.Playlists.Members.PLAY_ORDER)?.use { m -> while (m.moveToNext()) members += m.getLong(0) }
                out += Found("ms:$id", name, members)
            }
        }
        return out
    }

    /** .m3u / .m3u8 files the media library knows about; entries are matched to songs by path, then by file name. */
    @Suppress("DEPRECATION")
    private fun playlistFiles(ctx: Context): List<Found> {
        val cr = ctx.contentResolver
        val byPath = HashMap<String, Long>(); val byName = HashMap<String, Long>()
        cr.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) { val id = c.getLong(0); c.getString(1)?.let { byPath[it.lowercase()] = id }; c.getString(2)?.let { byName[it.lowercase()] = id } }
        }
        val files = MediaStore.Files.getContentUri("external")
        val out = ArrayList<Found>()
        cr.query(files, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.DISPLAY_NAME),
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?", arrayOf("%.m3u", "%.m3u8"), null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0); val path = c.getString(1).orEmpty(); val name = c.getString(2) ?: continue
                val text = runCatching { cr.openInputStream(ContentUris.withAppendedId(files, id))?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
                    ?: runCatching { File(path).readText() }.getOrNull() ?: continue
                val dir = File(path).parent.orEmpty()
                out += Found("m3u:${path.ifBlank { name }}", name.substringBeforeLast('.'), parseM3u(text).mapNotNull { e -> resolve(e, dir, byPath, byName) })
            }
        }
        return out
    }

    /** Entries of an M3U playlist, in order (comments and #EXT lines dropped). */
    internal fun parseM3u(text: String): List<String> =
        text.removePrefix("﻿").lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()

    internal fun resolve(entry: String, dir: String, byPath: Map<String, Long>, byName: Map<String, Long>): Long? {
        val e = entry.replace('\\', '/').removePrefix("file://")
        val abs = if (e.startsWith("/")) e else File(dir, e).normalize().path
        return byPath[abs.lowercase()] ?: byName[e.substringAfterLast('/').lowercase()]
    }
}
