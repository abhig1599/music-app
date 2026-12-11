package com.abhi.musicapp

import androidx.test.core.app.ApplicationProvider
import com.abhi.musicapp.library.PlaylistImport
import com.abhi.musicapp.library.PlaylistStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaylistImportTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun m3uEntriesResolveByPathThenName() {
        val entries = PlaylistImport.parseM3u("\uFEFF#EXTM3U\n#EXTINF:123,A - B\n../Songs/a.mp3\n\n/storage/x/b.MP3\nC:\\\\Music\\\\c.flac\n")
        assertEquals(listOf("../Songs/a.mp3", "/storage/x/b.MP3", "C:\\\\Music\\\\c.flac"), entries)
        val byPath = mapOf("/storage/emulated/0/music/songs/a.mp3" to 1L, "/storage/x/b.mp3" to 2L)
        val byName = mapOf("c.flac" to 3L)
        assertEquals(listOf(1L, 2L, 3L), entries.map { PlaylistImport.resolve(it, "/storage/emulated/0/Music/Lists", byPath, byName) })
    }

    @Test fun importsOnceAddsNewSongsAndRespectsDeletes() {
        val store = PlaylistStore(ctx)
        PlaylistImport.merge(ctx, listOf(PlaylistImport.Found("ms:1", "Road trip", listOf(5L, 6L))))
        assertEquals(listOf(5L, 6L), store.load().single { it.name == "Road trip" }.songIds)
        // A song added on the phone later joins; nothing is duplicated.
        PlaylistImport.merge(ctx, listOf(PlaylistImport.Found("ms:1", "Road trip", listOf(5L, 6L, 7L))))
        assertEquals(listOf(5L, 6L, 7L), store.load().single { it.name == "Road trip" }.songIds)
        // Deleted in the app: it is not brought back.
        store.delete("Road trip")
        PlaylistImport.merge(ctx, listOf(PlaylistImport.Found("ms:1", "Road trip", listOf(5L, 6L, 7L, 8L))))
        assertEquals(null, store.load().firstOrNull { it.name == "Road trip" })
    }
}
