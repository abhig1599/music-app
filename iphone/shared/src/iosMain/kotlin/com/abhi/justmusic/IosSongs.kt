@file:OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.abhi.justmusic

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFoundation.*
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.posix.memcpy

/** Songs the user put into the app's folder: Files, On My iPhone, Just Music. */
object IosSongs {
    private val kinds = setOf("mp3", "m4a", "aac", "wav", "aif", "aiff", "flac", "caf", "alac")
    private val folder get() = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String

    suspend fun own(): List<Song> = withContext(Dispatchers.Default) {
        NSFileManager.defaultManager.contentsOfDirectoryAtPath(folder, null).orEmpty().mapNotNull { it as? String }.filter { it.substringAfterLast('.', "").lowercase() in kinds }.sorted().map { read("$folder/$it") }
    }

    internal fun read(path: String): Song {
        val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null); val name = path.substringAfterLast('/').substringBeforeLast('.')
        var title = name; var artist = ""; var art: ByteArray? = null
        if (" - " in name) { artist = name.substringBefore(" - ").trim(); title = name.substringAfter(" - ").trim() }
        asset.commonMetadata.forEach { m -> m as AVMetadataItem
            when (m.commonKey) { AVMetadataCommonKeyTitle -> m.stringValue?.takeIf { it.isNotBlank() }?.let { title = it }; AVMetadataCommonKeyArtist -> m.stringValue?.takeIf { it.isNotBlank() }?.let { artist = it }; AVMetadataCommonKeyArtwork -> art = m.dataValue?.toBytes() }
        }
        val s = CMTimeGetSeconds(asset.duration)
        return Song(name.hashCode().toLong() and 0x7fffffffL, title, artist, path, if (s.isNaN()) 0L else (s * 1000).toLong(), art)
    }

    /** How loud each part of the song is, measured from the file. Null for very long recordings and files that can't be read. */
    suspend fun measure(song: Song): FloatArray? = withContext(Dispatchers.Default) {
        val file = AVAudioFile.openOrNull(song.url()) ?: return@withContext null; val format = file.processingFormat; val length = file.length
        if (length <= 0 || length / format.sampleRate > 20 * 60) return@withContext null
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = 65_536u); val sum = DoubleArray(Waves.BARS); val count = IntArray(Waves.BARS); var at = 0L
        while (at < length) {
            currentCoroutineContext().ensureActive()
            if (!file.readIntoBuffer(buffer, null)) break
            val n = buffer.frameLength.toInt(); if (n == 0) break
            val samples = buffer.floatChannelData?.get(0) ?: return@withContext null; var i = 0
            // Every eighth value is plenty for how loud a moment is.
            while (i < n) { val bar = ((at + i) * Waves.BARS / length).toInt().coerceIn(0, Waves.BARS - 1); val v = samples[i].toDouble(); sum[bar] += v * v; count[bar]++; i += 8 }
            at += n
        }
        Waves.shape(sum, count)
    }

    private fun AVAudioFile.Companion.openOrNull(url: NSURL): AVAudioFile? = if (url.fileURL && NSFileManager.defaultManager.fileExistsAtPath(url.path.orEmpty())) runCatching { AVAudioFile(forReading = url, error = null) }.getOrNull() else null
    private fun NSData.toBytes(): ByteArray = ByteArray(length.toInt()).also { out -> if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) } }
}
