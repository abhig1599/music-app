package com.abhi.musicapp

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.abhi.musicapp.online.*
import com.github.takahirom.roborazzi.captureRoboImage
import com.abhi.musicapp.ui.components.NowPlayingBar
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ChartsAndCancelTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private var opened = 0; private var cancelled = 0; private var toggled = 0

    private fun bar() = rule.setContent { Box(Modifier.fillMaxSize()) { Box(Modifier.align(Alignment.BottomCenter)) {
        NowPlayingBar("Song", "Folder", "00:01", true, 0.2f, { opened++ }, { toggled++ }, onCancel = { cancelled++ }) } } }

    private fun hold(dx: Float, dy: Float, back: Boolean = false) {
        rule.onNodeWithTag("miniPlayer").performTouchInput {
            down(center); advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(12) { moveBy(Offset(dx * density / 12, dy * density / 12), 16) }
            if (back) repeat(12) { moveBy(Offset(-dx * density / 12, -dy * density / 12), 16) }
            up()
        }
        rule.waitForIdle()
    }

    @Test fun holdAndDragUpStopsTheSong() { bar(); hold(0f, -62f); assertEquals(1, cancelled); assertEquals(0, opened) }
    @Test fun comingBackKeepsTheSong() { bar(); hold(0f, -62f, back = true); assertEquals(0, cancelled); assertEquals(0, opened); rule.onNodeWithTag("cancelSong").assertDoesNotExist() }
    @Test fun lettingGoElsewhereKeepsTheSong() { bar(); hold(120f, -10f); assertEquals(0, cancelled); assertEquals(0, opened) }
    @Test fun tapStillOpensAndAQuickSwipeDoesNothing() {
        bar(); rule.onNodeWithTag("miniPlayer").performTouchInput { click(Offset(40f, centerY)) }; rule.waitForIdle(); assertEquals(1, opened)
        rule.onNodeWithTag("miniPlayer").performTouchInput { swipeUp(startY = centerY, endY = centerY - 80 * density, durationMillis = 80) }; rule.waitForIdle(); assertEquals(0, cancelled)
    }
    @Test fun screenReadersCanStopToo() { bar(); rule.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.CustomActions)).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions].first().action(); assertEquals(1, cancelled) }

    private fun yt(i: Int) = OnlineTrack(OnlineSource.YOUTUBE, "yt:v$i", "T$i", "A", 9, "")

    @Test fun aPlayingChartGrowsButAnotherQueueIsLeftAlone() {
        VideoQueue.start((1..15).map { yt(it) }, 3); VideoQueue.grow((1..100).map { yt(it) }); assertEquals(100, VideoQueue.state.value.tracks.size); assertEquals(3, VideoQueue.state.value.index)
        VideoQueue.start(listOf(yt(7), yt(8)), 0); VideoQueue.grow((1..100).map { yt(it) }); assertEquals(2, VideoQueue.state.value.tracks.size)
    }

    @Test fun chartIsKeptOnThePhone() { ChartFeed.write(ctx, "in-YouTube Top 100", listOf(yt(1), yt(2))); val r = ChartFeed.read(ctx, "in-YouTube Top 100")!!; assertEquals(listOf("yt:v1", "yt:v2"), r.second.map { it.key }); assertTrue(System.currentTimeMillis() - r.first < 60_000); assertNull(ChartFeed.read(ctx, "nothing")) }

    @Test fun shuffleKeepsTheSongAndComesBackInOrder() {
        val all = (1..20).map { yt(it) }; VideoQueue.start(all, 4); VideoQueue.toggleShuffle()
        assertEquals("yt:v5", VideoQueue.state.value.now!!.key); assertEquals(all.map { it.id }.toSet(), VideoQueue.state.value.tracks.map { it.id }.toSet()); assertEquals(20, VideoQueue.state.value.tracks.size)
        VideoQueue.next(); val now = VideoQueue.state.value.now!!; VideoQueue.toggleShuffle(); assertEquals(all, VideoQueue.state.value.tracks); assertEquals(now, VideoQueue.state.value.now)
        VideoQueue.start(all.take(2), 1); while (VideoQueue.state.value.repeat != VideoQueue.Repeat.OFF) VideoQueue.cycleRepeat()
        assertFalse(VideoQueue.hasNext()); VideoQueue.next(); assertEquals(1, VideoQueue.state.value.index); VideoQueue.cycleRepeat(); VideoQueue.next(); assertEquals(0, VideoQueue.state.value.index); VideoQueue.cycleRepeat(); VideoQueue.cycleRepeat()
    }

    @Test fun songSearchReadsNamesCoversAndDropsDoubles() {
        fun s(id: Int, n: String) = """{"kind":"song","trackId":$id,"trackName":"$n","artistName":"Sai","trackTimeMillis":259853,"previewUrl":"https://p/x.m4a","artworkUrl100":"https://a/c.jpg/100x100bb.jpg","trackViewUrl":"https://music.apple.com/x"}"""
        val l = Charts.parseSongs("""{"results":[${s(1, "Radhimaa")},${s(2, "Radhimaa")},${s(3, "Other")},{"kind":"music-video","trackId":4}]}""")
        assertEquals(listOf("it:1", "it:3"), l.map { it.key }); assertEquals(259, l[0].durationSec); assertEquals("https://a/c.jpg/400x400bb.jpg", l[0].artUrl)
        assertTrue(l.all { it.downloadUrl == null && it.source == OnlineSource.YOUTUBE }); assertThrows(OnlineException::class.java) { Charts.parseSongs("<html>") }
    }

    @Test fun genreChartAndYouTubeFeed() {
        val g = Charts.parseGenre("""{"feed":{"entry":[{"im:name":{"label":"SWIM"},"im:artist":{"label":"BTS"},"id":{"attributes":{"im:id":"9"}},"im:image":[{"label":"https://a/55x55bb.png"},{"label":"https://a/170x170bb.png"}],
            "link":[{"attributes":{"type":"text/html","href":"https://page"}},{"attributes":{"type":"audio/x-m4a","href":"https://prev"}}]}]}}""")
        assertEquals("SWIM", g[0].title); assertEquals("https://prev", g[0].streamUrl); assertEquals("https://page", g[0].pageUrl); assertTrue(Charts.parseGenre("""{"feed":{}}""").isEmpty())
        val y = Charts.parseFeed("<feed><title>Top</title><entry><yt:videoId>Ddm7VUgw5Vw</yt:videoId><title>A &amp; B</title><author><name>DMF</name></author></entry></feed>")
        assertEquals("yt:Ddm7VUgw5Vw", y[0].key); assertEquals("A & B", y[0].title); assertEquals("DMF", y[0].artist)
    }

    @Test fun linksAreRecognised() {
        assertEquals("jR3rWCBeO6M", YouTube.videoId("https://www.youtube.com/watch?v=jR3rWCBeO6M&list=RDMMjR3rWCBeO6M&start_radio=1")); assertEquals("jR3rWCBeO6M", YouTube.videoId("youtu.be/jR3rWCBeO6M?si=x"))
        assertNull(SyncedPlaylists.platform("https://www.youtube.com/watch?v=jR3rWCBeO6M&list=RDMMjR3rWCBeO6M")); assertNull(YouTube.videoId("https://evil.test/watch?v=jR3rWCBeO6M"))
        assertEquals("YouTube Music", SyncedPlaylists.platform("https://music.youtube.com/playlist?list=PL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq&si=1"))
        assertEquals("https://music.apple.com/in/playlist/pl.c0e98d2423e5", SyncedPlaylists.tidy("https://music.apple.com/in/playlist/top-100-india/pl.c0e98d2423e5?ls=1"))
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM", SyncedPlaylists.tidy("https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM?si=abc"))
        assertNull(SyncedPlaylists.platform("radhimaa"))
    }

    @Test fun applePlaylistPageAndStore() {
        val (name, ids) = SyncedPlaylists.parseApple("""<script id=x type="application/ld+json">{"@type":"MusicPlaylist","name":"Say \"hi\"","track":[{"url":"https://music.apple.com/in/song/a-1/681"},{"url":"https://music.apple.com/in/song/682?x=1"}]}</script>""")
        assertEquals("Say \"hi\"", name); assertEquals(listOf("681", "682"), ids)
        val p = SyncedPlaylist("https://l", "Spotify", "Mix", 5, listOf(Charts.fromRemote(com.abhi.musicapp.download.RemoteTrack("sp_1", "T", "A", 9, "match:9:T:A"))))
        SyncedPlaylists.merge(ctx, listOf(p)); SyncedPlaylists.merge(ctx, listOf(p.copy(title = "Again")))
        assertEquals(listOf(p), SyncedPlaylists.load(ctx)); SyncedPlaylists.remove(ctx, p.link); assertTrue(SyncedPlaylists.load(ctx).isEmpty())
    }

    /** Asks the real services. Only runs when LIVE=1, so ordinary test runs need no internet. */
    @Test fun liveServicesAnswer() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1")
        Charts.forCountry("in").filter { it.list == null }.forEach { c -> val l = Charts.songs(ctx, c, "in"); println("LIVE ${c.label}: ${l.size} ${l.first().title} | ${l.first().artist} | art ${l.first().artUrl != null}"); assertTrue(c.label, l.size > 20) }
        val r = Charts.search("radhimaa", "in"); println("LIVE search ${r.map { it.title }.take(3)}"); assertTrue(r.any { "Radhimaa" in it.title })
        println("LIVE pasted " + YouTube.song("jR3rWCBeO6M").title)
        for (u in listOf("https://music.apple.com/in/playlist/top-100-india/pl.c0e98d2423e54c39b3df955c24df3cc5", "https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM")) { val p = SyncedPlaylists.sync(ctx, u); println("LIVE ${p.platform} ${p.title} ${p.tracks.size} ${p.tracks.first().title} | ${p.tracks.first().artist}"); assertTrue(p.tracks.size > 20) }
    }
}
