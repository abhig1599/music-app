package com.abhi.musicapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.party.ClockSample
import com.abhi.musicapp.party.PartyGuest
import com.abhi.musicapp.party.PartyHost
import com.abhi.musicapp.party.PartySnapshot
import com.abhi.musicapp.party.PartySync
import com.abhi.musicapp.party.SyncAction
import com.abhi.musicapp.ui.screens.GroupPlayFixture
import com.abhi.musicapp.ui.screens.GroupPlayScreen
import com.abhi.musicapp.ui.theme.MusicAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Group play: clock sync, where each phone should be, drift correction, the protocol, and the screen's three states. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class GroupPlayTest {
    @get:Rule val rule = createComposeRule()

    private val snap = PartySnapshot(42, "VOGUE", "Don Toliver", 188_000, 47_000, true, 1f, hostClockMs = 1_000_000, nextTrackId = 43, version = 7)

    @Test fun clockOffsetTrustsTheFastestReplies() {
        // Host clock is 5000 ms ahead. Two slow pings (Wi-Fi hiccup) would skew a plain average.
        val samples = listOf(
            ClockSample(100, 5_110, 120),   // rtt 20 -> offset 5000
            ClockSample(200, 5_215, 230),   // rtt 30 -> 5000
            ClockSample(300, 5_700, 900),   // rtt 600 -> 5100 (slow, ignored)
            ClockSample(400, 5_412, 424),   // rtt 24 -> 5000
            ClockSample(500, 5_250, 1_000), // rtt 500 -> 4500 (slow, ignored)
        )
        assertEquals(5_000L, PartySync.clockOffset(samples))
        assertNull(PartySync.clockOffset(emptyList()))
    }

    @Test fun targetFollowsTheHostClockAndTheSlider() {
        val offset = 5_000L // host = local + 5000
        // 2 s after the host's snapshot (host clock 1_002_000 = local 997_000), playing at 1x: 47 s + 2 s.
        assertEquals(49_000L, PartySync.targetPositionMs(snap, 997_000, offset))
        // Slider +100 ms (this phone heard early): it plays 100 ms behind.
        assertEquals(48_900L, PartySync.targetPositionMs(snap, 997_000, offset, delayMs = 100))
        // Paused host: stays put however much time passes.
        assertEquals(47_000L, PartySync.targetPositionMs(snap.copy(playing = false), 999_999, offset))
        // Host at 1.5x: 2 s of host time is 3 s of song.
        assertEquals(50_000L, PartySync.targetPositionMs(snap.copy(speed = 1.5f), 997_000, offset))
    }

    @Test fun smallDriftIsNudgedBigGapsJump() {
        assertEquals(SyncAction.Nudge(1f), PartySync.correction(10_010, 10_000))           // in sync
        val behind = PartySync.correction(9_900, 10_000) as SyncAction.Nudge             // 100 ms behind: speed up
        assertTrue(behind.speed > 1f && behind.speed <= 1f + PartySync.MAX_NUDGE)
        val ahead = PartySync.correction(10_100, 10_000) as SyncAction.Nudge             // ahead: slow down
        assertTrue(ahead.speed < 1f && ahead.speed >= 1f - PartySync.MAX_NUDGE)
        assertEquals(SyncAction.Jump(10_000), PartySync.correction(2_000, 10_000))        // just joined / host seeked
    }

    @Test fun gapsCloseFastNotOverTenSeconds() {
        // 100 ms behind: the stronger nudge (wide gap) closes it in about 2 s, not 10+ s as before.
        val k = (PartySync.correction(9_900, 10_000) as SyncAction.Nudge).speed - 1f
        assertTrue(k >= 0.05f - 1e-4f)
        // 40 ms behind: a gentle nudge (inaudible), still within 3%.
        val g = (PartySync.correction(9_960, 10_000) as SyncAction.Nudge).speed - 1f
        assertTrue(g > 0f && g <= PartySync.SMALL_NUDGE + 1e-4f)
        // 200 ms off is a jump now (was nudged slowly before).
        assertEquals(SyncAction.Jump(10_000), PartySync.correction(9_800, 10_000))
    }

    @Test fun jumpsLearnToLandOnTime() {
        // A jump landed 200 ms behind: aim 140 ms further ahead next time; landing early pulls it back; never negative or huge.
        assertEquals(260L, PartySync.nextLead(120, -200))
        assertEquals(50L, PartySync.nextLead(120, 100))
        assertEquals(0L, PartySync.nextLead(0, 500))
        assertEquals(PartySync.MAX_LEAD_MS, PartySync.nextLead(500, -5_000))
    }

    @Test fun browserGuestsGetReadableNames() {
        assertEquals("iPhone (browser)", PartyHost.browserName("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) Safari/604.1"))
        assertEquals("Android phone (browser)", PartyHost.browserName("Mozilla/5.0 (Linux; Android 15; Pixel 8) Chrome/131 Mobile"))
        assertNull(PartyHost.browserName("Dalvik/2.1.0 (Linux; U; Android 16)")) // the app itself sends its own name
    }

    @Test fun webPlayerShipsInTheApp() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val html = ctx.assets.open("party/index.html").bufferedReader().readText()
        assertTrue(html.contains("Join the party") && html.contains("/now?v=") && html.contains("/clock"))
    }

    @Test fun qrCodeForTheWebPlayer() {
        val bmp = com.abhi.musicapp.party.PartyQr.bitmap("http://192.168.1.9:35407", android.graphics.Color.BLACK, android.graphics.Color.WHITE)
        assertTrue(bmp.width >= 21 && bmp.width == bmp.height)
    }

    @Test fun bluetoothDevicesAndPhonesAreRecognised() {
        val B = com.abhi.musicapp.party.BluetoothShare
        val A2DP = android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        assertEquals(com.abhi.musicapp.party.BluetoothShare.DeviceKind.HEADPHONES, B.kindOf(A2DP, "Galaxy Buds3 Pro"))
        assertEquals(com.abhi.musicapp.party.BluetoothShare.DeviceKind.HEADPHONES, B.kindOf(A2DP, "boAt Airdopes 141"))
        assertEquals(com.abhi.musicapp.party.BluetoothShare.DeviceKind.SPEAKER, B.kindOf(A2DP, "JBL Flip 6"))
        assertEquals(com.abhi.musicapp.party.BluetoothShare.DeviceKind.CAR, B.kindOf(A2DP, "My Car"))
        assertEquals(com.abhi.musicapp.party.BluetoothShare.DeviceKind.OTHER, B.kindOf(A2DP, "XYZ-1234"))
        assertEquals("Bluetooth 5.2+ · LE Audio", B.levelLabel(leAudio = true, bt5 = true))
        assertEquals("Bluetooth 5", B.levelLabel(leAudio = false, bt5 = true))
        assertEquals("Bluetooth 4.x", B.levelLabel(leAudio = false, bt5 = false))
        assertEquals("Share audio", B.brandFeature("realme")); assertEquals("Share audio", B.brandFeature("Xiaomi"))
        assertEquals("Audio sharing", B.brandFeature("vivo")); assertNull(B.brandFeature("motorola")); assertNull(B.brandFeature("INFINIX"))
    }

    @Test fun snapshotSurvivesTheWire() {
        assertEquals(snap, PartySnapshot.fromJson(snap.toJson()))
        assertNull(PartySnapshot.fromJson("not json"))
    }

    @Test fun songRangesForSeeking() {
        assertEquals(0L to 999L, PartyHost.parseRange("bytes=0-", 1000))
        assertEquals(100L to 199L, PartyHost.parseRange("bytes=100-199", 1000))
        assertEquals(900L to 999L, PartyHost.parseRange("bytes=-100", 1000))
        assertNull(PartyHost.parseRange("bytes=2000-", 1000))
        assertNull(PartyHost.parseRange(null, 1000))
    }

    @Test fun onlyWifiAndHotspotAddressesAreShared() {
        assertTrue(PartyHost.isLocalLink("wlan0")); assertTrue(PartyHost.isLocalLink("ap0")); assertTrue(PartyHost.isLocalLink("swlan0"))
        assertTrue(!PartyHost.isLocalLink("rmnet_data0")); assertTrue(!PartyHost.isLocalLink("ccmni1")); assertTrue(!PartyHost.isLocalLink("lo"))
    }

    @Test fun addressTypedFromTheHostScreen() {
        assertEquals(PartyGuest.Room("Party at 192.168.1.5", "192.168.1.5", 41234), PartyGuest.parseAddress(" 192.168.1.5:41234 "))
        assertNull(PartyGuest.parseAddress("192.168.1.5"))
        assertNull(PartyGuest.parseAddress("hello"))
    }

    private fun shot(name: String, f: GroupPlayFixture) {
        rule.setContent { MusicAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { GroupPlayScreen(onBack = {}, fixture = f) } } }
        rule.waitForIdle()
        rule.captureShot("build/outputs/roborazzi/group_play_$name.png")
    }

    @Test fun startScreen() { shot("start", GroupPlayFixture.None); rule.onNodeWithTag("hostParty").assertIsDisplayed(); rule.onNodeWithText("Parties nearby").assertIsDisplayed() }
    /** A party already nearby: joining it is the primary action, hosting drops to secondary. */
    @Test fun nearbyPartyBecomesThePrimaryAction() { shot("nearby", GroupPlayFixture.Nearby); rule.onNodeWithText("Join Pixel 8").assertIsDisplayed(); rule.onNodeWithText("Host my own party").assertIsDisplayed() }
    @Test fun hostScreen() { shot("host", GroupPlayFixture.Host); rule.onNodeWithTag("partyPass").assertIsDisplayed(); rule.onNodeWithText("LIVE · 3").assertIsDisplayed(); rule.onNodeWithText("Party is live").assertExists(); rule.onNodeWithText("Pixel 8").assertExists() }

    /** The stylised QR (rounded markers, logo in the middle, ink on orange) must still scan to the exact address. */
    @Test fun passQrStillScans() {
        shot("host_qr", GroupPlayFixture.Host)
        val img = android.graphics.BitmapFactory.decodeFile("build/outputs/roborazzi/group_play_host_qr.png")
        val px = IntArray(img.width * img.height).also { img.getPixels(it, 0, img.width, 0, 0, img.width, img.height) }
        val src = com.google.zxing.RGBLuminanceSource(img.width, img.height, px)
        val result = com.google.zxing.MultiFormatReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(src)),
            mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true))
        assertEquals("http://192.168.1.5:41234", result.text)
    }
    @Test fun hostWithNothingPlayingSaysWhatToDo() { shot("host_empty", GroupPlayFixture.HostEmpty); rule.onNodeWithTag("chooseSong").assertExists(); rule.onNodeWithText("Waiting for friends to join").assertExists() }
    @Test fun guestScreen() { shot("guest", GroupPlayFixture.Guest); rule.onNodeWithText("In sync").assertIsDisplayed(); rule.onNodeWithText("Bluetooth · JBL Go 3").assertIsDisplayed(); rule.onNodeWithTag("fineTune").assertIsDisplayed() }
    @Test fun bluetoothOneDeviceOffersWifiParty() { shot("bt_one", GroupPlayFixture.BluetoothOne); rule.onNodeWithText("Plays to 1 Bluetooth device").assertIsDisplayed(); rule.onNodeWithText("JBL Go 3").assertIsDisplayed(); rule.onNodeWithTag("slotMaybe").assertIsDisplayed(); rule.onNodeWithTag("btWifiParty").assertExists() }
    @Test fun bluetoothSharingShowsSteps() { shot("bt_sharing", GroupPlayFixture.BluetoothSharing); rule.onNodeWithText("Plays to 2 Bluetooth devices").assertIsDisplayed(); rule.onNodeWithText("Galaxy Buds3").assertIsDisplayed(); rule.onNodeWithTag("slotFree").assertIsDisplayed() }
}
