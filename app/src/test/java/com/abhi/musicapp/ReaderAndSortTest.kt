package com.abhi.musicapp

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.library.SongSort
import com.abhi.musicapp.library.SortOrder
import com.abhi.musicapp.reader.chunkText
import com.abhi.musicapp.reader.wavHeader
import com.abhi.musicapp.ui.screens.parseLrc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderAndSortTest {
    @Test fun lrcLinesAreTimedAndSorted() {
        val l = parseLrc("[ar:Someone]\n[00:12.50]Second\n[00:05.00]First\n[01:00]Last")
        assertEquals(listOf(5_000L to "First", 12_500L to "Second", 60_000L to "Last"), l)
        assertTrue(parseLrc("Just words\nno times").isEmpty())
    }

    @Test fun chunksBreakAtSentencesAndKeepEverything() {
        val text = (1..400).joinToString(" ") { "Sentence number $it ends here." }
        val chunks = chunkText(text, max = 500)
        assertTrue(chunks.all { it.length <= 500 })
        assertTrue(chunks.dropLast(1).all { it.endsWith(".") })
        assertEquals(text.replace(" ", ""), chunks.joinToString("").replace(" ", ""))
    }

    @Test fun wavHeaderDescribesMono16Bit() {
        val h = wavHeader(48_000, 24_000)
        assertEquals(44, h.size)
        assertEquals("RIFF", String(h, 0, 4)); assertEquals("WAVE", String(h, 8, 4)); assertEquals("data", String(h, 36, 4))
        val bb = java.nio.ByteBuffer.wrap(h).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(24_000, bb.getInt(24)); assertEquals(1, bb.getShort(22).toInt()); assertEquals(48_000, bb.getInt(40))
    }

    @Test fun sortOrders() {
        fun s(id: Long, t: String, a: String, d: Long) = Song(id, t, a, d, Uri.EMPTY)
        val songs = listOf(s(1, "beta", "Zed", 300), s(3, "Alpha", "amy", 100), s(2, "gamma", "", 200))
        assertEquals(listOf(3L, 2L, 1L), SongSort.apply(songs, SortOrder.NEWEST).map { it.id })
        assertEquals(listOf("Alpha", "beta", "gamma"), SongSort.apply(songs, SortOrder.A_TO_Z).map { it.title })
        assertEquals(listOf("amy", "Zed", ""), SongSort.apply(songs, SortOrder.ARTIST).map { it.artist })
        assertEquals(listOf(300L, 200L, 100L), SongSort.apply(songs, SortOrder.LONGEST).map { it.durationMs })
        assertEquals(listOf(100L, 200L, 300L), SongSort.apply(songs, SortOrder.SHORTEST).map { it.durationMs })
        assertEquals(listOf(2L, 3L, 1L), SongSort.apply(songs, SortOrder.MOST_PLAYED) { if (it == 2L) 5 else if (it == 3L) 1 else 0 }.map { it.id })
    }
}
