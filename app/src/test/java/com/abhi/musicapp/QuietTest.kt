package com.abhi.musicapp

import kotlinx.coroutines.async
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.abhi.musicapp.library.*
import com.abhi.musicapp.online.*
import com.abhi.musicapp.playback.Session
import com.abhi.musicapp.ui.HomeMode
import com.abhi.musicapp.ui.quiet.*
import com.abhi.musicapp.ui.theme.MusicAppTheme
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

/** The redesigned app: four places, one queue, and lists that end. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", instrumentedPackages = ["androidx.loader.content"])
class QuietTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun phone(i: Int, t: String = "P$i", a: String = "A$i") = Song(i.toLong(), t, a, 200_000L, android.net.Uri.parse("content://media/$i"), "Music/Phone", album = if (i % 2 == 0) "Even" else "")
    private fun yt(i: Int): Song { val t = OnlineTrack(OnlineSource.YOUTUBE, "yt:v$i", "V$i", "B$i", 180, ""); OnlineTracks.remember(listOf(t)); return t.toSong() }

    @Before fun fresh() { Session.resetForTest(); Quiet.resetForTest(); HomeMode.set(ctx, true); ctx.getSharedPreferences("mine", 0).edit().clear().commit(); Library.setForTest((1..8).map { phone(it) }) }
    @After fun away() { Session.resetForTest(); Quiet.resetForTest(); HomeMode.forgetForTest(); Library.setForTest(null) }
    private fun show(c: @Composable () -> Unit) = rule.setContent { MusicAppTheme { c() } }

    private fun SearchHistoryClear() { ctx.getSharedPreferences("music_app_prefs", 0).edit().remove("search_history").commit() }

    // ---- one queue ----
    @Test fun runsAreCutWhereTheKindChanges() {
        val k = listOf(false, false, true, true, true, false)
        assertEquals(0 to 2, Session.runAround(k, 1)); assertEquals(2 to 5, Session.runAround(k, 4)); assertEquals(5 to 6, Session.runAround(k, 5)); assertEquals(0 to 1, Session.runAround(listOf(true), 0))
    }

    @Test fun mixedListGoesFromVideosToPhoneSongsAndKeepsEverySong() {
        val l = listOf(phone(1), yt(1), yt(2), phone(2)); Session.play(l, 1)
        var s = Session.state.value; assertTrue(s.video); assertEquals(listOf(1L), s.before.map { it.id }); assertEquals(listOf(2L), s.after.map { it.id }); assertEquals(2, VideoQueue.state.value.tracks.size)
        Session.videoEnded(); assertEquals(1, VideoQueue.state.value.index); assertTrue(Session.state.value.video)
        Session.videoEnded(); s = Session.state.value; assertFalse(s.video); assertEquals(l.take(3).map { it.id }, s.before.map { it.id }); assertTrue(s.after.isEmpty()); assertFalse(s.done)
    }

    @Test fun listEndsAndNothingIsAdded() {
        Session.play(listOf(yt(1), yt(2)), 1); Session.videoEnded(); assertTrue(Session.state.value.done); assertEquals(2, VideoQueue.state.value.tracks.size)
        Session.again(); assertFalse(Session.state.value.done); assertEquals(0, VideoQueue.state.value.index)
    }

    @Test fun stopsAfterThisSongWhenAsked() { Session.play(listOf(yt(1), yt(2), phone(1)), 0); Session.stopAfterSong(true); Session.videoEnded(); assertTrue(Session.state.value.done); assertEquals(0, VideoQueue.state.value.index); assertFalse(Session.state.value.lastSong) }

    @Test fun playNextOfTheOtherKindGoesRightAfterThisSong() {
        Session.play(listOf(yt(1), yt(2), yt(3)), 0); Session.playNext(yt(9)); assertEquals("yt:v9", VideoQueue.state.value.tracks[1].key)
        Session.playNext(phone(5)); assertEquals(1, VideoQueue.state.value.tracks.size); assertEquals(listOf(5L, yt(9).id, yt(2).id, yt(3).id), Session.state.value.after.map { it.id })
        Session.addToQueue(phone(6)); assertEquals(6L, Session.state.value.after.last().id)
        Session.videoEnded(); assertFalse(Session.state.value.video); assertEquals(yt(9).id, Session.state.value.after.first().id)
    }

    @Test fun listeningTimeAddsUpWithoutPausesAndPlayingAgainLeavesTheEnd() {
        Session.play(listOf(phone(1)), 0); Session.heard(1_000, true); Session.heard(2_000, true); Session.heard(3_000, false); Session.heard(60_000, true); Session.heard(61_000, true); Session.heard(400_000, true)
        assertEquals(1_000L + 1_000L + 3_000L, Session.state.value.heardMs) // a long gap counts as three seconds at most
        Session.audioEnded(); assertTrue(Session.state.value.done); Session.onAudioPlaying(); assertFalse(Session.state.value.done)
    }

    @Test fun anotherListFromOutsideTakesOver() { Session.play(listOf(yt(1), phone(1)), 0); com.abhi.musicapp.playback.PlayerManager.playAll(listOf(phone(3)), 0); assertFalse(Session.state.value.video); assertTrue(Session.state.value.after.isEmpty()) }

    // ---- lists ----
    @Test fun yourMixIsTheSameAllDayFairAndFinite() {
        val songs = (1..60).map { phone(it, a = "Artist ${it % 4}") } + (61..90).map { phone(it) }; val day = LocalDate.of(2026, 12, 24)
        val a = YourMix.pick(songs, emptyList(), day, ZoneOffset.UTC); assertEquals(20, a.size); assertEquals(a, YourMix.pick(songs, emptyList(), day, ZoneOffset.UTC)); assertNotEquals(a, YourMix.pick(songs, emptyList(), day.plusDays(1), ZoneOffset.UTC))
        assertTrue(a.groupBy { it.artist }.all { it.value.size <= 3 }); assertEquals(a.size, a.distinctBy { it.id }.size); assertTrue(YourMix.pick(songs.take(4), emptyList(), day).isEmpty())
        val today = day.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli() // hearing it doesn't change it
        assertEquals(a, YourMix.pick(songs, a.map { ListenLog.Listen(today, it.id, it.title, it.artist, 60_000) }, day, ZoneOffset.UTC))
    }

    @Test fun portionsAreShorterLists() { val l = (1..50).map { phone(it) }; assertEquals(5, portion(l, n = 5).size); assertEquals(9, portion(l, minutes = 30).size); assertEquals(50, portion(l).size); assertEquals(1, portion(listOf(phone(1).copy(durationMs = 9_000_000)), minutes = 30).size) }

    @Test fun phoneSearchFindsAllWordsNamesFirst() { val l = listOf(phone(1, "In the rain", "Mori"), phone(2, "Rain", "Zed"), phone(3, "Sun", "Rain Band")); assertEquals(listOf(2L, 1L, 3L), onPhone(l, "rain").map { it.id }); assertEquals(listOf(1L), onPhone(l, "rain mori").map { it.id }); assertTrue(onPhone(l, " ").isEmpty()) }

    @Test fun catalogueReadsArtistsAndAlbums() {
        val a = Catalogue.parseArtists("""{"results":[{"wrapperType":"artist","artistName":"Arijit Singh","artistId":484568188,"primaryGenreName":"Bollywood"}]}"""); assertEquals("484568188", a[0].id)
        val b = Catalogue.parseAlbums("""{"results":[{"wrapperType":"artist"},{"wrapperType":"collection","collectionId":7,"collectionName":"Gehra Hua - Single","artistName":"A","releaseDate":"2026-11-28T08:00:00Z","trackCount":1,"artworkUrl100":"https://a/100x100bb.jpg"}]}""")
        assertEquals("Gehra Hua", b[0].title); assertEquals("2026", b[0].year); assertEquals("https://a/400x400bb.jpg", b[0].artUrl)
    }

    // ---- the player page ----
    @Test fun stageFoldsAndTheVideoStaysBigEnough() {
        for (h in listOf(560f, 640f, 700f, 800f, 920f)) for (video in listOf(true, false)) { val m = StageMath(360f, h, video)
            assertEquals(m.art, m.artHeight(0f), 0.01f); assertEquals(m.small, m.artHeight(1f), 0.01f); assertEquals(0f, m.controlsHeight(1f), 0.01f); assertArrayEquals(floatArrayOf(0f, 0f, m.cardWidth, m.art), m.picture(0f), 0.01f); assertTrue(m.range > 0)
            for (i in 0..20) for (s in listOf(0f, 0.5f, 1f)) { val p = i / 20f; val v = m.picture(p, s); if (video) { assertTrue(v[2] >= 199.9f && v[3] >= 199.9f); assertTrue(v[1] + v[3] <= m.artHeight(p) + 0.01f) } } }
    }

    private fun player(video: Boolean = true) = show { NowPage(true, {}, {}, {}, {}, NowFixture((1..30).map { if (video) yt(it) else phone(it) }, video = video)) }
    @Test fun scrollingUpFoldsThePlayerEvenFromTheTimeLine() {
        player(); rule.onNodeWithTag("timeLine").performTouchInput { down(center); repeat(14) { moveBy(Offset(0f, -30f * density), 30) }; repeat(6) { advanceEventTime(60); moveBy(Offset(0f, -0.5f)) }; up() }; rule.waitForIdle()
        rule.onNodeWithTag("controls").assertDoesNotExist(); rule.onNodeWithTag("youtubePlayer", useUnmergedTree = true).assertIsDisplayed(); rule.onNodeWithTag("queue_2").assertIsDisplayed()
        rule.onNodeWithText("Queue").performClick(); rule.waitForIdle(); rule.onNodeWithTag("controls").assertExists()
        rule.onNodeWithTag("controls").performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, -15f * density), 30) }; advanceEventTime(300); up() }; rule.waitForIdle(); rule.onNodeWithTag("controls").assertExists() // a nudge settles back
    }
    @Test fun timeLineFollowsASidewaysFinger() {
        player(false)
        fun at() = rule.onNodeWithTag("timeLine").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        val before = at()
        rule.onNodeWithTag("timeLine").performTouchInput { down(Offset(width * 0.3f, centerY)); repeat(10) { moveBy(Offset(width * 0.05f, 0f), 16) } }; rule.waitForIdle(); assertEquals(0.8f, at(), 0.03f)
        rule.onNodeWithTag("timeLine").performTouchInput { up() }; rule.waitForIdle(); assertEquals(before, at(), 0.01f)
    }

    // ---- moving about ----
    @Test fun fourPlacesAndBack() {
        val went = mutableListOf<String>(); show { QuietShell { went += it } }
        rule.onNodeWithTag("nothingYet").assertExists()
        rule.onNodeWithTag("tab_find").performClick(); rule.waitForIdle(); rule.onNodeWithTag("findField").assertExists()
        rule.onNodeWithTag("findField").performTextInput("sleep"); rule.waitForIdle(); rule.onNodeWithTag("line_tool_Sleep timer").performClick(); rule.waitForIdle(); rule.onNodeWithText("When should it stop?").assertExists()
        rule.onNodeWithText("After this song").performClick(); rule.waitForIdle(); assertTrue(Session.state.value.lastSong)
        rule.onNodeWithTag("tab_mine").performClick(); rule.waitForIdle(); rule.onNodeWithTag("word_albums").performClick(); rule.waitForIdle(); rule.onNodeWithTag("line_Even").performClick(); rule.waitForIdle()
        rule.onNodeWithText("that's all 4").assertExists(); rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle(); rule.onNodeWithTag("word_albums").assertIsSelected()
        rule.onNodeWithTag("tab_more").performClick(); rule.waitForIdle(); rule.onNodeWithTag("line_tool_Party").performClick(); assertEquals(listOf("groupplay"), went)
    }

    @Test fun offlineSearchAsksNobody() { HomeMode.set(ctx, false); SearchHistoryClear(); Mine.setStart(ctx, Mine.Tab.FIND); show { QuietShell {} }; rule.onNodeWithText("Looking on this phone only").assertExists(); rule.onNodeWithTag("findField").performTextInput("zzzz"); rule.waitForIdle(); rule.onNodeWithText("not on this phone").assertExists() }

    @Test fun startPlaceIsTheUsersChoice() { Mine.setStart(ctx, Mine.Tab.MINE); Quiet.resetForTest(); show { QuietShell {} }; rule.onNodeWithTag("tab_mine").assertIsSelected() }

    @Test fun everyToolCanBeFoundByName() { var tools = emptyList<Tool>(); show { tools = rememberTools({}, {}) }; rule.waitForIdle(); assertEquals(17, tools.size); tools.forEach { t -> assertTrue(t.name, t.answers(t.name.lowercase())) }; assertTrue(tools.first { it.name == "Sound" }.answers("bass")); assertFalse(tools.first { it.name == "Sound" }.answers("radhimaa")) }

    @Test fun onlineSongsCanGoIntoPlaylists() { PlaylistStore(ctx).delete("Mix1"); PlaylistStore(ctx).create("Mix1"); val s = yt(3); show { SongMenu(s, false, {}, {}) }; rule.onNodeWithText("Add to playlist").performClick(); rule.waitForIdle(); rule.onNodeWithText("No song is loaded.").assertDoesNotExist(); rule.onNodeWithText("Mix1").performClick(); rule.waitForIdle(); assertEquals(listOf(s.id), PlaylistStore(ctx).load().first { it.name == "Mix1" }.songIds); assertEquals(s.id, PlaylistOnline.songs(ctx).first { it.id == s.id }.id) }

    @Test fun removingAsksFirst() { val s = phone(4); show { SongMenu(s, false, {}, {}) }; rule.onNodeWithText("Remove from this app").performScrollTo().performClick(); rule.waitForIdle(); assertFalse(4L in BinStore(ctx).removedIds()); rule.onNodeWithText("Remove it").performClick(); assertTrue(4L in BinStore(ctx).removedIds()); BinStore(ctx).restore(4) }

    @Test fun theEndPageOffersOnlyWhatWasAskedFor() { show { NowPage(true, {}, {}, {}, {}, NowFixture(listOf(yt(1)), done = true)) }; rule.onNodeWithText("That's the end of your list.").assertExists(); rule.onNodeWithText("You listened for 42 minutes.").assertExists(); rule.onNodeWithText("Play it again").assertExists() }

    // ---- starting a song, lyrics, links, downloads ----
    @Test fun youtubeAnswersAreRead() {
        val y = com.abhi.musicapp.online.YouTubeData
        val s = y.parseSearch("""{"contents":[{"videoRenderer":{"videoId":"jR3rWCBeO6M","title":{"runs":[{"text":"Radhimaa "},{"text":"(Video)"}]},"lengthText":{"simpleText":"5:48"},"ownerText":{"runs":[{"text":"Think Music"}]}}},{"videoRenderer":{"videoId":"aaaaaaaaaaa","title":{"runs":[{"text":"Radio"}]}}}]}""")
        assertEquals(1, s.size); assertEquals("Radhimaa (Video)", s[0].title); assertEquals(348, s[0].durationSec)
        fun row(id: String, t: String) = """{"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","contentImage":{"x":{"thumbnailBadgeViewModel":{"text":"2:58"}}},"metadata":{"lockupMetadataViewModel":{"title":{"content":"$t"},"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[{"text":{"content":"Arijit Singh - Topic"}}]}]}}}}}}"""
        val (p, more) = y.parsePlaylist("""{"metadata":{"playlistMetadataRenderer":{"title":"Top 100"}},"contents":[${row("Ddm7VUgw5Vw", "One")},${row("bbbbbbbbbbb", "[Deleted video]")}],"continuationItemViewModel":{}}""")
        assertEquals("Top 100", p.title); assertEquals(listOf("One"), p.tracks.map { it.title }); assertEquals("Arijit Singh", p.tracks[0].artist); assertEquals(178, p.tracks[0].durationSec); assertFalse("a short list is whole", more)
        assertEquals(listOf("tok2"), y.nextPages("""{"a":[{"continuationItemViewModel":{"continuationCommand":{"innertubeCommand":{"continuationCommand":{"token":"tok2"}}}}}]}""")); assertTrue(y.nextPages("{}").isEmpty())
        assertEquals(3723, y.seconds("1:02:03")); assertEquals(0, y.seconds("LIVE"))
    }

    @Test fun theRingStandsForWhatIsDownloading() {
        val dc = com.abhi.musicapp.download.DownloadCenter; fun j(id: String, s: com.abhi.musicapp.download.DownloadJob.Status, p: Float = 0f, left: Int? = null) = com.abhi.musicapp.download.DownloadJob(id, "", id, "", "", s, p, leftSec = left)
        val S = com.abhi.musicapp.download.DownloadJob.Status.entries.associateBy { it.name }
        assertNull(dc.ring(listOf(j("a", S["DONE"]!!), j("b", S["FAILED"]!!))))
        val r = dc.ring(listOf(j("old", S["DONE"]!!), j("b", S["DOWNLOADING"]!!, 0.5f, 9)))!!; assertEquals("songs from before don't count", 0.5f, r.part, 0.001f); assertEquals(1, r.left); assertEquals(9, r.leftSec)
        assertNull("a song still waiting: nobody knows", dc.ring(listOf(j("b", S["DOWNLOADING"]!!, 0.5f, 9), j("c", S["PENDING"]!!)))!!.leftSec)
        assertEquals(11, dc.secondsLeft(10_000, 0.5f)); assertNull(dc.secondsLeft(10_000, 0.01f)); assertEquals("2 min left", timeLeft(61))
    }

    @Test fun theLineBeingSung() {
        val w = com.abhi.musicapp.library.SongLyrics.Words("[00:10.00]First\n[00:20.00]\n[00:30.00]Third"); val l = com.abhi.musicapp.library.SongLyrics
        assertEquals("", l.line(w, 5_000)); assertEquals("First", l.line(w, 12_000)); assertEquals("", l.line(w, 22_000)); assertEquals("Third", l.line(w, 99_000)); assertEquals("", l.line(com.abhi.musicapp.library.SongLyrics.Words("Plain words"), 9_000))
    }

    @Test fun lyricsOfAVideoUnderTheRecordCompany() {
        val l = com.abhi.musicapp.library.OnlineLyrics; val (t, a) = l.clean("@SaiAbhyankkar - Radhimaa (Music Video) | Bhagyashri Borse | Vivek", "Think Music India")
        assertEquals("Radhimaa" to "Sai Abhyankkar", l.otherWays(t, a).first()); assertTrue(l.otherWays("Radhimaa", "Sai").isEmpty())
        val json = """[{"trackName":"Radhimaa","artistName":"Someone Else","duration":260,"plainLyrics":"wrong"},{"trackName":"Radhimaa","artistName":"Sai Abhyankkar","duration":260,"syncedLyrics":"[00:01.00]La","plainLyrics":"La"}]"""
        assertEquals("another cut of the song: words without times", "La", l.pick(json, "Radhimaa", "SaiAbhyankkar", 348_000, sure = true)); assertTrue(l.pick(json, "Radhimaa", "Sai Abhyankkar", 260_000, sure = true)!!.startsWith("["))
    }

    @Test fun youtubeCoversLoseTheirBlackBars() {
        val b = android.graphics.Bitmap.createBitmap(480, 360, android.graphics.Bitmap.Config.ARGB_8888); val c = com.abhi.musicapp.ui.components.ArtworkCache
        assertEquals(270, c.wide("https://i.ytimg.com/vi/x/hqdefault.jpg", b)!!.height); assertEquals(360, c.wide("https://example.com/a.jpg", b)!!.height)
    }

    @Test fun lyricsAreFoundByNameWhenTheTitleNamesTheSinger() {
        val l = com.abhi.musicapp.library.OnlineLyrics
        assertEquals(listOf("Tu Mil Jaaye"), l.songNames("KING: Tu Mil Jaaye | Shah Rukh Khan").filter { it.startsWith("Tu") }); assertTrue("Veezha Veera" in l.songNames("Veezha Veera Lyrical (Tamil) | OM | Dhanush"))
        val json = """[{"trackName":"Kalyani","artistName":"Nobody Here","duration":288,"plainLyrics":"wrong"},{"trackName":"KALYANI (with Shreya Ghoshal)","artistName":"ARJN, KDS","duration":249,"syncedLyrics":"[00:01.00]La","plainLyrics":"La"}]"""
        val all = "KALYANI OFFICIAL MUSIC VIDEO | ARJN | KDS MONEY VERSE RECORDS"
        assertEquals("La", l.pickNamed(json, "Kalyani", all, 288_000)); assertTrue(l.pickNamed(json, "Kalyani", all, 250_000)!!.startsWith("[")); assertNull(l.pickNamed(json, "Kalyani", "someone else", 249_000))
    }

    // ---- bringing music over ----
    private fun came(name: String, text: String) = com.abhi.musicapp.online.BringMusic.read(name, text.byteInputStream())
    @Test fun spotifysOwnFileBringsLikedSongsAndPlaylists() {
        val a = came("YourLibrary.json", """{"tracks":[{"artist":"Adele","album":"21","track":"Rolling in the Deep","uri":"spotify:track:1c8gk2PeTE04A1pIDH9YMk"}],"albums":[]}""").single()
        assertEquals("Liked songs", a.name); assertEquals("sp_1c8gk2PeTE04A1pIDH9YMk", a.songs[0].id); assertEquals("Adele", a.songs[0].artist)
        val b = came("Playlist1.json", """{"playlists":[{"name":"Gym","items":[{"track":{"trackName":"Stay","artistName":"Justin","trackUri":"spotify:track:5PjdY0CKGZdEuoNab3yDmX"}},{"episode":{}}]},{"name":"Empty","items":[]}]}""").single(); assertEquals("Gym", b.name); assertEquals(1, b.songs.size)
        val zip = java.io.ByteArrayOutputStream().also { o -> java.util.zip.ZipOutputStream(o).use { z -> z.putNextEntry(java.util.zip.ZipEntry("Spotify Account Data/YourLibrary.json")); z.write("""{"tracks":[{"artist":"A","track":"B","uri":""}]}""".toByteArray()); z.putNextEntry(java.util.zip.ZipEntry("x/Read Me.pdf")); z.write(ByteArray(9)) } }.toByteArray()
        assertEquals("B", com.abhi.musicapp.online.BringMusic.read("my_spotify_data.zip", zip.inputStream()).single().songs[0].title)
    }
    @Test fun songTablesAreRead() {
        val e = came("Road_trip.csv", "\uFEFF\"Track URI\",\"Track Name\",\"Artist Name(s)\"\r\n\"spotify:track:1c8gk2PeTE04A1pIDH9YMk\",\"Hello, \"\"you\"\"\",\"A;B\"\r\n").single()
        assertEquals("Road trip", e.name); assertEquals("Hello, \"you\"", e.songs[0].title); assertEquals("A, B", e.songs[0].artist)
        val y = came("music-library-songs.csv", "Video ID,Song Title,Album Title,Artist Name 1\njR3rWCBeO6M,Radhimaa,Think Indie,Sai Abhyankkar\n").single(); assertEquals("jR3rWCBeO6M", y.songs[0].id); assertEquals("Sai Abhyankkar", y.songs[0].artist); assertEquals("YouTube Music", y.platform)
        val ids = came("Liked music-videos.csv", "Video ID,Playlist Video Creation Timestamp\njR3rWCBeO6M,2026-01-01\n").single(); assertEquals(listOf("jR3rWCBeO6M"), ids.ids); assertEquals("Liked music", ids.name)
        assertTrue(came("notes.csv", "a,b\n1,2").isEmpty()); assertTrue(came("x.json", "{").isEmpty())
    }
    @Test fun applesOwnFileBringsTheLibraryAndItsPlaylists() {
        fun zip(vararg f: Pair<String, ByteArray>) = java.io.ByteArrayOutputStream().also { o -> java.util.zip.ZipOutputStream(o).use { z -> f.forEach { (n, b) -> z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(b) } } }.toByteArray()
        val tracks = """[{"Title":"Darkside","Artist":"Alan Walker","Track Identifier":11},{"Title":"Faded","Artist":"Alan Walker","Track Identifier":12}]""".toByteArray(); val lists = """[{"Title":"Gym","Playlist Item Identifiers":[12,99]},{"Title":"Empty","Playlist Item Identifiers":[]}]""".toByteArray()
        val all = zip("a/Apple Music Library Playlists.json.zip" to zip("p.json" to lists), "a/Apple Music Library Tracks.json.zip" to zip("t.json" to tracks), "a/Likes and Dislikes.csv" to "Preference,Item Description\nLIKE,Adele - Hello\nDISLIKE,X - Y\n".toByteArray())
        val got = com.abhi.musicapp.online.BringMusic.read("Apple_Media_Services.zip", all.inputStream()).associate { it.name to it.songs.map { t -> t.title } }
        assertEquals(mapOf("Liked songs" to listOf("Hello"), "Library songs" to listOf("Darkside", "Faded"), "Gym" to listOf("Faded")), got)
    }
    @Test fun onlySongsThatWerentThereCountAsNew() {
        fun l(vararg n: Int) = com.abhi.musicapp.online.SyncedPlaylist("https://open.spotify.com/playlist/x", "Spotify", "P", 0L, n.map { OnlineTracks.get(yt(it).id)!! })
        assertEquals(1, com.abhi.musicapp.online.SyncedPlaylists.added(l(1, 2), l(3, 1))); assertEquals(0, com.abhi.musicapp.online.SyncedPlaylists.added(l(1, 2), l(2)))
        assertEquals("just now", ago(0, 60_000)); assertEquals("5 min ago", ago(0, 300_000)); assertEquals("3 h ago", ago(0, 3 * 3600_000L + 9)); assertEquals("2 days ago", ago(0, 50 * 3600_000L))
    }
    @Test fun theBackgroundSyncIsPlannedOnlyWhileThereIsSomethingToSync() {
        val js = ctx.getSystemService(android.content.Context.JOB_SCHEDULER_SERVICE) as android.app.job.JobScheduler; val p = com.abhi.musicapp.online.SyncedPlaylists
        com.abhi.musicapp.online.SyncJob.plan(ctx); assertTrue(js.allPendingJobs.isEmpty())
        p.keep(ctx, com.abhi.musicapp.online.SyncedPlaylist("https://open.spotify.com/playlist/x", "Spotify", "P", System.currentTimeMillis(), listOf(OnlineTracks.get(yt(1).id)!!))); com.abhi.musicapp.online.SyncJob.plan(ctx); assertEquals(1, js.allPendingJobs.size)
        p.remove(ctx, "https://open.spotify.com/playlist/x"); com.abhi.musicapp.online.SyncJob.plan(ctx); assertTrue(js.allPendingJobs.isEmpty())
    }
    @Test fun aNewVersionSaysWhatIsNewAndIsAnnouncedOnce() {
        val a = com.abhi.musicapp.update.latestRelease("""[{"tag_name":"cand-0.1.9","body":"Old","assets":[{"name":"x-debug.apk","browser_download_url":"u1","size":1}]},{"tag_name":"v0.2.0","body":"- **Playlists** sync\n- Lyrics\nmore words","assets":[{"name":"music-app-v0.2.0-debug.apk","browser_download_url":"u2","size":2},{"name":"SHA256SUMS.txt","browser_download_url":"u3"}]}]""")!!
        assertEquals("0.2.0", a.version); assertEquals(listOf("Playlists sync", "Lyrics"), a.notes); assertEquals("u3", a.sumsUrl)
        assertTrue("a build from a computer is offered the release", com.abhi.musicapp.update.compareVersions("0.2.0", "0.2.0-dev") > 0); assertTrue(com.abhi.musicapp.update.compareVersions("0.1.9-test.1", "0.2.0-dev") < 0)
        ctx.getSharedPreferences("music_app_prefs", 0).edit().remove("update_told").commit(); assertTrue(com.abhi.musicapp.update.UpdateJob.tell(ctx, a)); assertFalse(com.abhi.musicapp.update.UpdateJob.tell(ctx, a))
        show { UpdateCard(fixture = a) }; rule.onNodeWithText("Download").assertExists(); rule.onNodeWithText("Playlists sync").assertExists()
    }
    @Test fun severalLinksAtOnceEachOnce() {
        val l = com.abhi.musicapp.online.BringMusic.links("Listen: https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc, https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M\nhttps://music.youtube.com/playlist?list=PL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq https://example.com/x")
        assertEquals(2, l.size)
        com.abhi.musicapp.online.SyncedPlaylists.keep(ctx, com.abhi.musicapp.online.SyncedPlaylist("file:Spotify/Liked songs", "Spotify", "Liked songs", 0L, listOf(OnlineTracks.get(yt(1).id)!!)))
        kotlinx.coroutines.runBlocking { com.abhi.musicapp.online.SyncedPlaylists.refreshStale(ctx).let { assertEquals("a file has nothing to refresh from", 0, it.songs) } }; assertEquals("Liked songs", com.abhi.musicapp.online.SyncedPlaylists.load(ctx).single { it.link.startsWith("file:") }.title); com.abhi.musicapp.online.SyncedPlaylists.remove(ctx, "file:Spotify/Liked songs")
    }

    @Test fun namesAreShownWithoutWhatVideosAdd() {
        assertEquals("Ishq Bulaava", neat("Ishq Bulaava Full Song | Hasee Toh Phasee | Parineeti")); assertEquals("SaiAbhyankkar - Radhimaa", neat("@SaiAbhyankkar - Radhimaa (Music Video) | Bhagyashri Borse"))
        assertEquals("गुलाबी नगर", neat("#Video | गुलाबी नगर | #Raushan Rohi")); assertEquals("Feels (feat. Pharrell)", neat("Feels (feat. Pharrell)")); assertEquals("Video", neat("Video")); assertEquals("Video Games", neat("Video Games")); assertEquals("", neat(""))
    }
    @Test fun theBeatsHaveAButton() { player(video = false); rule.onNodeWithTag("dial").assertDoesNotExist(); rule.onNodeWithTag("beatsButton").performClick(); rule.waitForIdle(); rule.onNodeWithTag("dial").assertExists() }

    @Test fun waveShowsLoudAndQuiet() {
        val n = com.abhi.musicapp.playback.Waveforms.BARS; val w = com.abhi.musicapp.playback.Waveforms.shape(DoubleArray(n) { if (it in 100..139) 90.0 else 1.0 }, IntArray(n) { 100 })!!
        assertTrue(w[120] > 0.9f); assertTrue(w[10] < 0.2f); assertTrue(w.all { it in 0f..1f }); assertNull("silence", com.abhi.musicapp.playback.Waveforms.shape(DoubleArray(n), IntArray(n) { 5 }))
        assertTrue(com.abhi.musicapp.playback.Waveforms.drawn(-5).contentEquals(com.abhi.musicapp.playback.Waveforms.drawn(-5))); assertFalse(com.abhi.musicapp.playback.Waveforms.drawn(-5).contentEquals(com.abhi.musicapp.playback.Waveforms.drawn(-6)))
    }

    @Test fun recentSearchesGoOneByOneAndThenTheirHeadingToo() {
        HomeMode.set(ctx, true); SearchHistoryClear(); com.abhi.musicapp.ui.screens.SearchHistory.add(ctx, "one"); com.abhi.musicapp.ui.screens.SearchHistory.add(ctx, "two"); Mine.setStart(ctx, Mine.Tab.FIND); show { QuietShell {} }
        rule.onNodeWithTag("recent").assertExists(); rule.onNodeWithContentDescription("Forget one").performClick(); rule.waitForIdle(); rule.onNodeWithText("one").assertDoesNotExist(); rule.onNodeWithText("two").assertExists()
        rule.onNodeWithContentDescription("Forget two").performClick(); rule.waitForIdle(); rule.onNodeWithTag("recent").assertDoesNotExist(); rule.onNodeWithText("Yours").assertExists()
    }

    @Test fun aSmallVideoShowsOnlyThePictureAndATapOpensThePlayer() {
        var opened = 0; show { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(200.dp)) { NowPage(true, {}, {}, {}, {}, NowFixture(listOf(yt(1), yt(2)), video = true), mini = { opened++ }) } }
        rule.onNodeWithTag("controls").assertDoesNotExist(); rule.onNodeWithTag("queue").assertDoesNotExist(); rule.onNodeWithTag("videoSwitch").assertDoesNotExist()
        rule.onNodeWithTag("youtubePlayer", useUnmergedTree = true).assertIsDisplayed(); rule.onNodeWithTag("stage").performClick(); rule.waitForIdle(); assertEquals(1, opened)
    }

    @Test fun aVideoGoesOnInTheBarOnTheOtherPages() {
        Session.play(listOf(yt(1)), 0); Mine.setStart(ctx, Mine.Tab.MINE); Quiet.resetForTest(); show { QuietShell {} }; rule.waitForIdle()
        rule.runOnIdle { (Session.control as com.abhi.musicapp.ui.screens.VideoControl).playing = true }; rule.waitForIdle(); rule.onNodeWithTag("docked").assertExists(); rule.onNodeWithTag("strip").assertExists()
    }

    @Test fun downloadStandsBesideTheHeartOnlyWhereItIsAllowed() {
        val free = com.abhi.musicapp.online.OnlineTrack(com.abhi.musicapp.online.OnlineSource.AUDIUS, "free1", "Free song", "Someone", 200, "https://example.com/s", downloadUrl = "https://example.com/d"); OnlineTracks.remember(listOf(free))
        show { NowPage(true, {}, {}, {}, {}, NowFixture(listOf(free.toSong()))) }; rule.onNodeWithTag("keep").assertExists(); rule.onNodeWithContentDescription("Download").assertExists()
    }
    @Test fun aYouTubeSongHasNoDownloadOnThePlayer() { player(); rule.onNodeWithTag("keep").assertDoesNotExist() }

    private lateinit var keys: androidx.activity.OnBackPressedDispatcher
    private fun back() { rule.runOnIdle { keys.onBackPressed() }; rule.waitForIdle() }
    @Test fun backLeavesThePlayerForThePageItWasOpenedFrom() {
        Mine.setStart(ctx, Mine.Tab.NOW); Quiet.resetForTest(); show { keys = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher; QuietShell {} }; rule.onNodeWithTag("tab_home").assertIsSelected(); rule.onNodeWithTag("nothingYet").assertExists()
        rule.runOnIdle { Quiet.play(listOf(yt(1), yt(2))) }; rule.waitForIdle(); rule.onNodeWithTag("controls").assertExists(); rule.onNodeWithTag("tab_home").assertDoesNotExist()
        back(); rule.onNodeWithTag("nothingYet").assertExists(); rule.onNodeWithTag("strip").assertExists(); assertFalse("home is the last page", keys.hasEnabledCallbacks())
        rule.onNodeWithTag("strip").performClick(); rule.waitForIdle(); rule.onNodeWithTag("controls").assertExists()
        rule.runOnIdle { Quiet.open(Place.Saved) }; rule.waitForIdle(); rule.onNodeWithTag("controls").assertDoesNotExist(); back(); rule.onNodeWithTag("controls").assertExists(); back(); rule.onNodeWithTag("nothingYet").assertExists()
    }

    @Test fun aSongYouHaveIsPlayedFromThePhone() {
        val mine = Song(77L, "Alan Walker - Darkside (Official Video)", "Alan Walker", 211_000L, android.net.Uri.parse("content://x/77")); Library.setForTest(listOf(mine))
        fun online(t: String, a: String, s: Int) = com.abhi.musicapp.online.OnlineTrack(com.abhi.musicapp.online.OnlineSource.YOUTUBE, "it:$t$a", t, a, s, "").also { OnlineTracks.remember(listOf(it)) }.toSong()
        try { assertEquals(77L, Library.owned(online("Darkside (feat. Au/Ra)", "Alan Walker, Au/Ra", 212))?.id); assertNull(Library.owned(online("Darkside", "Neoni", 200))); assertNull(Library.owned(online("Darkside", "Alan Walker", 400))); assertNull(Library.owned(online("Faded", "Alan Walker", 212))); assertNull(Library.owned(mine)) }
        finally { Library.setForTest(null) }
    }

    @Test fun aDownloadKnowsWhatIsAlreadyHere() {
        fun p(id: Long, t: String, a: String, s: Int) = Song(id, t, a, s * 1000L, android.net.Uri.EMPTY)
        fun r(id: String, t: String, a: String, s: Int = 0) = com.abhi.musicapp.download.RemoteTrack(id, t, a, s, "")
        val done = com.abhi.musicapp.download.DownloadJob("vid1", "", "x", "", "", com.abhi.musicapp.download.DownloadJob.Status.DONE, mediaId = 3L); val gone = done.copy(trackId = "vid2", mediaId = 99L)
        val here = com.abhi.musicapp.download.OnPhone(listOf(p(1, "Alan Walker - Darkside (Official Video)", "Alan Walker", 211), p(2, "Tum Hi Ho", "Arijit Singh", 262), p(3, "Renamed by me", "", 100), p(4, "Intro", "<unknown>", 60)), listOf(done, gone))
        assertEquals(1L, here.of(r("a", "Darkside", "Alan Walker, Au/Ra", 212))?.id); assertEquals(1L, here.of(r("b", "Alan Walker - Darkside (Official Video)", "AlanWalkerVEVO"))?.id); assertEquals(2L, here.of(r("c", "Tum Hi Ho (From Aashiqui 2)", "Mithoon, Arijit Singh", 262))?.id)
        assertEquals("the same video, whatever it is called now", 3L, here.of(r("vid1", "Something", "Else"))?.id); assertNull("its file was deleted", here.of(r("vid2", "Something", "Else")))
        assertNull("another singer", here.of(r("d", "Darkside", "Neoni", 211))); assertNull("a long remix", here.of(r("e", "Darkside", "Alan Walker", 400))); assertNull("a common name", here.of(r("f", "Intro", "The xx", 128)))
    }

    @Test fun copiesAreSkippedOrDownloadedAnyway() {
        show { com.abhi.musicapp.ui.screens.DownloadsScreen(onBack = {}, fixture = com.abhi.musicapp.ui.screens.DlFixture.Copies) }
        rule.onNodeWithText("2 already on your phone").assertExists(); rule.onNodeWithTag("copies_Skip").assertIsSelected(); rule.onNodeWithText("Download 2 songs").assertExists()
        rule.onNodeWithTag("copies_Download anyway").performClick(); rule.waitForIdle(); rule.onNodeWithText("Download 4 songs").assertExists()
    }

    @Test fun videoCanBeTurnedOff() {
        assertTrue(Mine.video(ctx)); show { NowPage(true, {}, {}, {}, {}, NowFixture(listOf(Song(-9L, "T", "A", 200_000L, android.net.Uri.EMPTY)), video = true, line = "La la")) }
        rule.onNodeWithText("La la", useUnmergedTree = true).assertExists(); rule.onNodeWithTag("videoSwitch").performClick(); rule.waitForIdle(); assertFalse(Mine.video(ctx)); Mine.setVideo(ctx, true)
    }

    // ---- headphones ----
    private fun e(n: String) = com.abhi.musicapp.playback.HeadphoneProfiles.Entry(n, "x/$n", "m")
    @Test fun headsetNamesFindTheirModelAndDoubtfulOnesDont() {
        val all = listOf("Sony WH-1000XM4", "JBL Tune 510BT", "Apple AirPods Pro", "Apple AirPods Pro 2 (ANC mode)", "Apple AirPods Pro2", "OnePlus Buds", "OnePlus Buds 3", "Samsung Galaxy Buds2 Pro (ANC mode)", "Samsung Galaxy Buds2 Pro", "Samsung Galaxy Buds2", "Focal Clear", "AKG K7", "Nothing Ear (2)", "Nothing Ear (1)").map { e(it) }
        fun m(d: String) = com.abhi.musicapp.playback.HeadphoneSound.match(d, all)?.name
        assertEquals("Sony WH-1000XM4", m("WH-1000XM4")); assertEquals("Sony WH-1000XM4", m("LE_WH-1000XM4")); assertEquals("JBL Tune 510BT", m("JBL TUNE510BT")); assertEquals("Apple AirPods Pro", m("Abhi's AirPods Pro"))
        assertEquals("OnePlus Buds 3", m("OnePlus Buds 3")); assertEquals("OnePlus Buds", m("OnePlus Buds")); assertEquals("Samsung Galaxy Buds2 Pro", m("Galaxy Buds2 Pro (1A2B)")); assertNull(m("OnePlus Buds 4")); assertNull(m("OnePlus Buds Z2")); assertEquals("Nothing Ear (2)", m("Nothing Ear (2)")); assertNull(m("Nothing Ear (3)")); assertEquals("Samsung Galaxy Buds2", m("Galaxy Buds2 (9F0C)"))
        assertNull(m("realme Buds Air 5")); assertNull(m("Headset")); assertNull(m("BT")); assertNull(m("Clear sound box"))
    }

    @Test fun everyHeadsetKeepsItsOwnSoundAndTheSpeakerIsLeftAlone() {
        val h = com.abhi.musicapp.playback.HeadphoneSound; val sp = com.abhi.musicapp.playback.SoundProcessor; ctx.getSharedPreferences("headphones", 0).edit().clear().putString("model|bluetooth:a", "").commit()
        try {
            h.use(ctx, "wired:wired", "Wired"); assertNotNull(sp.profile); assertEquals("rich", h.word(h.now.value)); h.setStyle(ctx, com.abhi.musicapp.playback.HeadphoneSound.Style.TRUE); assertNull(sp.profile); h.setWide(ctx, true); assertTrue(sp.crossfeed)
            h.use(ctx, "bluetooth:a", "A"); assertNotNull(sp.profile); assertFalse(sp.crossfeed); h.setOn(ctx, false); assertNull(sp.profile); assertEquals("off", h.word(h.now.value))
            h.use(ctx, null, ""); assertNull(sp.profile); assertFalse(sp.crossfeed)
            h.use(ctx, "wired:wired", "Wired"); assertTrue(sp.crossfeed); assertEquals(com.abhi.musicapp.playback.HeadphoneSound.Style.TRUE, h.now.value.style)
        } finally { h.resetForTest() }
    }

    /** Level (dB) of left and right after the tuning, for a tone of [hz] at [amp] on the left and, when [both], on the right. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun hear(hz: Double, amp: Double = 0.2, both: Boolean = true): Pair<Double, Double> {
        val p = com.abhi.musicapp.playback.SoundProcessor(); p.configure(androidx.media3.common.audio.AudioProcessor.AudioFormat(44_100, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)); p.flush(); var k = 0; var l = 0.0; var r = 0.0
        repeat(20) { l = 0.0; r = 0.0; val b = java.nio.ByteBuffer.allocateDirect(4410 * 4).order(java.nio.ByteOrder.nativeOrder())
            repeat(4410) { val v = (amp * 32767 * kotlin.math.sin(2 * Math.PI * hz * k++ / 44_100)).toInt().toShort(); b.putShort(v); b.putShort(if (both) v else 0) }
            b.flip(); p.queueInput(b); val o = p.output; repeat(4410) { val a = o.short / 32768.0; val c = o.short / 32768.0; l += a * a; r += c * c } }
        return 10 * kotlin.math.log10(l / 4410 + 1e-12) to 10 * kotlin.math.log10(r / 4410 + 1e-12)
    }
    @Test fun tuningDoesWhatItSaysAndNeverDistorts() {
        val sp = com.abhi.musicapp.playback.SoundProcessor; val st = com.abhi.musicapp.playback.HeadphoneSound.Style.RICH
        try {
            val bass0 = hear(50.0).first; val mid0 = hear(1_000.0).first; sp.profile = com.abhi.musicapp.playback.HeadphoneSound.combine(null, st)
            val bass = hear(50.0).first - bass0; val mid = hear(1_000.0).first - mid0; assertTrue("bass rises over the middle: ${bass - mid}", bass - mid in 2.5..5.0)
            assertTrue("full scale stays under the ceiling", hear(50.0, 0.99).first <= 20 * kotlin.math.log10(0.98 / kotlin.math.sqrt(2.0)) + 0.1)
            sp.profile = null; sp.crossfeed = true; val (l, r) = hear(300.0, both = false); assertTrue("the other ear hears it softer: ${l - r}", l - r in 7.0..14.0); assertTrue("less treble crosses", hear(6_000.0, both = false).let { it.first - it.second } > l - r + 6)
            sp.crossfeed = false; assertTrue(hear(300.0, both = false).second < -100)
        } finally { sp.profile = null; sp.crossfeed = false }
    }

    /** The last real release, fetched and checked by the app's own updater. Only with LIVE=1. */
    @Test fun liveUpdate() {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1"); val u = com.abhi.musicapp.update.AppUpdater
        val a = com.abhi.musicapp.update.latestRelease(java.net.URL("https://api.github.com/repos/abhig1599/music-app/releases?per_page=10").readText())!!; println("LIVE newest on GitHub ${a.version}, sums ${a.sumsUrl != null}, newer than this build: ${u.newer()?.version}")
        u.offerForTest(a); u.download(ctx); val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end && (u.state.value is com.abhi.musicapp.update.AppUpdater.State.Downloading || u.state.value === a)) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(50) }
        val r = u.state.value; println("LIVE result ${r::class.simpleName} ${(r as? com.abhi.musicapp.update.AppUpdater.State.Ready)?.file?.length()} of ${a.bytes}"); assertTrue(r is com.abhi.musicapp.update.AppUpdater.State.Ready)
    }

    /** New songs on the three services come in by themselves. Only with LIVE=1. */
    @Test fun liveSync() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1"); val p = com.abhi.musicapp.online.SyncedPlaylists
        for (u in listOf("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", "https://music.youtube.com/playlist?list=PL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kM", "https://music.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", "https://music.apple.com/in/playlist/todays-hits/pl.f4d106fed2bd41149aaacabb233eb5eb")) {
            val t0 = System.currentTimeMillis(); val full = p.sync(ctx, u); val ms = System.currentTimeMillis() - t0
            p.keep(ctx, full.copy(updatedAt = 0L, tracks = full.tracks.drop(2))); val n = p.refreshStale(ctx); println("LIVE ${full.platform} | ${full.title} | ${full.tracks.size} songs in $ms ms | came in: ${n.songs}"); assertEquals(2, n.songs); assertEquals(full.tracks.size, p.load(ctx).first { it.link == full.link }.tracks.size)
        }
    }

    /** How many chart songs have lyrics. Only with LIVE=1. */
    @Test fun liveLyrics() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1"); val l = com.abhi.musicapp.library.OnlineLyrics
        val p = com.abhi.musicapp.online.YouTubeData.playlist("PL4fGSI1pDJn40WjZ6utkIuj2rNg-7iGsq").first.tracks.take(24)
        val got = kotlinx.coroutines.coroutineScope { p.chunked(2).flatMap { c -> c.map { t -> async(kotlinx.coroutines.Dispatchers.IO) { runCatching { l.find(ctx, -1L, t.title, t.artist, t.durationSec * 1000L) }.getOrElse { println("LIVE error ${it.message} | ${t.title.take(30)}"); null } } }.map { it.await() } } }
        p.zip(got).forEach { (t, w) -> println("LIVE ${if (w == null) "none " else if (w.startsWith("[")) "timed" else "words"} | ${t.title} | ${t.artist} | ${t.durationSec}") }; println("LIVE found ${got.count { it != null }} of ${got.size}")
    }

    /** The real list of models. Only with LIVE=1. */
    @Test fun liveHeadphones() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1"); val all = com.abhi.musicapp.playback.HeadphoneProfiles.index(ctx)
        for (d in listOf("WH-1000XM4", "WH-CH520", "JBL TUNE510BT", "Abhi's AirPods Pro", "OnePlus Buds Z2", "Galaxy Buds2 Pro (1A2B)", "realme Buds Air 5", "realme Buds Wireless 3", "boAt Airdopes 141", "Rockerz 255 Pro+", "Nothing Ear (2)", "CMF Buds Pro", "Redmi Buds 4 Active", "USB-Audio", "moto buds", "Car Stereo", "Echo Dot")) println("LIVE $d -> ${com.abhi.musicapp.playback.HeadphoneSound.match(d, all)?.name}")
        assertNotNull(com.abhi.musicapp.playback.HeadphoneProfiles.fetch(com.abhi.musicapp.playback.HeadphoneSound.match("WH-1000XM4", all)!!))
    }

    /** Asks the real services. Only with LIVE=1. */
    @Test fun liveCatalogue() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1")
        val a = Catalogue.artists("arijit singh", "in", 3).first(); val (songs, albums) = Catalogue.artist(a.id, "in"); println("LIVE ${a.name}: ${songs.size} songs, ${albums.size} albums, newest ${albums.first().title} ${albums.first().date}"); assertTrue(songs.size > 10 && albums.size > 5)
        val al = Catalogue.albums("think indie sai abhyankkar", "in").first(); println("LIVE album ${al.title}: ${Catalogue.album(al.id, "in").map { it.title }.take(4)}")
        Mine.follow(ctx, a.id, a.name, true); val n = Catalogue.news(ctx, "in"); println("LIVE news ${n.size}: ${n.take(3).map { it.title + " " + it.date }}"); Mine.follow(ctx, a.id, a.name, false)
    }
}
