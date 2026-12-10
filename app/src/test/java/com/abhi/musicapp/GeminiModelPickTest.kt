package com.abhi.musicapp

import com.abhi.musicapp.reader.pickGeminiModels
import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiModelPickTest {
    @Test fun picksNewestStableFlashAndNewestTts() {
        val names = listOf("gemini-2.5-flash", "gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-3.5-flash-preview-09-25",
            "gemini-3.0-pro", "gemini-3.5-flash-image", "gemini-2.5-flash-preview-tts", "gemini-3.5-flash-tts", "text-embedding-004")
        assertEquals("gemini-3.5-flash" to "gemini-3.5-flash-tts", pickGeminiModels(names))
    }

    @Test fun emptyListFallsBackToKnownNames() {
        val (text, tts) = pickGeminiModels(emptyList())
        assertEquals("gemini-3.5-flash-lite", text)
        assertEquals("gemini-2.5-flash-preview-tts", tts)
    }
}

class ReaderFallbackTest {
    @org.junit.Test fun busyModelsHaveBackups() {
        val (text, tts) = com.abhi.musicapp.reader.rankGeminiModels(listOf("gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-3.0-pro", "gemini-3.5-flash-tts", "gemini-2.5-pro-preview-tts"))
        org.junit.Assert.assertEquals(listOf("gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-3.0-pro"), text)
        org.junit.Assert.assertEquals(listOf("gemini-3.5-flash-tts", "gemini-2.5-pro-preview-tts", "gemini-2.5-flash-preview-tts"), tts)
    }

    @org.junit.Test fun busyIsTransientButBadKeyIsNot() {
        org.junit.Assert.assertTrue(com.abhi.musicapp.reader.ReaderApiException("busy", 503).transient)
        org.junit.Assert.assertTrue(com.abhi.musicapp.reader.ReaderApiException("quota", 429).transient)
        org.junit.Assert.assertFalse(com.abhi.musicapp.reader.ReaderApiException("key", 403).transient)
    }

    @org.junit.Test fun stereoWavBecomesMonoPcm() {
        val pcm = byteArrayOf(1, 0, 9, 9, 2, 0, 9, 9) // two stereo frames: L=1,R=..., L=2,R=...
        val header = com.abhi.musicapp.reader.wavHeader(pcm.size, 16000).also {
            java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.LITTLE_ENDIAN).putShort(22, 2).putShort(32, 4).putInt(28, 64000)
        }
        val (mono, rate) = com.abhi.musicapp.reader.wavToPcmMono16(header + pcm)
        org.junit.Assert.assertEquals(16000, rate)
        org.junit.Assert.assertArrayEquals(byteArrayOf(1, 0, 2, 0), mono)
    }
}

class ReaderSpeedTest {
    @org.junit.Test fun phoneVoiceJoinsGeminiRate() {
        val pcm = ByteArray(22050 * 2) // one second at 22.05 kHz
        val out = com.abhi.musicapp.reader.resamplePcm16(pcm, 22050, 24000)
        org.junit.Assert.assertEquals(24000 * 2, out.size)
    }

    @org.junit.Test fun largerPartsMeanFewerRequests() {
        val text = List(300) { "This is a sentence of ordinary length for reading aloud." }.joinToString(" ")
        val few = com.abhi.musicapp.reader.chunkText(text, 4500).size
        val many = com.abhi.musicapp.reader.chunkText(text, 2400).size
        org.junit.Assert.assertTrue("$few vs $many", few * 1.7 <= many)
    }
}
