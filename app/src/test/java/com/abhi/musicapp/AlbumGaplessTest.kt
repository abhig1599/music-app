package com.abhi.musicapp

import androidx.media3.common.MediaMetadata
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.playback.isAlbumSequence
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlbumGaplessTest {
    private fun m(album: String?, artist: String?, track: Int?) = MediaMetadata.Builder().setAlbumTitle(album).setArtist(artist).setTrackNumber(track).build()

    @Test fun nextTrackOfSameAlbumStaysGapless() {
        assertTrue(isAlbumSequence(m("Abbey Road", "The Beatles", 1), m("Abbey Road", "The Beatles", 2)))
    }

    @Test fun everythingElseStillTransitions() {
        assertFalse(isAlbumSequence(m("Abbey Road", "The Beatles", 1), m("Abbey Road", "The Beatles", 3))) // skipped ahead (shuffle)
        assertFalse(isAlbumSequence(m("Abbey Road", "The Beatles", 2), m("Let It Be", "The Beatles", 3)))   // different album
        assertFalse(isAlbumSequence(m(null, "X", 1), m(null, "X", 2)))                                      // untagged
        assertFalse(isAlbumSequence(m("Hits", "A", 1), m("Hits", "B", 2)))                                  // same name, other artist
        assertFalse(isAlbumSequence(m("Abbey Road", "The Beatles", null), m("Abbey Road", "The Beatles", 2)))
    }
}
