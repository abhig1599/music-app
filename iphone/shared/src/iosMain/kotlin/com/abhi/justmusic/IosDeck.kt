@file:OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.abhi.justmusic

import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.currentRoute
import platform.AVFAudio.setActive
import platform.AVFoundation.*
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSData
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.MediaPlayer.*
import platform.UIKit.UIImage

/** Sound on the iPhone, through Apple's own player. It goes on with the screen off because the app says so in Info.plist ("audio"). */
class IosDeck : Deck {
    private val player = AVPlayer()
    private val scope = MainScope()
    private var ending: Any? = null
    private var painting: Job? = null
    private var info = mutableMapOf<Any?, Any?>()
    override var onEnded: () -> Unit = {}

    override val playing get() = player.timeControlStatus != AVPlayerTimeControlStatusPaused
    override val positionMs get() = CMTimeGetSeconds(player.currentTime()).ms()
    override val durationMs get() = player.currentItem?.let { CMTimeGetSeconds(it.duration).ms() } ?: 0L
    /** The player in one line, for tests and trouble. */
    internal fun about(): String = player.currentItem.let { i -> "time control ${player.timeControlStatus}, waiting for ${player.reasonForWaitingToPlay}, rate ${player.rate}, player ${player.status} ${player.error?.localizedDescription}, song ${i?.status} ${i?.error?.localizedDescription}, at $positionMs of $durationMs, sound out: ${AVAudioSession.sharedInstance().currentRoute.outputs}" }
    override val failed get() = player.currentItem?.status == AVPlayerItemStatusFailed
    private fun Double.ms(): Long = if (isNaN() || isInfinite()) 0L else (this * 1000).toLong()

    override fun load(song: Song) {
        ending?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        val item = AVPlayerItem(uRL = song.url())
        ending = NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { onEnded() }
        player.replaceCurrentItemWithPlayerItem(item)
        info = mutableMapOf(MPMediaItemPropertyTitle to song.title, MPMediaItemPropertyArtist to song.artist, MPMediaItemPropertyPlaybackDuration to song.durationMs / 1000.0)
        painting?.cancel(); painting = scope.launch { artwork(song)?.let { info[MPMediaItemPropertyArtwork] = it; tell() } }
    }

    override fun play() {
        val s = AVAudioSession.sharedInstance(); s.setCategory(AVAudioSessionCategoryPlayback, null); s.setActive(true, null)
        player.play(); tell(1.0)
    }
    override fun pause() { player.pause(); tell(0.0) }
    override fun seek(ms: Long) { player.seekToTime(CMTimeMakeWithSeconds(ms / 1000.0, 600), CMTimeMake(0, 1), CMTimeMake(0, 1)); tell(at = ms) }
    override fun stop() { player.pause(); player.replaceCurrentItemWithPlayerItem(null); MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = null }

    /** The lock screen works out the time by itself from where the song was and how fast it goes. */
    private fun tell(rate: Double = if (playing) 1.0 else 0.0, at: Long = positionMs) {
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = at / 1000.0; info[MPNowPlayingInfoPropertyPlaybackRate] = rate
        if (durationMs > 0) info[MPMediaItemPropertyPlaybackDuration] = durationMs / 1000.0
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info.toMap()
    }

    private suspend fun artwork(song: Song): MPMediaItemArtwork? {
        val bytes = song.art ?: Covers.load(song)?.let { Image.makeFromBitmap(it.asSkiaBitmap()).encodeToData()?.bytes } ?: return null
        val picture = UIImage.imageWithData(bytes.data()) ?: return null
        return MPMediaItemArtwork(boundsSize = CGSizeMake(576.0, 576.0)) { picture }
    }

    override fun remote(session: Session) {
        val c = MPRemoteCommandCenter.sharedCommandCenter()
        c.playCommand.addTargetWithHandler { session.resume(); MPRemoteCommandHandlerStatusSuccess }
        c.pauseCommand.addTargetWithHandler { session.pause(); MPRemoteCommandHandlerStatusSuccess }
        c.togglePlayPauseCommand.addTargetWithHandler { session.toggle(); MPRemoteCommandHandlerStatusSuccess }
        c.nextTrackCommand.addTargetWithHandler { session.next(); MPRemoteCommandHandlerStatusSuccess }
        c.previousTrackCommand.addTargetWithHandler { session.previous(); MPRemoteCommandHandlerStatusSuccess }
        c.changePlaybackPositionCommand.addTargetWithHandler { e -> (e as? MPChangePlaybackPositionCommandEvent)?.let { session.seek((it.positionTime * 1000).toLong()) }; MPRemoteCommandHandlerStatusSuccess }
        // A call stops the music. It goes on afterwards only if it was playing and the phone says it may.
        var was = false
        NSNotificationCenter.defaultCenter.addObserverForName(AVAudioSessionInterruptionNotification, null, NSOperationQueue.mainQueue) { n ->
            val began = (n?.userInfo?.get(AVAudioSessionInterruptionTypeKey) as? NSNumber)?.intValue == 1
            if (began) { was = session.state.value.on; session.pause() }
            else if (was && ((n?.userInfo?.get(AVAudioSessionInterruptionOptionKey) as? NSNumber)?.intValue ?: 0) and 1 == 1) session.resume()
        }
    }
}

internal fun Song.url(): NSURL = if (uri.contains("://")) NSURL(string = uri) else NSURL.fileURLWithPath(uri)
internal fun ByteArray.data(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
