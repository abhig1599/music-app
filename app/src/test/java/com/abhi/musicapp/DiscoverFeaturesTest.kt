package com.abhi.musicapp

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.abhi.musicapp.download.DirectEngine
import com.abhi.musicapp.download.DownloadException
import com.abhi.musicapp.library.*
import com.abhi.musicapp.online.*
import com.abhi.musicapp.playback.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class DiscoverFeaturesTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private fun track(key: String = "k1", src: OnlineSource = OnlineSource.AUDIUS, dl: String? = null, url: String = "https://x.test/a") = OnlineTrack(src, key, "Song $key", "Artist", 100, url, downloadUrl = dl, pageUrl = "https://x.test/p")

    @Test fun audiusLeavesOutPaidSongsAndOffersDownloadOnlyWhenAllowed() {
        fun t(id: String, more: String) = """{"id":"$id","title":"T$id","duration":10,"user":{"name":"U"},"is_streamable":true,$more}"""
        val l = Audius.parse("""{"data":[${t("a", """"is_downloadable":true,"access":{"stream":true,"download":true}""")},${t("b", """"is_downloadable":false,"access":{"stream":true,"download":true}""")},
            ${t("c", """"is_stream_gated":true""")},${t("d", """"is_downloadable":true,"is_download_gated":true""")}]}""")
        assertEquals(listOf("a", "b", "d"), l.map { it.key })
        assertEquals(listOf(true, false, false), l.map { it.downloadUrl != null })
        assertThrows(OnlineException::class.java) { Audius.parse("<html>") }
    }

    @Test fun fileNamesReadAsTitles() {
        assertEquals("Lut Gaye (Full Song) Emraan Hashmi, Yukti", Audius.tidy("Lut_Gaye_(Full_Song)_Emraan_Hashmi,_Yukti(256k)"))
        assertEquals("a_b c", Audius.tidy("a_b c")); assertEquals("snake_case", Audius.tidy("snake_case")); assertEquals("Song", Audius.tidy("Song.mp3"))
    }

    @Test fun archiveAlbumListsEachSongOnceInOrder() {
        val album = OnlineCollection(OnlineSource.ARCHIVE, "alb", "Album", "Band", null, "CC BY 3.0")
        val l = InternetArchive.parseTracks("""{"files":[{"name":"02 b.mp3","track":"2","title":"B","length":"2:07"},{"name":"01 a.mp3","track":"1/2","length":"61.9"},{"name":"01 a_64kb.mp3","track":"1"},{"name":"c.jpg"}]}""", album)
        assertEquals(listOf("01 a", "B"), l.map { it.title }); assertEquals(listOf(61, 127), l.map { it.durationSec })
        assertEquals("https://archive.org/download/alb/01%20a.mp3", l[0].streamUrl)
        assertEquals("CC BY-NC-ND 3.0", InternetArchive.licenceName("http://creativecommons.org/licenses/by-nc-nd/3.0/"))
        assertEquals("Public domain", InternetArchive.licenceName("https://creativecommons.org/publicdomain/zero/1.0/"))
    }

    @Test fun podcastFeedReadsEpisodesEvenWhenCutShort() {
        val show = OnlineCollection(OnlineSource.PODCAST, "f", "Show", "Host", null)
        val l = Podcasts.parseFeed("""<?xml version="1.0"?><rss><channel><title>Show</title><item><title>One &amp; two</title><guid>g1</guid><itunes:duration>1:02:03</itunes:duration>
            <enclosure url="https://h.test/1.mp3" type="audio/mpeg"/></item><item><title>Video</title><enclosure url="https://h.test/v.mp4" type="video/mp4"/></item><item><title>cut""", show)
        assertEquals(1, l.size); assertEquals("One & two", l[0].title); assertEquals(3723, l[0].durationSec)
    }

    @Test fun onlineIdsAreStableNegativeAndExactInABrowser() {
        val ids = (0 until 5000).map { track("k$it").id }
        assertEquals(5000, ids.toSet().size); assertTrue(ids.all { it < -1000 && abs(it) < (1L shl 53) }); assertEquals(track("k7").id, track("k7").id)
    }

    @Test fun homeServerLoginNeverLeavesInSavedData() {
        val l = HomeServer.makeLogin("music.home:4533/", "me", "secret")
        assertEquals("http://music.home:4533", l.url); assertEquals("https://a.b", HomeServer.cleanUrl("https://a.b/rest/"))
        val t = HomeServer.parseSong(l, org.json.JSONObject("""{"id":"9","title":"S","artist":"A","duration":5}"""))!!
        assertFalse(HomeServer.address(l, "ping").contains("secret"))
        val saved = t.toJson().toString(); assertFalse(saved.contains(l.token)); assertFalse(saved.contains(l.salt))
        assertFalse(DirectEngine.entry(t)!!.url.contains(l.token))
    }

    @Test fun lastQueueComesBackWithOnlineSongs() {
        val on = track(); OnlineTracks.remember(listOf(on))
        val local = Song(5, "L", "A", 1000, android.net.Uri.parse("content://media/5"), "F", album = "Al", track = 3)
        val back = LastQueue.decode(LastQueue.encode(listOf(local, on.toSong())))
        assertEquals(listOf(local.id, on.id), back.map { it.id }); assertEquals("Al", back[0].album); assertEquals("https://x.test/a", back[1].uri.toString())
    }

    private fun serve(body: ByteArray, claimed: Int = body.size, type: String = "audio/mpeg"): Pair<java.net.ServerSocket, String> {
        val s = java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())
        kotlin.concurrent.thread(isDaemon = true) { runCatching { while (true) s.accept().use { c ->
            val r = c.getInputStream().bufferedReader(); while (!r.readLine().isNullOrEmpty()) Unit
            c.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: $claimed\r\nConnection: close\r\n\r\n".toByteArray()); write(body); flush() }
        } } }
        return s to "http://127.0.0.1:${s.localPort}/x"
    }

    @Test fun directDownloadKeepsWholeAudioFilesOnly() = runBlocking {
        val dir = File(ctx.cacheDir, "dl"); val mp3 = "ID3".toByteArray() + ByteArray(50_000) { it.toByte() }
        fun get(body: ByteArray, claimed: Int = body.size, type: String = "audio/mpeg"): Result<File> {
            val (s, url) = serve(body, claimed, type)
            return s.use { runBlocking { runCatching { DirectEngine.download(ctx, DirectEngine.entry(track(dl = url))!!, dir, false) {}.audio } } }
        }
        val ok = get(mp3).getOrThrow(); assertEquals("mp3", ok.extension); assertArrayEquals(mp3, ok.readBytes()); ok.delete()
        assertTrue(get(mp3, claimed = 90_000).exceptionOrNull() is DownloadException)
        assertTrue(get("<html>no</html>".repeat(2000).toByteArray(), type = "text/html").exceptionOrNull() is DownloadException)
        assertEquals("no half files left", 0, dir.listFiles()!!.size)
    }

    // ---- sound ----
    private fun run(p: SoundProcessor, amp: Double, hz: Double, secs: Int): Double {
        val rate = 44_100; var last = 0.0; val n = rate / 10; var k = 0
        repeat(secs * 10) {
            val b = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder())
            repeat(n) { val v = (amp * 32767 * sin(2 * PI * hz * k++ / rate)).toInt().toShort(); b.putShort(v); b.putShort(v) }
            b.flip(); p.queueInput(b); val o = p.output; var e = 0.0; val c = o.remaining() / 2
            repeat(c) { val v = o.short / 32768.0; assertTrue(abs(v) <= 1.0); e += v * v }
            last = 10 * log10(e / c)
        }
        return last
    }
    private fun processor() = SoundProcessor().apply { configure(androidx.media3.common.audio.AudioProcessor.AudioFormat(44_100, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)); flush() }

    @Test fun evenVolumeBringsQuietAndLoudTogether() {
        try {
            SoundProcessor.profile = null; SoundProcessor.evenVolume = true
            val quiet = run(processor(), 0.12, 1000.0, 25); val loud = run(processor(), 0.95, 1000.0, 25)
            val before = 20 * log10(0.95 / 0.12)
            assertTrue("gap $before dB -> ${loud - quiet}", abs(loud - quiet) < 2.0)
            val p = processor(); run(p, 0.95, 1000.0, 25); assertNotNull(p.learnedGain); assertTrue(p.learnedGain!! < -5)
            SoundProcessor.evenVolume = false
            assertEquals(20 * log10(0.12 / sqrt(2.0)), run(processor(), 0.12, 1000.0, 1), 0.05) // off: untouched
        } finally { SoundProcessor.evenVolume = false }
    }

    @Test fun headphoneProfileShapesTheSoundAsWritten() {
        val prof = HeadphoneProfiles.parse("X", "Preamp: -6.0 dB\nFilter 1: ON PK Fc 1000 Hz Gain 6.0 dB Q 1.0\nFilter 2: ON LSC Fc 105 Hz Gain -4.0 dB Q 0.70\nFilter 3: OFF PK Fc 1 Hz Gain 1 dB Q 1")!!
        assertEquals(2, prof.filters.size); assertNull(HeadphoneProfiles.parse("X", "404: Not Found"))
        try {
            SoundProcessor.profile = prof; val base = 20 * log10(0.3 / sqrt(2.0))
            assertEquals(base, run(processor(), 0.3, 1000.0, 1), 0.3)          // +6 -6
            assertEquals(base - 6, run(processor(), 0.3, 8000.0, 1), 0.4)      // only the preamp
            assertEquals(base - 10, run(processor(), 0.3, 25.0, 1), 0.6)       // preamp and low shelf
        } finally { SoundProcessor.profile = null }
        val e = HeadphoneProfiles.parseIndex("# Index\n- [A (ANC On)](./m/over-ear/A%20(ANC%20On)) by m on rig\n- [Sony WH-1000XM4](./o/x) by o\n- [Sony WH-1000XM4](./p/x) by p")
        assertEquals(listOf("m/over-ear/A%20(ANC%20On)", "o/x"), e.map { it.path }); assertEquals(1, HeadphoneProfiles.search(e, "sony xm4").size)
    }

    // ---- lyrics, listening, tags, backup ----
    @Test fun lyricsSearchCleansNamesAndPicksTheRightRecording() {
        assertEquals("Tera Naam" to "Arijit Singh", OnlineLyrics.clean("Tera Naam (Official Video) | T-Series", "Arijit Singh, Someone"))
        assertEquals("Earrings" to "Malcolm Todd", OnlineLyrics.clean("Malcolm Todd - Earrings.mp3", "<unknown>"))
        fun o(n: String, a: String, d: Int, s: String?) = """{"trackName":"$n","artistName":"$a","duration":$d,"plainLyrics":"plain $a $d","syncedLyrics":${s?.let { "\"[00:01.00]$it\"" }}}"""
        val j = "[${o("Hello", "Lionel", 200, "wrong")},${o("Hello", "Adele", 295, "right")},${o("Hello", "Adele", 330, "live")}]"
        assertEquals("[00:01.00]right", OnlineLyrics.pick(j, "Hello", "Adele", 295_500))
        assertEquals("plain Adele 330", OnlineLyrics.pick("[${o("Hello", "Adele", 330, "live")}]", "Hello", "Adele", 295_000)) // other cut: words without timing
        assertNull(OnlineLyrics.pick("[${o("Goodbye", "Adele", 295, "x")}]", "Hello", "Adele", 295_000))
    }

    @Test fun listeningCountsPerRange() {
        val today = LocalDate.of(2026, 12, 23); fun at(d: LocalDate) = d.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val l = listOf(ListenLog.Listen(at(today), 1, "A", "X", 60_000), ListenLog.Listen(at(today.minusDays(1)), 1, "A", "X", 60_000), ListenLog.Listen(at(today.minusDays(1)), 2, "B", "", 200_000), ListenLog.Listen(at(today.minusDays(20)), 3, "C", "Y", 90_000))
        val w = ListenLog.stats(l, ListenLog.Range.WEEK, today, ZoneOffset.UTC)
        assertEquals(3, w.plays); assertEquals("A", w.topSongs[0].name); assertEquals(1, w.artists); assertEquals(7, w.bars.size); assertEquals(60_000L, w.bars.last().second)
        val y = ListenLog.stats(l, ListenLog.Range.ALL, today, ZoneOffset.UTC); assertEquals(4, y.plays); assertEquals(410_000L, y.bars.sumOf { it.second })
        assertEquals(l, ListenLog.parse(l.map { ListenLog.line(it) } + "broken"))
    }

    @Test fun mp3NamesChangeAndNothingElse() {
        val src = File(ctx.cacheDir, "a.mp3"); val dst = File(ctx.cacheDir, "b.mp3")
        val sound = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0) + ByteArray(5000) { (it * 7).toByte() }
        src.writeBytes(sound); assertTrue(Id3Writer.rewrite(src, dst, SongDetails.Fix("नाम", "Old", "Alb")))
        // Add a lyrics frame by hand, then rename again: it must survive.
        val uslt = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + "words".toByteArray()
        val b = dst.readBytes(); val frame = "USLT".toByteArray() + byteArrayOf(0, 0, 0, uslt.size.toByte(), 0, 0) + uslt
        val n = b.size - 10 - sound.size + frame.size
        src.writeBytes(b.copyOfRange(0, 6) + byteArrayOf((n shr 21 and 127).toByte(), (n shr 14 and 127).toByte(), (n shr 7 and 127).toByte(), (n and 127).toByte()) + frame + b.copyOfRange(10, b.size))
        assertTrue(Id3Writer.rewrite(src, dst, SongDetails.Fix("New name", "New artist", "")))
        val r = dst.readBytes(); assertArrayEquals(sound, r.copyOfRange(r.size - sound.size, r.size))
        assertEquals("words", EmbeddedLyrics.parse(r.copyOfRange(10, r.size), r.size - sound.size - 10, 3))
        val text = String(r, Charsets.UTF_16LE) + String(r.copyOfRange(1, r.size), Charsets.UTF_16LE); assertTrue(text.contains("New artist")); assertFalse(text.contains("नाम"))
        src.writeBytes("fLaC".toByteArray() + ByteArray(100)); assertFalse(Id3Writer.rewrite(src, dst, SongDetails.Fix("x", "y", "z")))
    }

    @Test fun backupBringsPlaylistsBackAndHoldsNoSecrets() {
        val t = track("bk"); OnlineTracks.remember(listOf(t))
        PlaylistStore(ctx).create("Mix"); PlaylistStore(ctx).addSong("Mix", t.id); SavedOnline.save(ctx, listOf(t))
        SoundPrefs.setSkipSilence(ctx, true)
        ctx.getSharedPreferences("home_server", 0).edit().putString("token", "TOPSECRET").commit(); ctx.getSharedPreferences("reader_config", 0).edit().putString("gemini_key", "TOPSECRET").commit()
        val file = Backup.create(ctx); assertFalse(file.contains("TOPSECRET"))
        PlaylistStore(ctx).delete("Mix"); SavedOnline.save(ctx, emptyList()); SoundPrefs.setSkipSilence(ctx, false)
        val r = Backup.restore(ctx, file); Backup.restore(ctx, file) // twice adds nothing twice
        assertEquals(1, r.playlists); assertEquals(listOf(t.id), PlaylistStore(ctx).load().first { it.name == "Mix" }.songIds)
        assertEquals(1, SavedOnline.load(ctx).size); assertTrue(SoundPrefs.skipSilence(ctx)); assertEquals(t.id, PlaylistOnline.songs(ctx).first().id)
        assertThrows(IllegalArgumentException::class.java) { Backup.restore(ctx, "{}") }
    }

    @Test fun carFindsSongsByVoice() {
        val u = android.net.Uri.EMPTY; val l = listOf(Song(1, "Hello", "Adele", 1, u), Song(2, "Hello", "Lionel", 1, u))
        assertEquals(listOf(1L), LibraryCallback.find(l, "hello by adele").map { it.id }); assertEquals(2, LibraryCallback.find(l, "").size)
        assertEquals("pl:a#b" to 7L, LibraryCallback.split("pl:a#b#7"))
    }
}
