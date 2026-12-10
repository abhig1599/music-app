package com.abhi.musicapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.playback.OutputKind
import com.abhi.musicapp.playback.outputLabel
import com.abhi.musicapp.update.compareVersions
import com.abhi.musicapp.update.expectedSha
import com.abhi.musicapp.update.latestRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class) // org.json needs the Android runtime
class AppUpdaterTest {

    @Test fun versionOrder() {
        assertTrue(compareVersions("0.1.10", "0.1.9") > 0)
        assertTrue(compareVersions("0.2.0", "0.1.9-test.1") > 0)
        assertTrue(compareVersions("0.1.9", "0.1.9-test.1") > 0)          // final beats its test builds
        assertTrue(compareVersions("0.1.9-test.2", "0.1.9-test.1") > 0)
        assertEquals(0, compareVersions("0.1.9-test.1", "0.1.9-test.1"))
        assertTrue(compareVersions("0.1.8", "0.1.9-test.1") < 0)
    }

    @Test fun picksNewestReleaseWithAnApk() {
        val json = """[
          {"tag_name":"cand-0.1.8","draft":false,"assets":[{"name":"music-app-cand-0.1.8-debug.apk","browser_download_url":"https://x/0.1.8.apk","size":10}]},
          {"tag_name":"cand-0.2.0","draft":true,"assets":[{"name":"music-app-cand-0.2.0-debug.apk","browser_download_url":"https://x/0.2.0.apk","size":10}]},
          {"tag_name":"cand-0.1.9-test.1","draft":false,"assets":[
             {"name":"music-app-cand-0.1.9-test.1-debug.apk","browser_download_url":"https://x/a.apk","size":19926854},
             {"name":"SHA256SUMS.txt","browser_download_url":"https://x/sums","size":104}]},
          {"tag_name":"cand-0.3.0","draft":false,"assets":[]}
        ]"""
        val r = latestRelease(json)!!
        assertEquals("0.1.9-test.1", r.version)
        assertEquals("https://x/a.apk", r.apkUrl)
        assertEquals("https://x/sums", r.sumsUrl)
        assertEquals(19926854L, r.bytes)
        assertNull(latestRelease("[]"))
    }

    @Test fun readsChecksumLine() {
        val sums = "abc123  music-app-cand-0.1.9-test.1-debug.apk\ndef456 *other.apk\n"
        assertEquals("abc123", expectedSha(sums, "music-app-cand-0.1.9-test.1-debug.apk"))
        assertEquals("def456", expectedSha(sums, "other.apk"))
        assertNull(expectedSha(sums, "missing.apk"))
    }

    @Test fun outputLabelsAreShort() {
        assertEquals("Speaker", outputLabel(OutputKind.SPEAKER, "Phone speaker"))
        assertEquals("Wired", outputLabel(OutputKind.WIRED_HEADPHONES, null))
        assertEquals("Buds Pro", outputLabel(OutputKind.BLUETOOTH, " Buds Pro "))
        assertEquals("Bluetooth", outputLabel(OutputKind.BLUETOOTH, ""))
    }
}
