package com.abhi.musicapp.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import com.abhi.musicapp.library.ListenLog
import androidx.media3.session.MediaLibraryService

/**
 * Media3 session service. Runs as a mediaPlayback foreground service while
 * playing so local audio keeps going in the background.
 * Platform mechanics verified against:
 * https://developer.android.com/about/versions/14/changes/fgs-types-required#media-playback
 */
@UnstableApi
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private var libraryCallback: LibraryCallback? = null

    companion object {
        /** The one in-process player, for output preference and mute (same process as the UI; used on the main thread only). */
        @Volatile private var app: Context? = null
        /** The app, while the player lives. */
        fun context(): Context? = app
        @Volatile var exo: ExoPlayer? = null
        @Volatile var crossfader: Crossfader? = null
    }

    override fun onCreate() {
        super.onCreate()
        SoundProcessor.evenVolume = SoundPrefs.evenVolume(this)
        app = applicationContext
        HeadphoneSound.refresh(this); stopWatchingOutputs = AudioOutput.register(this) { HeadphoneSound.refresh(this) }
        val player = buildPlayer()
        exo = player
        val callback = LibraryCallback(this).also { libraryCallback = it }
        val open = packageManager.getLaunchIntentForPackage(packageName)
        val session = MediaLibrarySession.Builder(this, player, callback)
            .apply { if (open != null) setSessionActivity(android.app.PendingIntent.getActivity(this@PlaybackService, 0, open, android.app.PendingIntent.FLAG_IMMUTABLE)) }
            .build()
        mediaSession = session
        crossfader = Crossfader(this, player, { buildPlayer() }, { p -> session.player = p; exo = p; showOnWidget() }, { p -> onTrackChanged(p) }, phasePlanOf = { currentPhasePlan() }, mixPlanOf = { currentMixPlan() }).also { f -> f.contentEndOf = { uri, dur -> currentTailIdentity?.takeIf { it.uri == uri && it.durationMs == dur && it == tailRevalidatedFor }?.let { validatedContentEnd } }; f.start() }
        playbackHandler.post(analysisReconcile)
        beatProbe = com.abhi.musicapp.analysis.BeatProbe.register(this) // debug builds only
        com.abhi.musicapp.download.DownloadProbe.register(this) // debug builds only
        com.abhi.musicapp.party.PartyProbe.register(this) // debug builds only
    }
    private var beatProbe: android.content.BroadcastReceiver? = null

    private val tempoPrefetcher = com.abhi.musicapp.analysis.TempoPrefetcher()
    private val phaseWorker = com.abhi.musicapp.analysis.TransitionWorker()
    private val tailWorker = com.abhi.musicapp.analysis.TransitionWorker()
    private var tailKey: String? = null
    @Volatile private var currentTailIdentity: com.abhi.musicapp.analysis.TailCache.FileIdentity? = null
    private var tailRevalidatedFor: com.abhi.musicapp.analysis.TailCache.FileIdentity? = null
    @Volatile private var validatedContentEnd: Long? = null
    private val playbackHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val phaseGate = com.abhi.musicapp.analysis.AnalysisRequestGate()
    private var destroyed = false
    /** Conservative pair evidence, consumed only under the existing AutoMix opt-in. */
    private var phaseResult: com.abhi.musicapp.analysis.TransitionAnalysisResult? = null
    private var phaseSignature: String? = null
    private fun signature(p: ExoPlayer): String? {
        val n=p.nextMediaItemIndex
        if (n==androidx.media3.common.C.INDEX_UNSET) return null
        return "${p.currentMediaItem?.localConfiguration?.uri}|${p.getMediaItemAt(n).localConfiguration?.uri}|$n|${p.duration}|${Crossfader.seconds(this)}"
    }
    private fun currentPhasePlan(): com.abhi.musicapp.analysis.PhaseTransitionPlanner.Plan? {
        val p=exo ?: return null
        return phaseResult?.plan?.takeIf { phaseSignature!=null && phaseSignature==analysisKey(p) }
    }

    /** Beat-aligned whole-bar plan for the current/next pair, same freshness gate as the phase plan. */
    private fun currentMixPlan(): com.abhi.musicapp.analysis.MixPlanner.Plan? {
        val p=exo ?: return null
        return phaseResult?.mix?.takeIf { phaseSignature!=null && phaseSignature==analysisKey(p) }
    }


    private fun onTrackChanged(p: ExoPlayer) {
        prefetchNext(p)
        tailRevalidatedFor = null; validatedContentEnd = null
        refreshTailAnalysis(p)
        refreshPhaseAnalysis(p)
    }

    /**
     * One-shot identity revalidation shortly before a cached trim can be consumed. The crossfader only sees the
     * trim after the provider identity is confirmed fresh (a file replaced during playback abstains); the
     * provider is queried once per song near the transition, never on the 40 ms audio tick.
     */
    private fun revalidateTailIdentity(p: ExoPlayer) {
        val id = currentTailIdentity ?: return
        if (tailRevalidatedFor == id) return
        val dur = p.duration
        if (dur == androidx.media3.common.C.TIME_UNSET || dur <= 0L) return
        if (dur - p.currentPosition > 20_000L) return
        tailRevalidatedFor = id
        val fresh = com.abhi.musicapp.analysis.TailCache.fileIdentity(applicationContext, android.net.Uri.parse(id.uri), dur)
        validatedContentEnd = if (fresh == id) com.abhi.musicapp.analysis.TailCache.contentEndMs(id) else null
    }

    /**
     * Decodes the current song's last seconds on the background worker and records a conservative content end,
     * which the crossfader uses to end the outgoing song at the start of a near-zero-sample tail instead of the
     * file end. Skips during transitions (decode resources belong to the live decks), for short files, and when
     * a valid entry already exists. Cancellation carries into the codec loop; any irregularity abstains.
     */
    private fun refreshTailAnalysis(p: ExoPlayer) {
        if (destroyed || crossfader?.mixing == true) return
        val uri = p.currentMediaItem?.localConfiguration?.uri ?: return
        val duration = p.duration
        if (duration == androidx.media3.common.C.TIME_UNSET || duration < 30_000L) return
        // File identity = uri + provider version metadata + duration: a replaced file (even same length) never
        // reuses a stale content end. No metadata available means no trimming for that file.
        val identity = com.abhi.musicapp.analysis.TailCache.fileIdentity(applicationContext, uri, duration) ?: return
        currentTailIdentity = identity
        if (com.abhi.musicapp.analysis.TailCache.contentEndMs(identity) != null) return
        val jobKey = identity.toString()
        if (tailKey == jobKey) return
        tailKey = jobKey
        tailWorker.request(jobKey, { cancelled ->
            val w = com.abhi.musicapp.analysis.TempoCache.decodeTailWindow(applicationContext, uri, duration, 15, cancelled) ?: return@request null
            val peaks = com.abhi.musicapp.analysis.ContentEndDetector.framePeaks(w.interleaved, w.channels, w.sampleRate / 20)
            // eosReached = true: decodeTailWindow above returns null unless the codec signaled end-of-stream.
            val r = com.abhi.musicapp.analysis.ContentEndDetector.detect(peaks, w.windowStartMs, w.coverEndMs, duration, true, cancelled)
            if (cancelled()) return@request null
            // Re-validate identity AFTER the decode: a file replaced during analysis must not keep the old reading.
            if (com.abhi.musicapp.analysis.TailCache.fileIdentity(applicationContext, uri, duration) == identity) {
                r.contentEndMs?.let { com.abhi.musicapp.analysis.TailCache.put(identity, it) }
            }
            null
        }) { }
    }

    private fun analysisKey(p: ExoPlayer): String? {
        if (destroyed || !com.abhi.musicapp.analysis.AutoMix.active(this)) return null
        // Online songs are not analysed (it would download each one an extra time): they get the plain crossfade.
        val following = p.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET }?.let { p.getMediaItemAt(it) }
        if (!onPhone(p.currentMediaItem) || !onPhone(following)) return null
        if (getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true || p.duration <= 0) return null
        return signature(p)
    }

    /** Reconciles duration becoming known, queue edits and settings while a track is already playing. */
    private fun refreshPhaseAnalysis(p: ExoPlayer) {
        // Never start or churn the MediaCodec decode + DSP while two decks are live: the transition window needs
        // every codec/audio resource, and an in-flight plan stays valid for the arm it was computed for.
        if (crossfader?.mixing == true) return
        val key = analysisKey(p)
        if (!phaseGate.update(key)) return
        phaseWorker.cancel(); phaseResult = null; phaseSignature = null
        if (key == null) return
        val generation = phaseGate.generation
        val out = p.currentMediaItem?.localConfiguration?.uri ?: return
        val nextIndex = p.nextMediaItemIndex
        if (nextIndex == androidx.media3.common.C.INDEX_UNSET) return
        val into = p.getMediaItemAt(nextIndex).localConfiguration?.uri ?: return
        val duration = p.duration
        val fade = Crossfader.seconds(this) * 1000L
        phaseWorker.request(key, { cancelled ->
            com.abhi.musicapp.analysis.TransitionAnalysis.analyze(applicationContext,out,into,duration,fade,cancelled)
        }) { result ->
            playbackHandler.post {
                if (destroyed || !phaseGate.accepts(key,generation) || exo !== p || analysisKey(p) != key) return@post
                phaseResult = result; phaseSignature = signature(p)
            }
        }
    }

    private val analysisReconcile = object : Runnable {
        override fun run() {
            if (destroyed) return
            exo?.let { p ->
                revalidateTailIdentity(p); refreshPhaseAnalysis(p)
                val md = p.currentMediaItem?.mediaMetadata
                if (!Session.state.value.video) Session.heard(android.os.SystemClock.elapsedRealtime(), p.isPlaying)
                if (!Session.state.value.video) ListenLog.tick(this@PlaybackService, android.os.SystemClock.elapsedRealtime(), p.isPlaying,
                    p.currentMediaItem?.mediaId?.toLongOrNull() ?: -1L, md?.title?.toString().orEmpty(), md?.artist?.toString().orEmpty())
                if (p.isPlaying) LastQueue.savePlace(this@PlaybackService, p.currentMediaItemIndex, p.currentPosition)
                // Skipping pauses would pull this phone ahead of its guests, so a party plays every second.
                val skip = SoundPrefs.skipSilence(this@PlaybackService) && !com.abhi.musicapp.party.PartyHost.state.value.live
                if (p.skipSilenceEnabled != skip) p.skipSilenceEnabled = skip
            }
            playbackHandler.postDelayed(this,1000L)
        }
    }

    /** Hidden, off by default: analyse the tempo of the NEXT queued local song in the background and cache it. Nothing audible uses it. */
    private fun prefetchNext(p: ExoPlayer) {
        if (!com.abhi.musicapp.analysis.TempoCache.prefetchEnabled(this)) return
        val pm = getSystemService(android.os.PowerManager::class.java)
        if (pm?.isPowerSaveMode == true || !onPhone(p.currentMediaItem)) return
        val next = p.nextMediaItemIndex
        if (next == androidx.media3.common.C.INDEX_UNSET) return
        val item = p.getMediaItemAt(next)
        if (!onPhone(item)) return
        val uri = item.localConfiguration?.uri ?: return
        val key = com.abhi.musicapp.analysis.TempoCache.keyFor(this, uri, item.mediaId)
        tempoPrefetcher.request(key.value, { cancelled -> com.abhi.musicapp.analysis.TempoCache.analyse(this, uri, key, cancelled) })
    }

    /** Same sink as the default, plus a pass-through tap that feeds the Player dial's frequency levels. Used for every player this service creates. */
    private fun buildPlayer(): ExoPlayer {
        val sound = SoundProcessor()
        val factory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        // PcmTap exists only when the build was invoked with -PpcmTap=true (the emulator transition smoke). Candidate
                        // APKs are built without it: no tap in the audio chain, no pref to arm, nothing restorable from a backup.
                        if (com.abhi.musicapp.BuildConfig.PCM_TAP) arrayOf(sound, AudioLevels.newProcessor(), PcmTap.newProcessor(context))
                        else arrayOf(sound, AudioLevels.newProcessor()),
                    )
                    .build()
        }
        return ExoPlayer.Builder(this, factory)
            .setHandleAudioBecomingNoisy(true) // headphones unplugged or Bluetooth gone: pause instead of playing out loud
            .setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK) // online songs keep loading with the screen off
            .build().also { p ->
                p.skipSilenceEnabled = SoundPrefs.skipSilence(this) && !com.abhi.musicapp.party.PartyHost.state.value.live
                p.addListener(object : androidx.media3.common.Player.Listener {
                    private var measuring = -1L
                    override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
                        val learned = sound.learnedGain
                        if (SoundProcessor.evenVolume && learned != null && measuring != -1L) SoundPrefs.keepGain(this@PlaybackService, measuring, learned)
                        measuring = item?.mediaId?.toLongOrNull() ?: -1L
                        sound.startTrack(SoundPrefs.knownGain(this@PlaybackService, measuring))
                    }
                    override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                        if (player !== exo) return
                        if (events.containsAny(androidx.media3.common.Player.EVENT_IS_PLAYING_CHANGED, androidx.media3.common.Player.EVENT_MEDIA_ITEM_TRANSITION, androidx.media3.common.Player.EVENT_MEDIA_METADATA_CHANGED)) {
                            showOnWidget()
                            if (player.currentMediaItem != null && player.playbackState != androidx.media3.common.Player.STATE_IDLE)
                                LastQueue.savePlace(this@PlaybackService, player.currentMediaItemIndex, player.currentPosition)
                        }
                    }
                })
            }
    }

    private fun showOnWidget() {
        val p = exo ?: return
        val md = p.currentMediaItem?.mediaMetadata ?: return
        com.abhi.musicapp.widget.PlayerWidget.show(this, p.currentMediaItem?.mediaId?.toLongOrNull() ?: -1L, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), p.isPlaying)
    }

    /** True for a song stored on the phone, false for one that streams. */
    private fun onPhone(item: androidx.media3.common.MediaItem?): Boolean = item?.localConfiguration?.uri?.scheme.let { it != "http" && it != "https" }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    private var stopWatchingOutputs: () -> Unit = {}

    override fun onDestroy() {
        stopWatchingOutputs()
        ListenLog.flush(this)
        libraryCallback?.close()
        destroyed = true; phaseGate.clear(); phaseWorker.shutdown(); tailWorker.shutdown(); phaseResult = null
        playbackHandler.removeCallbacksAndMessages(null)
        crossfader?.stop(); crossfader = null
        mediaSession?.let { session ->
            session.player.release()
            session.release()
        }
        mediaSession = null
        tempoPrefetcher.shutdown()
        exo = null
        super.onDestroy()
    }
}

