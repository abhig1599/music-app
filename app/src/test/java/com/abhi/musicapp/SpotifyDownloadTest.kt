package com.abhi.musicapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.download.SongMatch
import com.abhi.musicapp.download.SpotifyPlaylists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Spotify playlist links, the song list read from Spotify's API, and picking the right YouTube upload. No network. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SpotifyDownloadTest {
    @Test fun playlistIdFromEveryLinkShape() {
        val id = "37i9dQZF1DXcBWIGoYBM5M"
        assertEquals(id, SpotifyPlaylists.playlistId("https://open.spotify.com/playlist/$id?si=abc123"))
        assertEquals(id, SpotifyPlaylists.playlistId("https://open.spotify.com/intl-de/playlist/$id"))
        assertEquals(id, SpotifyPlaylists.playlistId("spotify:playlist:$id"))
        assertNull(SpotifyPlaylists.playlistId("https://open.spotify.com/track/$id"))
        assertTrue(SpotifyPlaylists.isSpotifyLink("https://spotify.link/xyz"))
    }

    @Test fun readsNameAndSongsFromTheEmbedPage() {
        val html = """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Road Trip","trackList":[
            {"uri":"spotify:track:abc","title":"Blinding Lights","subtitle":"The Weeknd","duration":200040,"entityType":"track"},
            {"uri":"spotify:track:def","title":"Stay","subtitle":"The Kid LAROI,\u00a0Justin Bieber","duration":141805,"entityType":"track"},
            {"uri":"spotify:episode:xyz","title":"Podcast","subtitle":"Show","duration":1000,"entityType":"episode"}
        ]}}}}}}</script></html>"""
        val p = SpotifyPlaylists.parseEmbed(html)
        assertEquals("Road Trip", p.title)
        assertEquals(listOf("sp_abc", "sp_def"), p.tracks.map { it.id })
        assertEquals("The Kid LAROI, Justin Bieber", p.tracks[1].artist)
        assertEquals(200, p.tracks[0].durationSec)
        val w = SongMatch.parse(p.tracks[1].url)!!
        assertEquals("Stay", w.title); assertEquals("The Kid LAROI", w.artist); assertEquals(141, w.durationSec)
    }

    @Test fun aPageWithoutPlaylistDataSaysSoPlainly() {
        val e = runCatching { SpotifyPlaylists.parseEmbed("<html>nothing</html>") }.exceptionOrNull()
        assertTrue(e is com.abhi.musicapp.download.DownloadException)
    }

    @Test fun titlesWithColonsSurviveTheQueue() {
        val w = SongMatch.parse(SongMatch.matchUrl("Part 2: Reprise", "A:B", 99))!!
        assertEquals("Part 2: Reprise", w.title); assertEquals("A:B", w.artist); assertEquals(99, w.durationSec)
    }

    @Test fun picksTheStudioVersionOverLiveCoverAndSpedUp() {
        val w = SongMatch.Wanted("Blinding Lights", "The Weeknd", 200)
        val c = listOf(
            SongMatch.Candidate("live", "The Weeknd - Blinding Lights (Live at the Grammys)", "The Weeknd", 260),
            SongMatch.Candidate("sped", "Blinding Lights (sped up)", "edits", 160),
            SongMatch.Candidate("cover", "Blinding Lights - cover", "Some Singer", 201),
            SongMatch.Candidate("official", "The Weeknd - Blinding Lights (Official Audio)", "TheWeekndVEVO", 202),
            SongMatch.Candidate("topic", "Blinding Lights", "The Weeknd - Topic", 200),
        )
        assertEquals("topic", SongMatch.pick(c, w)!!.url)
        assertEquals("official", SongMatch.pick(c.filterNot { it.url == "topic" }, w)!!.url)
    }

    @Test fun keepsALiveSongWhenSpotifyAsksForTheLiveOne() {
        val w = SongMatch.Wanted("Hotel California - Live", "Eagles", 430)
        val c = listOf(
            SongMatch.Candidate("studio", "Eagles - Hotel California", "Eagles - Topic", 391),
            SongMatch.Candidate("live", "Eagles - Hotel California (Live)", "Eagles", 428),
        )
        assertEquals("live", SongMatch.pick(c, w)!!.url)
    }

    @Test fun eachTabTakesOnlyItsOwnLinks() {
        assertTrue(com.abhi.musicapp.ui.screens.isYouTubeLink("https://www.youtube.com/playlist?list=PL123"))
        assertTrue(com.abhi.musicapp.ui.screens.isYouTubeLink("https://youtu.be/abc"))
        assertTrue(com.abhi.musicapp.ui.screens.isYouTubeLink("music.youtube.com/watch?v=abc"))
        assertTrue(!com.abhi.musicapp.ui.screens.isYouTubeLink("https://open.spotify.com/playlist/7mZZkjpyoY83wHbssEtzNF"))
        assertTrue(!SpotifyPlaylists.isSpotifyLink("https://www.youtube.com/playlist?list=PL123"))
        assertEquals("7mZZkjpyoY83wHbssEtzNF", SpotifyPlaylists.playlistId("https://open.spotify.com/playlist/7mZZkjpyoY83wHbssEtzNF?si=iei3JxIaQSeiPmzUgjHBiA"))
    }
}
