package com.abhi.musicapp

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.abhi.musicapp.ui.FitDesignWidth
import com.abhi.musicapp.ui.theme.MusicAppTheme
import com.abhi.musicapp.ui.theme.ThemeState
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The main screens rendered on a spread of real phone shapes (screen size and density), with large text and in both
 * themes, to catch clipping, overlap and cramped layouts. Test renders with fixture data, not phone screenshots.
 * Output: build/outputs/roborazzi/device_<phone>_<screen>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], instrumentedPackages = ["androidx.loader.content"])
class DeviceMatrixShotTest(private val phone: String, private val qualifiers: String, private val fontScale: Float, private val dark: Boolean) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun phones() = listOf(
            arrayOf("small_320", "w320dp-h640dp-hdpi", 1f, false),        // compact budget phone (Galaxy A0x, Moto E)
            arrayOf("android_360", "w360dp-h800dp-xhdpi", 1f, true),       // the most common Android width
            arrayOf("samsung_384", "w384dp-h832dp-xxhdpi", 1f, false),     // Galaxy S2x
            arrayOf("pixel_412", "w412dp-h915dp-xxhdpi", 1f, true),        // Pixel 7/8/9
            arrayOf("big_480", "w480dp-h1040dp-xxhdpi", 1f, false),        // large phone / foldable cover
            arrayOf("fold_673", "w673dp-h841dp-xxhdpi", 1f, true),         // foldable opened (app stays portrait)
            arrayOf("bigtext_360", "w360dp-h800dp-xhdpi", 1.3f, false),    // 360dp with large text
        )
    }

    @get:Rule val rule = createComposeRule()

    @After fun resetTheme() { ThemeState.mode.value = ThemeState.Mode.LIGHT }

    private val track = com.abhi.musicapp.playback.PlayerUiState(
        title = "Tera Naam Japdi Phiran - Full Song", isPlaying = true, positionMs = 61_000L, durationMs = 190_000L, hasTrack = true)

    private fun shot(screen: String, tallerBy: Int = 0, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (tallerBy == 0) qualifiers else qualifiers.replace(Regex("""-h(\d+)dp""")) { "-h${it.groupValues[1].toInt() + tallerBy}dp" })
        RuntimeEnvironment.setFontScale(fontScale)
        ThemeState.mode.value = if (dark) ThemeState.Mode.DARK else ThemeState.Mode.LIGHT
        rule.setContent {
            FitDesignWidth { MusicAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }
        }
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
        rule.captureShot("build/outputs/roborazzi/device_${phone}_$screen.png")
    }

    @Test fun home() = shot("home") { com.abhi.musicapp.ui.screens.HomeScreen({}, {}, {}, {}, {}, {}, fixture = track) }
    @Test fun player() = shot("player") { com.abhi.musicapp.ui.screens.PlayerScreen(onBack = {}, fixture = track) }
    @Test fun downloads() = shot("downloads") { com.abhi.musicapp.ui.screens.DownloadsScreen(onBack = {}, fixture = com.abhi.musicapp.ui.screens.DlFixture.Songs) }
    @Test fun search() = shot("search") { com.abhi.musicapp.ui.screens.SearchScreen(onBack = {}, fixture = com.abhi.musicapp.ui.screens.SearchFixture.Recommendations) }
    @Test fun settings() = shot("settings", tallerBy = 600) { com.abhi.musicapp.ui.screens.SettingsScreen(onBack = {}, fixture = true) }
    @Test fun onboarding() = shot("onboarding") { com.abhi.musicapp.ui.screens.OnboardingScreen(onDone = {}, initialStep = 2) }

    private fun t(i: Int, title: String, artist: String, dl: Boolean) = com.abhi.musicapp.online.OnlineTrack(com.abhi.musicapp.online.OnlineSource.AUDIUS, "k$i", title, artist, 60 + i * 67, "https://x.test/$i", downloadUrl = if (dl) "https://x.test/d" else null)
    private val online = listOf(t(1, "Trap Jumpin", "Wreck", true), t(2, "Hop in my whip, a melodic trap beat with a very long name", "An artist with quite a long name too", true), t(3, "Fly", "Ljazz Beats", false), t(4, "Night drive", "Mori", true), t(60, "Two hour mix", "DJ Long", false))
    private val album = com.abhi.musicapp.online.OnlineCollection(com.abhi.musicapp.online.OnlineSource.ARCHIVE, "a", "Curses From Past Times (LP)", "ProleteR", null, "CC BY-NC-ND 3.0")
    private val today = java.time.LocalDate.of(2026, 12, 23)
    private val listens = (0 until 40).map { com.abhi.musicapp.library.ListenLog.Listen(today.minusDays((it * it % 23).toLong()).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
        (it % 7).toLong(), listOf("Tera Naam Japdi Phiran", "Earrings", "Hello", "Fly", "Night drive", "Two", "Blue")[it % 7], listOf("Arijit Singh", "Malcolm Todd", "Adele")[it % 3], 150_000L + it * 9_000) }

    private val top = listOf("Ashke" to "Karan Aujla & MXRCI", "Radhimaa (feat. Sai Smriti) [From \"Think Indie\"]" to "Sai Abhyankkar, Nargis Teji, Asma Teji & Vivek", "SWIM" to "BTS", "Raindance" to "Dave & Tems", "Dilruba Dilnasheen" to "Rito Riba")
        .mapIndexed { i, (n, a) -> com.abhi.musicapp.online.OnlineTrack(com.abhi.musicapp.online.OnlineSource.YOUTUBE, "it:$i", n, a, 180 + i * 17, "https://x.test/p") }
    @Test fun lifted() = shot("lifted") { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
        com.abhi.musicapp.ui.components.NowPlayingBar("BANNI", "try", "00:01", false, 0.02f, {}, {}, onCancel = {}, liftedPreview = true) } } }
    @Test fun sound() = shot("sound") { com.abhi.musicapp.ui.screens.SoundScreen({}, {}, {}) }
    @Test fun headphones() = shot("headphones") { com.abhi.musicapp.ui.quiet.HeadphonesPage({}, com.abhi.musicapp.playback.HeadphoneSound.Now("bluetooth:jbl", "JBL TUNE510BT", "JBL Tune 510BT")) }
    @Test fun headphonesNone() = shot("headphones_none") { com.abhi.musicapp.ui.quiet.HeadphonesPage({}, com.abhi.musicapp.playback.HeadphoneSound.Now()) }
    @Test fun listening() = shot("listening", tallerBy = 300) { com.abhi.musicapp.ui.screens.ListeningScreen({}, listens, today) }
    @Test fun server() = shot("server") { com.abhi.musicapp.ui.screens.HomeServerScreen({}, {}) }
    @Test fun backup() = shot("backup") { com.abhi.musicapp.ui.screens.BackupScreen({}) }
    @Test fun editSong() = shot("edit") { com.abhi.musicapp.ui.screens.EditSongForm(com.abhi.musicapp.library.Song(1, "Earrings", "Malcolm Todd", 1000, android.net.Uri.parse("content://media/external/audio/media/1"), album = "Sweet Boy")) {} }
    @Test fun cards() { if (phone != "pixel_412") return
        fun save(b: android.graphics.Bitmap, n: String) = java.io.File("build/outputs/roborazzi/$n.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        save(com.abhi.musicapp.ui.ShareCards.lyrics(listOf("First line somebody picked", "A second one that is rather longer than the first", "And a third"), "Earrings", "Malcolm Todd", android.graphics.Bitmap.createBitmap(80, 80, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF8899AA.toInt()) }), "card_lyrics")
        save(com.abhi.musicapp.ui.ShareCards.recap("My month in music", com.abhi.musicapp.library.ListenLog.stats(listens, com.abhi.musicapp.library.ListenLog.Range.MONTH, today)), "card_recap")
        val v = com.abhi.musicapp.widget.PlayerWidget.views(RuntimeEnvironment.getApplication(), "Tera Naam Japdi Phiran", "Arijit Singh", true).apply(RuntimeEnvironment.getApplication(), android.widget.FrameLayout(RuntimeEnvironment.getApplication()))
        val d = RuntimeEnvironment.getApplication().resources.displayMetrics.density; val w = (330 * d).toInt(); val h = (76 * d).toInt()
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
        save(android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }, "card_widget") }

    // ---- the four places ----
    private fun songs(): List<com.abhi.musicapp.library.Song> { com.abhi.musicapp.online.OnlineTracks.remember(top + online)
        val phone = listOf("Night drive" to "Mori", "Earrings" to "Malcolm Todd", "crab" to "", "VOGUE (feat. Tame Impala & FKA Twigs) with a long name" to "Someone", "BANNI" to "Aneesh Poojari").mapIndexed { i, (n, a) -> com.abhi.musicapp.library.Song(i + 1L, n, a, 180_000L + i * 20_000, android.net.Uri.parse("content://media/$i"), "Music/Phone", album = if (i < 2) "First album" else "", track = i) }
        return listOf(phone[0], top[1].toSong(), phone[1], top[0].toSong(), online[0].toSong(), phone[2], phone[3], phone[4]) }
    private fun page(tab: com.abhi.musicapp.library.Mine.Tab, before: () -> Unit = {}): @androidx.compose.runtime.Composable () -> Unit = {
        androidx.compose.runtime.remember { com.abhi.musicapp.ui.quiet.Quiet.resetForTest(); com.abhi.musicapp.ui.quiet.Library.setForTest(songs()); before(); 0 }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val tools = com.abhi.musicapp.ui.quiet.rememberTools({}, {})
        when (tab) { com.abhi.musicapp.library.Mine.Tab.FIND -> com.abhi.musicapp.ui.quiet.FindPage(2L, tools, {}, {}, com.abhi.musicapp.ui.quiet.Answers(top.map { it.toSong() }, listOf(com.abhi.musicapp.online.ArtistHit("1", "Sai Abhyankkar", "Tamil")), listOf(com.abhi.musicapp.online.AlbumHit("1", "Think Indie", "Sai Abhyankkar", "2026-08-24", 6, null))))
            com.abhi.musicapp.library.Mine.Tab.MINE -> com.abhi.musicapp.ui.quiet.MinePage(2L, 0) {}
            com.abhi.musicapp.library.Mine.Tab.MORE -> com.abhi.musicapp.ui.quiet.MorePage(tools)
            else -> com.abhi.musicapp.ui.quiet.NothingYet() }
        ctx.hashCode()
    }
    private fun now(f: com.abhi.musicapp.ui.quiet.NowFixture): @androidx.compose.runtime.Composable () -> Unit = { com.abhi.musicapp.ui.quiet.NowPage(true, {}, {}, {}, {}, f) }
    @Test fun qNow() = shot("q_now", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 1, video = true, line = "The line being sung right now")))
    @Test fun qBar() = shot("q_bar") { androidx.compose.runtime.remember { com.abhi.musicapp.ui.quiet.Quiet.resetForTest(); com.abhi.musicapp.library.Mine.setStart(RuntimeEnvironment.getApplication(), com.abhi.musicapp.library.Mine.Tab.NOW); com.abhi.musicapp.ui.quiet.Library.setForTest(songs()); com.abhi.musicapp.playback.Session.play(listOf(top[1].toSong(), top[0].toSong()), 0) }; com.abhi.musicapp.ui.quiet.QuietShell {} }
    @Test fun qCopies() = shot("q_copies") { com.abhi.musicapp.ui.screens.DownloadsScreen(onBack = {}, fixture = com.abhi.musicapp.ui.screens.DlFixture.Copies) }
    @Test fun qUpdate() = shot("q_update") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().padding(22.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        val a = com.abhi.musicapp.update.AppUpdater.State.Available("0.2.0", "", null, 1L, listOf("Playlists sync by themselves", "Lyrics on the picture", "Better headphone sound"))
        com.abhi.musicapp.ui.quiet.UpdateCard(fixture = a); com.abhi.musicapp.ui.quiet.UpdateCard(fixture = com.abhi.musicapp.update.AppUpdater.State.Downloading("0.2.0", 0.4f)); com.abhi.musicapp.ui.quiet.UpdateCard(fixture = com.abhi.musicapp.update.AppUpdater.State.Ready("0.2.0", java.io.File("x"))); com.abhi.musicapp.ui.quiet.UpdateCard(fixture = com.abhi.musicapp.update.AppUpdater.State.Failed("0.2.0", "x", a)) } }
    @Test fun qFree() = shot("q_free", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs().map { it }, 4)))
    @Test fun qBring() = shot("q_bring") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().padding(top = 20.dp)) { com.abhi.musicapp.ui.quiet.BringBody {} } }
    @Test fun qMini() = shot("q_mini") { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(200.dp)) { com.abhi.musicapp.ui.quiet.NowPage(true, {}, {}, {}, {}, com.abhi.musicapp.ui.quiet.NowFixture(songs(), 1, video = true), mini = {}) } }
    @Test fun qLyricsPhone() = shot("q_lyrics_phone", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 0, face = com.abhi.musicapp.ui.quiet.Face.LYRICS)))
    @Test fun qLoading() = shot("q_loading", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 1, video = true, loading = true)))
    @Test fun qStart() = shot("q_start") { androidx.compose.runtime.remember { com.abhi.musicapp.ui.HomeMode.set(RuntimeEnvironment.getApplication(), true); com.abhi.musicapp.ui.quiet.Library.setForTest(songs()) }; com.abhi.musicapp.ui.quiet.NothingYet(songs(), java.time.LocalDateTime.of(2026, 12, 24, 20, 0)) }
    @Test fun qRing() = shot("q_ring") { androidx.compose.foundation.layout.Row { com.abhi.musicapp.ui.quiet.DownloadButton {}; com.abhi.musicapp.ui.quiet.DownloadButton(fixture = com.abhi.musicapp.download.DownloadCenter.Ring(0.6f, 1, 12, 1)) {}; com.abhi.musicapp.ui.quiet.DownloadButton(fixture = com.abhi.musicapp.download.DownloadCenter.Ring(0.3f, 7, null, 9)) {} } }
    @Test fun qDial() = shot("q_dial", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 0, face = com.abhi.musicapp.ui.quiet.Face.DIAL)))
    @Test fun qLyrics() = shot("q_lyrics", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 1, video = true, face = com.abhi.musicapp.ui.quiet.Face.LYRICS)))
    @Test fun qFolded() = shot("q_folded", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 1, folded = 1f)))
    @Test fun qFoldedVideo() = shot("q_folded_video", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), 1, folded = 1f, video = true)))
    @Test fun qEnd() = shot("q_end", content = now(com.abhi.musicapp.ui.quiet.NowFixture(songs(), done = true)))
    @Test fun qNothing() = shot("q_nothing", content = page(com.abhi.musicapp.library.Mine.Tab.NOW))
    @Test fun qFind() = shot("q_find", content = page(com.abhi.musicapp.library.Mine.Tab.FIND) { com.abhi.musicapp.ui.HomeMode.set(RuntimeEnvironment.getApplication(), true) })
    @Test fun qResults() = shot("q_results", content = page(com.abhi.musicapp.library.Mine.Tab.FIND) { com.abhi.musicapp.ui.HomeMode.set(RuntimeEnvironment.getApplication(), true); com.abhi.musicapp.ui.quiet.Quiet.query = "sl" })
    @Test fun qMine() = shot("q_mine", content = page(com.abhi.musicapp.library.Mine.Tab.MINE))
    @Test fun qPlaylists() = shot("q_playlists", content = page(com.abhi.musicapp.library.Mine.Tab.MINE) { com.abhi.musicapp.ui.quiet.Quiet.shelf = com.abhi.musicapp.ui.quiet.Shelf.PLAYLISTS })
    @Test fun qMore() = shot("q_more", content = page(com.abhi.musicapp.library.Mine.Tab.MORE))
    @Test fun qList() = shot("q_list") { com.abhi.musicapp.ui.quiet.ListPage(com.abhi.musicapp.ui.quiet.Place.Fixed("Top 100 India", songs()), 2L, {}, {}) }
    @Test fun qArtist() = shot("q_artist") { com.abhi.musicapp.ui.quiet.ListPage(com.abhi.musicapp.ui.quiet.Place.Fixed("Sai Abhyankkar", songs().take(3), listOf(com.abhi.musicapp.online.AlbumHit("1", "Think Indie", "Sai Abhyankkar", "2026-08-24", 6, null)), "artist"), 2L, {}, {}) }
    @Test fun qShell() = shot("q_shell") { androidx.compose.runtime.remember { com.abhi.musicapp.ui.quiet.Quiet.resetForTest(); com.abhi.musicapp.ui.quiet.Library.setForTest(songs()); com.abhi.musicapp.library.Mine.setStart(RuntimeEnvironment.getApplication(), com.abhi.musicapp.library.Mine.Tab.MINE); 0 }; com.abhi.musicapp.ui.quiet.QuietShell {} }
}
