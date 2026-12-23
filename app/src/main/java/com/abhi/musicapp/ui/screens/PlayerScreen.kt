package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import com.abhi.musicapp.ui.tapOrHold
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.reducedMotion
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.playback.PlayerUiState
import com.abhi.musicapp.ui.components.TickDial
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite

/** The ring only starts a seek-drag beyond this fraction of the dial width from its centre; the centre disc (164dp of 301dp, radius 0.272) sits inside it, leaving a small dead band between the two. */
internal const val RING_DRAG_MIN_FRACTION = 0.34f
internal const val CENTRE_DISC_DP = 164f
internal const val DIAL_DP = 301f

/**
 * Source label slot on the Player. While a transition is actually running (a deck is armed or fading - the service-side Crossfader
 * state, not a guess) it replaces the source text with an Apple Music-style gradient "Mixing" whose dots cycle 1..2..3 like a loading
 * indicator for exactly the transition window. Reduced motion: static three dots. Fixtures (design snapshots, screenshot tests)
 * also draw the static three dots so they stay deterministic. Otherwise the slot is byte-identical to before.
 */
/** Render-test seam only: when non-null the Mixing label draws exactly this many dots (1..3) instead of animating. Never set by app code. */
internal var mixingDotsOverrideForRender: Int? = null
/** Render-test seam only: a preview palette for the Mixing gradient (the shipped palette is the default below). Never set by app code. */
internal var mixingPaletteForRender: List<androidx.compose.ui.graphics.Color>? = null

@Composable
private fun SourceOrMixing(mixing: Boolean, label: String, fontSize: androidx.compose.ui.unit.TextUnit, color: androidx.compose.ui.graphics.Color, animate: Boolean = true) {
    if (!mixing) { Text(label, fontSize = fontSize, fontWeight = FontWeight.Medium, color = color); return }
    val reduced = reducedMotion() || !animate
    var dots by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(3) }
    androidx.compose.runtime.LaunchedEffect(mixing, reduced) {
        if (reduced) { dots = 3; return@LaunchedEffect }
        while (true) { dots = dots % 3 + 1; kotlinx.coroutines.delay(450) }
    }
    Text(
        "Mixing" + ".".repeat(mixingDotsOverrideForRender ?: if (reduced) 3 else dots),
        fontSize = fontSize, fontWeight = FontWeight.Light, // lighter than the plain source label (his request, 17:27)
        // Merge into the surrounding text style so line height and spacing match the plain source label exactly (layout unchanged).
        style = androidx.compose.material3.LocalTextStyle.current.merge(androidx.compose.ui.text.TextStyle(
            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                mixingPaletteForRender ?: listOf(
                    androidx.compose.ui.graphics.Color(0xFFFF7A18), // warm orange lead, brand-adjacent
                    androidx.compose.ui.graphics.Color(0xFFFF2D95), // pink
                    androidx.compose.ui.graphics.Color(0xFF7A5CFF), // violet
                    androidx.compose.ui.graphics.Color(0xFF0A84FF), // blue
                ),
            ),
        )),
    )
}

internal fun formatMs(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

private fun formatTotal(ms: Long): String {
    val totalSec = if (ms <= 0) 0 else ms / 1000
    return "%02d:%02d".format(totalSec / 60, totalSec % 60)
}

/**
 * Player, measured from his Figma "Sleep concept- app exit in" frame (390x844,
 * captured at 68% zoom, positions divided by 0.678): header centre y~132,
 * dial 296dp centre y~327 with thin ticks and the orange cluster at the top,
 * source label y~537, title y~579, controls y~712 (light 58dp circles around
 * prev/next, 60dp play), bottom row y~785 (72dp circles). Not yet verified
 * pixel-exact. Focus glyph provisional (his pending decision).
 */
/** Fraction change for a drag around the dial centre: angle delta (wrapped to +-180 deg) / 360, clamped 0..1 so it never wraps from end to start. */
internal fun scrubFraction(start: Float, prevAngleDeg: Float, curAngleDeg: Float): Float {
    var d = curAngleDeg - prevAngleDeg
    while (d > 180f) d -= 360f
    while (d < -180f) d += 360f
    return (start + d / 360f).coerceIn(0f, 1f)
}

/** True when a seek-drag from [a] to [b] passes one of the dial's 24 anchor ticks (every 15 degrees) or reaches either end. */
internal fun dialNotchCrossed(a: Float, b: Float): Boolean {
    if (a == b) return false
    if ((b <= 0f && a > 0f) || (b >= 1f && a < 1f)) return true
    return kotlin.math.floor(a * 24f) != kotlin.math.floor(b * 24f)
}

/**
 * Where the dial lands after the finger lifts: the release point plus a short carry from the last ~100 ms of
 * movement, capped at 2% of the track, so a flick settles a little further on with some weight instead of stopping dead.
 */
internal fun releaseLanding(at: Float, samples: List<Pair<Long, Float>>): Float {
    if (samples.size < 2) return at
    val last = samples.last()
    val first = samples.firstOrNull { last.first - it.first <= 100 } ?: samples.first()
    val dt = (last.first - first.first).coerceAtLeast(1L) / 1000f
    val v = (last.second - first.second) / dt // fraction per second
    val carry = (v * 0.08f).coerceIn(-0.02f, 0.02f)
    return (at + carry).coerceIn(0f, 1f)
}

@Composable
fun PlayerScreen(onBack: () -> Unit, fixture: PlayerUiState? = null, initialOverlay: Int = 0, sourceLabel: String? = null, progressInFixture: Boolean = false, sleepPreview: com.abhi.musicapp.playback.SleepState? = null, fixtureLevels: FloatArray? = null, fixtureFlipped: Boolean? = null, fixtureRotation: Float? = null, fixtureBeat: Float? = null, onOpenEqualiser: () -> Unit = {}, onOpenGroupPlay: () -> Unit = {}, fixtureMuted: Boolean? = null, fixturePrefSpeaker: Boolean? = null) {
    // 0 none, 1 three-dots menu, 2 focus-mode popup, 3 output-device popup (Figma 'Song Page - menu', 'Song focus mode', 'Song Focus connected device').
    var overlay by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(initialOverlay) }
    var menuNote by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val live by PlayerManager.state.collectAsState()
    val state = fixture ?: live
    val rawProgress = if (state.durationMs > 0)
        state.positionMs.toFloat() / state.durationMs.toFloat() else 0f
    // Position arrives every 500ms; ease between ticks so the dial glides (instant when motion is reduced or on a fixture).
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Output devices (left corner) and the phone's sound mode (right corner). Re-read on connect/disconnect, on play/track
    // change and every 2 s while shown: routes and modes can change with no event (and after returning from DND settings).
    var outKind by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.abhi.musicapp.playback.OutputKind.UNKNOWN) }
    var outOptions by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(emptyList<com.abhi.musicapp.playback.AudioOutput.Option>()) }
    var soundMode by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.abhi.musicapp.playback.SoundMode.RING) }
    val refreshAudio: () -> Unit = {
        outOptions = com.abhi.musicapp.playback.AudioOutput.options(ctx)
        outKind = com.abhi.musicapp.playback.AudioOutput.active(ctx, outOptions)
        soundMode = com.abhi.musicapp.playback.SoundModes.current(ctx)
    }
    if (fixture == null) {
        androidx.compose.runtime.DisposableEffect(Unit) {
            refreshAudio()
            val un = com.abhi.musicapp.playback.AudioOutput.register(ctx) { refreshAudio() }
            onDispose { un() }
        }
        androidx.compose.runtime.LaunchedEffect(state.isPlaying, state.mediaId) { refreshAudio() }
        androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); refreshAudio() } }
    }
    val outLabel = when (outKind) {
        com.abhi.musicapp.playback.OutputKind.SPEAKER -> "Audio output: phone speaker"
        com.abhi.musicapp.playback.OutputKind.PHONE -> "Audio output: phone earpiece"
        com.abhi.musicapp.playback.OutputKind.WIRED_HEADPHONES -> "Audio output: wired headphones"
        com.abhi.musicapp.playback.OutputKind.BLUETOOTH -> "Audio output: Bluetooth"
        com.abhi.musicapp.playback.OutputKind.USB -> "Audio output: USB audio"
        else -> "Audio output"
    }
    val outputItems: List<com.abhi.musicapp.ui.components.RailItem> = if (fixture != null) listOf(
        com.abhi.musicapp.ui.components.RailItem("speaker", com.abhi.musicapp.ui.components.outputIcon(com.abhi.musicapp.playback.OutputKind.SPEAKER), "Speaker", fixturePrefSpeaker != false),
        com.abhi.musicapp.ui.components.RailItem("wired", com.abhi.musicapp.ui.components.outputIcon(com.abhi.musicapp.playback.OutputKind.WIRED_HEADPHONES), "Wired", fixturePrefSpeaker == false),
    ) else {
        val sel = com.abhi.musicapp.playback.AudioOutput.selectedId
        val activeId = sel ?: outOptions.firstOrNull { it.kind == outKind }?.id
        outOptions.map { com.abhi.musicapp.ui.components.RailItem(it.id.toString(), com.abhi.musicapp.ui.components.outputIcon(it.kind), it.label, it.id == activeId) }
    }
    val shownOutKind = if (fixture != null) (if (fixturePrefSpeaker == false) com.abhi.musicapp.playback.OutputKind.WIRED_HEADPHONES else com.abhi.musicapp.playback.OutputKind.SPEAKER) else outKind
    val modeItems = com.abhi.musicapp.playback.SoundMode.entries.map { com.abhi.musicapp.ui.components.RailItem(it.name, com.abhi.musicapp.ui.components.soundModeIcon(it), com.abhi.musicapp.ui.components.soundModeLabel(it), it == soundMode) }
    val pickOutput: (com.abhi.musicapp.ui.components.RailItem) -> Unit = { item ->
        if (fixture == null) { com.abhi.musicapp.playback.AudioOutput.select(outOptions.firstOrNull { it.id.toString() == item.key }); refreshAudio() }
    }
    val pickMode: (com.abhi.musicapp.ui.components.RailItem) -> Unit = { item ->
        if (fixture == null) {
            val ok = com.abhi.musicapp.playback.SoundModes.set(ctx, com.abhi.musicapp.playback.SoundMode.valueOf(item.key))
            refreshAudio()
            if (!ok) { menuNote = "To use Silent or Do Not Disturb, allow Do Not Disturb access for this app in the screen that just opened, then pick again."; overlay = 7 } else overlay = 0
        } else overlay = 0
    }
    var lastAng by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var ringDrag by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var flipped by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var scrub by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    // After release the dial holds the chosen spot until playback reports it (position arrives every 500 ms),
    // so it never snaps back to the old time first.
    var seekHold by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    var settling by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val dialTarget = scrub ?: seekHold ?: rawProgress
    val dialAnimated = fixture == null && !reducedMotion()
    val dialAnim = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(rawProgress) }
    androidx.compose.runtime.LaunchedEffect(rawProgress) { val h = seekHold; if (h != null && kotlin.math.abs(rawProgress - h) < 0.015f) seekHold = null }
    androidx.compose.runtime.LaunchedEffect(seekHold) { if (seekHold != null) { kotlinx.coroutines.delay(1500); seekHold = null } }
    androidx.compose.runtime.LaunchedEffect(dialTarget, scrub != null) {
        when {
            !dialAnimated || scrub != null -> dialAnim.snapTo(dialTarget) // the finger leads: no easing while touching
            settling -> { dialAnim.animateTo(dialTarget, androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 160f)); settling = false }
            else -> dialAnim.animateTo(dialTarget, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    val progress = if (!dialAnimated || scrub != null) dialTarget else dialAnim.value
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // Seek-drag velocity (fraction per second) from the last moves, for the release carry.
    val dragSamples = androidx.compose.runtime.remember { ArrayDeque<Pair<Long, Float>>() }
    val circle = com.abhi.musicapp.ui.theme.SurfaceSoft
    // Audio-reactive ticks: analysis runs only while this screen is shown and a song plays; eased so ticks rise fast and fall slowly. Reduced motion keeps ticks fixed.
    val reduced = reducedMotion()
    val frame = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val shown = androidx.compose.runtime.remember { FloatArray(com.abhi.musicapp.playback.LEVEL_BANDS) }
    val beatBox = androidx.compose.runtime.remember { FloatArray(1) }
    val live2 = fixture == null && state.isPlaying && !reduced
    androidx.compose.runtime.DisposableEffect(live2) {
        com.abhi.musicapp.playback.AudioLevels.setEnabled(live2)
        onDispose { com.abhi.musicapp.playback.AudioLevels.setEnabled(false) }
    }
    androidx.compose.runtime.LaunchedEffect(live2) {
        if (!live2) { shown.fill(0f); beatBox[0] = 0f; repeat(90) { androidx.compose.runtime.withFrameNanos { }; frame.longValue++ }; return@LaunchedEffect } // keep drawing about 1.5 s so the blob can glide back to its circle
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            val t = com.abhi.musicapp.playback.AudioLevels.bands
            for (i in shown.indices) { val v = t[i]; shown[i] = if (v > shown[i]) shown[i] + (v - shown[i]) * 0.6f else shown[i] * 0.88f }
            val tb = com.abhi.musicapp.playback.AudioLevels.beat
            beatBox[0] = if (tb > beatBox[0]) tb else beatBox[0] * 0.85f
            frame.longValue++
        }
    }
    val levelsFn: (() -> FloatArray?)? = if (fixtureLevels != null) ({ fixtureLevels }) else if (fixture == null && !reduced) ({ frame.longValue; shown }) else null

    val mono = com.abhi.musicapp.ui.theme.GeistMono // Figma: Geist Mono (not bundled until licence check)
    // Absolute layout from exact Design-panel reads (390x844 frame, see DECISIONS.md 02:40).
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // Reference viewport is 390x844. Shorter areas (system bars, small phones): the top group stays
        // anchored to the top, the title/controls/bottom group anchors to the bottom, and the dial group scales
        // down only if the two would collide. At 844dp this is identical to the Figma positions.
        val shrink = (844.dp - maxHeight).coerceAtLeast(0.dp)
        val dialScale = ((338f - shrink.value) / 301f).coerceIn(0.5f, 1f)
        val sleep by com.abhi.musicapp.playback.SleepTimer.state.collectAsState()
        val sleepNow by com.abhi.musicapp.playback.SleepTimer.nowMs.collectAsState()
        val sleepShown = sleepPreview ?: if (fixture == null) sleep else com.abhi.musicapp.playback.SleepState.Off
        val sleepOn = sleepShown != com.abhi.musicapp.playback.SleepState.Off
        val sleepStrip: @Composable () -> Unit = {
            SleepTimerBar(sleepShown, sleepNow, reduced, cancel = if (fixture == null && sleepPreview == null) ({ com.abhi.musicapp.playback.SleepTimer.cancel() }) else null)
        }
        // Header eases down under the strip instead of jumping (Figma: header at y 46, at y 96 with the strip).
        val headerY by androidx.compose.animation.core.animateDpAsState(if (sleepOn) 96.dp else 46.dp,
            if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(com.abhi.musicapp.ui.MotionSpec.SHEET_IN_MS, easing = com.abhi.musicapp.ui.MotionSpec.EnterEasing), label = "headerY")
        val landscape = maxWidth > maxHeight
        // The gesture below is set up once; it must read the song's current position and length, not the values from
        // when it was set up (that made every drag start from the song's first second and jump back to the start).
        val liveProgress by androidx.compose.runtime.rememberUpdatedState(rawProgress)
        val liveDuration by androidx.compose.runtime.rememberUpdatedState(state.durationMs)
        val seekMod: Modifier = Modifier            .pointerInput(fixture == null && state.durationMs > 0) {
                if (fixture != null || state.durationMs <= 0) return@pointerInput
                // DJ-style scrub: drag around the dial; time and ticks follow the finger, the seek is applied on release.
                // Relative to where the finger lands (no jump), clamped at start/end (no wrap).
                fun ang(o: androidx.compose.ui.geometry.Offset) = Math.toDegrees(kotlin.math.atan2((o.y - size.height / 2f).toDouble(), (o.x - size.width / 2f).toDouble())).toFloat()
                detectDragGestures(
                    onDragStart = { o ->
                        ringDrag = kotlin.math.hypot((o.x - size.width / 2f).toDouble(), (o.y - size.height / 2f).toDouble()) > size.width * RING_DRAG_MIN_FRACTION
                        if (ringDrag) {
                            scrub = seekHold ?: liveProgress; lastAng = ang(o); dragSamples.clear(); seekHold = null
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) // grab
                        }
                    },
                    onDrag = { change, _ ->
                        if (ringDrag) {
                            change.consume()
                            val before = scrub ?: liveProgress
                            val a = ang(change.position)
                            val now = scrubFraction(before, lastAng, a)
                            scrub = now; lastAng = a
                            dragSamples.addLast(change.uptimeMillis to now); while (dragSamples.size > 6) dragSamples.removeFirst()
                            if (dialNotchCrossed(before, now)) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        scrub?.let { at ->
                            val landing = releaseLanding(at, dragSamples.toList())
                            seekHold = landing; settling = true
                            PlayerManager.seekTo((landing * liveDuration).toLong())
                        }
                        scrub = null
                    },
                    onDragCancel = { scrub = null },
                )
            }
            .semantics { if (state.durationMs > 0) { progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(rawProgress, 0f..1f); setProgress("Seek") { v -> PlayerManager.seekTo((v.coerceIn(0f, 1f) * state.durationMs).toLong()); true } } }
        val queueUp by androidx.compose.animation.core.animateFloatAsState(
            if (overlay == 8) 1f else 0f,
            if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(
                if (overlay == 8) com.abhi.musicapp.ui.MotionSpec.SHEET_IN_MS else com.abhi.musicapp.ui.MotionSpec.SHEET_OUT_MS,
                easing = com.abhi.musicapp.ui.MotionSpec.EnterEasing),
            label = "queueUp",
        )
        if (!landscape) Box(Modifier.fillMaxSize().graphicsLayer {
            // The player stays where it is and settles back a little under the sheet: same screen, new layer.
            val k = queueUp
            scaleX = 1f - 0.035f * k; scaleY = 1f - 0.035f * k
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.32f)
            translationY = -10.dp.toPx() * k
        }) {
        androidx.compose.animation.AnimatedVisibility(sleepOn, Modifier.offset(23.dp, 46.dp),
            enter = if (reduced) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 80)) + androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(com.abhi.musicapp.ui.MotionSpec.SHEET_IN_MS, easing = com.abhi.musicapp.ui.MotionSpec.EnterEasing)) { -it / 2 },
            exit = if (reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) + androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(com.abhi.musicapp.ui.MotionSpec.SHEET_OUT_MS, easing = com.abhi.musicapp.ui.MotionSpec.ExitEasing)) { -it / 2 },
        ) { sleepStrip() }
        Row(
            modifier = Modifier.offset(26.dp, headerY).size(344.dp, 37.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Playlist", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkBlack,
                modifier = Modifier.weight(1f).clickable(onClick = onBack))
            // Group play status where the host actually is (the player), not only on the Group play screen.
            val party by com.abhi.musicapp.party.PartyHost.state.collectAsState()
            val partyGuest by com.abhi.musicapp.party.PartyGuest.state.collectAsState()
            val partyLabel = when {
                fixture != null -> null
                party.live -> "Party · ${party.listeners}"
                partyGuest !is com.abhi.musicapp.party.PartyGuest.State.Idle -> "In a party"
                else -> null
            }
            if (partyLabel != null) {
                Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(com.abhi.musicapp.ui.theme.Panel)
                    .clickable(onClick = onOpenGroupPlay).padding(horizontal = 10.dp, vertical = 6.dp).testTag("partyPill"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Orangs))
                    androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                    Text(partyLabel, fontFamily = com.abhi.musicapp.ui.theme.GeistMono, fontSize = 12.sp, color = InkBlack)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
            }
            Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_more), contentDescription = "Menu", tint = InkBlack,
                modifier = Modifier.clickable { overlay = if (overlay == 1) 0 else 1 })
        }
        TickDial(progress = progress, modifier = Modifier.offset(48.dp, 135.dp).size(301.dp).then(seekMod)
            .graphicsLayer { scaleX = dialScale; scaleY = dialScale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f) }, ticks = 48, pointer = true, showProgress = fixture == null || progressInFixture, levels = levelsFn) {}
        com.abhi.musicapp.ui.components.CentreDisc(
            flipped = fixtureFlipped ?: flipped, onFlip = { if (fixture == null) flipped = !flipped }, onTap = { if (fixture == null) PlayerManager.togglePlayPause() },
            time = formatMs((scrub ?: seekHold)?.let { (it * state.durationMs).toLong() } ?: state.positionMs), total = formatTotal(state.durationMs),
            mono = mono, levels = levelsFn, beat = if (fixtureBeat != null) ({ fixtureBeat }) else ({ beatBox[0] }), tick = if (fixtureLevels == null && fixture == null && !reduced) frame else null,
            reducedMotion = reduced, isPlaying = state.isPlaying, fixtureRotation = fixtureRotation,
            modifier = Modifier.offset(116.5.dp, 135.dp + 150.5.dp * dialScale - 82.dp).size(164.dp).graphicsLayer { scaleX = dialScale; scaleY = dialScale },
        )
        Column(
            modifier = Modifier.offset(23.5.dp, (489.dp - shrink)).width(344.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SourceOrMixing(state.mixing, sourceLabel ?: if (fixture != null) "[Playlist/Source]" else sourceOf(state.mediaId), 16.sp, GrayText, animate = fixture == null)
            Text(
                if (state.hasTrack) state.title else "Nothing playing",
                fontSize = 32.sp, fontWeight = FontWeight.Medium, color = InkBlack,
                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, letterSpacing = (-0.8).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            )
        }
        Row(
            modifier = Modifier.offset(89.dp, (659.dp - shrink)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.pressScale().size(63.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.FigmaWhite)
                    .tapOrHold({ PlayerManager.previous() }, { PlayerManager.startSeekHold(-1) }, { PlayerManager.stopSeekHold() })
                    .semantics { onClick("Previous track") { PlayerManager.previous(); true } },
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_previous), contentDescription = "Previous", tint = InkBlack) }
            com.abhi.musicapp.ui.components.PlayPauseButton(state.isPlaying, { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); PlayerManager.togglePlayPause() }, reducedMotion = reduced)
            Box(
                modifier = Modifier.pressScale().size(63.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.FigmaWhite)
                    .tapOrHold({ PlayerManager.next() }, { PlayerManager.startSeekHold(1) }, { PlayerManager.stopSeekHold() })
                    .semantics { onClick("Next track") { PlayerManager.next(); true } },
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_next), contentDescription = "Next", tint = InkBlack) }
        }
        Row(
            modifier = Modifier.offset(139.dp, (757.dp - shrink)).width(112.dp).heightIn(min = 24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { if (fixture == null) overlay = 8 },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_queue), contentDescription = null, tint = GrayText)
            Text("Queue", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, softWrap = false)
        }

        }
        if (landscape) LandscapeBody(state, progress, seekMod, levelsFn, fixture, fixtureFlipped, flipped, { flipped = !flipped }, scrub ?: seekHold, mono, beatBox, fixtureBeat, frame, fixtureLevels, reduced, fixtureRotation, sourceLabel, sleepOn, sleepStrip, com.abhi.musicapp.ui.components.outputIcon(shownOutKind), outLabel, overlay, { overlay = it }, onBack, progressInFixture, outputItems, modeItems, { pickOutput(it); overlay = 0 }, pickMode, com.abhi.musicapp.ui.components.soundModeIcon(soundMode))
        val sheet = com.abhi.musicapp.ui.theme.Palette.sheet // estimated popup fill
        val pill = com.abhi.musicapp.ui.theme.GrayLight
        if (overlay != 0) Box(Modifier.fillMaxSize().clickable(indication = null, interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { overlay = 0 })
        if (!landscape) {
            // Corner rails: each opens upward from its 72dp button; the bottom edge stays at the Figma position (y 726..798).
            val bottom = 798.dp - shrink
            com.abhi.musicapp.ui.components.RailCapsule(outputItems, open = overlay == 3, closedIcon = com.abhi.musicapp.ui.components.outputIcon(shownOutKind), closedLabel = outLabel,
                onToggle = { overlay = if (overlay == 3) 0 else 3 }, onPick = { item -> pickOutput(item); overlay = 0 }, reducedMotion = reduced,
                modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(19.dp.roundToPx(), (bottom - com.abhi.musicapp.ui.components.railHeight(outputItems.size)).roundToPx()) })
            com.abhi.musicapp.ui.components.RailCapsule(modeItems, open = overlay == 2, closedIcon = com.abhi.musicapp.ui.components.soundModeIcon(soundMode), closedLabel = "Sound mode: " + com.abhi.musicapp.ui.components.soundModeLabel(soundMode),
                onToggle = { overlay = if (overlay == 2) 0 else 2 }, onPick = { item -> pickMode(item) }, reducedMotion = reduced,
                openIcon = com.abhi.musicapp.R.drawable.hi_close,
                modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(298.dp.roundToPx(), (bottom - com.abhi.musicapp.ui.components.railHeight(modeItems.size)).roundToPx()) })
        }
        if (overlay == 1) Column((if (landscape) Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 24.dp).heightIn(max = maxHeight - 64.dp).verticalScroll(rememberScrollState()) else Modifier.offset(134.dp, 94.dp)).width(232.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(sheet)) {
            // Play mode: four icon buttons in one row (how the list plays), styled like the theme picker.
            val modes by PlayerManager.modes.collectAsState()
            val current = if (fixture != null) PlayerManager.PlayMode.IN_ORDER else PlayerManager.playModeOf(modes)
            Row(Modifier.fillMaxWidth().padding(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Panel).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(
                    Triple(PlayerManager.PlayMode.IN_ORDER, com.abhi.musicapp.R.drawable.hi_queue, "Play in order"),
                    Triple(PlayerManager.PlayMode.REPEAT_ALL, com.abhi.musicapp.R.drawable.hi_repeat, "Repeat all"),
                    Triple(PlayerManager.PlayMode.REPEAT_ONE, com.abhi.musicapp.R.drawable.hi_repeat_one, "Repeat one"),
                    Triple(PlayerManager.PlayMode.SHUFFLE, com.abhi.musicapp.R.drawable.hi_shuffle, "Shuffle"),
                ).forEach { (m, icon, label) ->
                    val on = m == current
                    Box(Modifier.weight(1f).height(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .background(if (on) com.abhi.musicapp.ui.theme.SelectedFill else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(onClickLabel = label) { if (fixture == null) PlayerManager.setPlayMode(m) }
                        .semantics { contentDescription = label; selected = on }.testTag("playmode_$label"),
                        contentAlignment = Alignment.Center) {
                        Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null, tint = if (on) com.abhi.musicapp.ui.theme.OnSelected else InkBlack, modifier = Modifier.size(18.dp))
                    }
                }
            }
            // All eight entries are wired to real behaviour. "Delete" means remove-from-library only (Recycle Bin): the audio file is never touched.
            listOf("Sleep Time", "Add to playlist", "Share", "Speed", "Remove from library", "Equaliser", "Lyrics", "Group play").filter { it != "Remove from library" || !com.abhi.musicapp.online.OnlineTracks.isOnline(state.mediaId) }.forEach { t ->
                val off = false
                Row(Modifier.fillMaxWidth().height(if (landscape) 40.dp else 51.dp).testTag("menu_" + t).then(if (off) Modifier else Modifier.clickable {
                    overlay = if (fixture != null) 0 else when (t) {
                        "Sleep Time" -> 5
                        "Add to playlist" -> 4
                        "Speed" -> 6
                        "Share" -> { shareCurrent(ctx, state.mediaId, state.title); 0 }
                        "Remove from library" -> 10
                        "Lyrics" -> 9
                        "Equaliser" -> { onOpenEqualiser(); 0 }
                        "Group play" -> { onOpenGroupPlay(); 0 }
                        else -> 0
                    }
                }).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val glyph = when (t) {
                        "Sleep Time" -> com.abhi.musicapp.R.drawable.hi_sleep; "Add to playlist" -> com.abhi.musicapp.R.drawable.hi_playlist_add; "Share" -> com.abhi.musicapp.R.drawable.hi_share; "Speed" -> com.abhi.musicapp.R.drawable.hi_speed
                        "Remove from library" -> com.abhi.musicapp.R.drawable.hi_delete; "Equaliser" -> com.abhi.musicapp.R.drawable.hi_equaliser
                        "Group play" -> com.abhi.musicapp.R.drawable.hi_group; else -> com.abhi.musicapp.R.drawable.hi_lyrics
                    }
                    Icon(androidx.compose.ui.res.painterResource(glyph), contentDescription = null, tint = if (off) pill else InkBlack, modifier = Modifier.size(18.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                    Text(t, fontSize = 13.sp, color = if (off) com.abhi.musicapp.ui.theme.GrayText.copy(alpha = 0.6f) else InkBlack)
                }
            }
        }
        if (overlay == 5) SleepTimerSheet { overlay = 0 }
        if (overlay == 6) SpeedSheet { overlay = 0 }
        QueueSheet(visible = overlay == 8) { overlay = 0 }
        if (overlay == 9) LyricsSheet(state.mediaId, state.title, state.artist, state.durationMs) { overlay = 0 }
        if (overlay == 7) Box(Modifier.align(Alignment.Center).padding(horizontal = 40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(sheet).padding(20.dp)) {
            Text(menuNote, fontSize = 14.sp, color = InkBlack)
        }
        // Remove-from-library confirmation. Scope is stated plainly: the file stays on the phone, only this app stops showing the song.
        if (overlay == 10) Box(Modifier.align(Alignment.Center).padding(horizontal = 40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(sheet).padding(20.dp)) {
            Column {
                Text("Remove from library?", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkBlack)
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                Text("\"" + state.title + "\" stops showing in this app. The file stays on your phone untouched. Restore it anytime from Settings > Recycle Bin.", fontSize = 13.sp, color = InkBlack)
                androidx.compose.foundation.layout.Spacer(Modifier.height(14.dp))
                Row {
                    Text("Remove", fontSize = 14.sp, color = Orangs, modifier = Modifier.clickable(enabled = state.mediaId >= 0) {
                        com.abhi.musicapp.library.BinStore(ctx).add(state.mediaId)
                        menuNote = "Removed from the library. The file is untouched; restore it from Settings > Recycle Bin."
                        overlay = 7
                    })
                    androidx.compose.foundation.layout.Spacer(Modifier.width(24.dp))
                    Text("Cancel", fontSize = 14.sp, color = InkBlack, modifier = Modifier.clickable { overlay = 0 })
                }
            }
        }
        if (overlay == 4) AddToPlaylistSheet(state.mediaId) { overlay = 0 } // shipped path only (menu sets 4 only when fixture == null)
    }
}

/** Share the current audio file through the Android share sheet. Sends only the file reference he picks a target for. */
/** Where the playing song comes from: this phone, or the online service it streams from. */
internal fun sourceOf(mediaId: Long): String = com.abhi.musicapp.online.OnlineTracks.get(mediaId)?.source?.label ?: "Local music"

internal fun shareCurrent(ctx: android.content.Context, mediaId: Long, title: String) {
    // An online song is shared as a link to its page, never as an address that could carry a server login.
    com.abhi.musicapp.online.OnlineTracks.get(mediaId)?.let { t ->
        val page = t.pageUrl ?: return
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${t.title} by ${t.artist}\n$page")
        ctx.startActivity(android.content.Intent.createChooser(send, "Share song").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return
    }
    if (mediaId < 0) return
    val uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "audio/*"; putExtra(android.content.Intent.EXTRA_STREAM, uri); putExtra(android.content.Intent.EXTRA_TITLE, title)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(android.content.Intent.createChooser(send, "Share song").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun LandscapeBody(
    state: PlayerUiState, progress: Float, seekMod: Modifier, levelsFn: (() -> FloatArray?)?, fixture: PlayerUiState?,
    fixtureFlipped: Boolean?, flipped: Boolean, onFlip: () -> Unit, scrub: Float?, mono: FontFamily, beatBox: FloatArray, fixtureBeat: Float?,
    frame: androidx.compose.runtime.MutableLongState, fixtureLevels: FloatArray?, reduced: Boolean, fixtureRotation: Float?, sourceLabel: String?,
    sleepOn: Boolean, sleepStrip: @Composable () -> Unit, @androidx.annotation.DrawableRes outIcon: Int, outLabel: String,
    overlay: Int, setOverlay: (Int) -> Unit, onBack: () -> Unit,
    progressInFixture: Boolean,
    outputItems: List<com.abhi.musicapp.ui.components.RailItem>, modeItems: List<com.abhi.musicapp.ui.components.RailItem>, pickOutput: (com.abhi.musicapp.ui.components.RailItem) -> Unit, pickMode: (com.abhi.musicapp.ui.components.RailItem) -> Unit,
    @androidx.annotation.DrawableRes modeIcon: Int,
) {
    val circle = com.abhi.musicapp.ui.theme.SurfaceSoft
    val sheet = com.abhi.musicapp.ui.theme.Palette.sheet
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = (maxHeight - 32.dp).coerceAtLeast(120.dp)
        val sc = side.value / DIAL_DP
        Row(Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            // Left: the same dial and coin-flip centre as portrait, scaled to the available height.
            Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                TickDial(progress = progress, modifier = Modifier.requiredSize(DIAL_DP.dp).graphicsLayer { scaleX = sc; scaleY = sc }.then(seekMod),
                    ticks = 48, pointer = true, showProgress = fixture == null || progressInFixture, levels = levelsFn) {}
                com.abhi.musicapp.ui.components.CentreDisc(
                    flipped = fixtureFlipped ?: flipped, onFlip = { if (fixture == null) onFlip() }, onTap = { if (fixture == null) PlayerManager.togglePlayPause() },
                    time = formatMs(if (scrub != null) (scrub * state.durationMs).toLong() else state.positionMs), total = formatTotal(state.durationMs),
                    mono = mono, levels = levelsFn, beat = if (fixtureBeat != null) ({ fixtureBeat }) else ({ beatBox[0] }),
                    tick = if (fixtureLevels == null && fixture == null && !reduced) frame else null,
                    reducedMotion = reduced, isPlaying = state.isPlaying, fixtureRotation = fixtureRotation,
                    modifier = Modifier.requiredSize(CENTRE_DISC_DP.dp).graphicsLayer { scaleX = sc; scaleY = sc },
                )
            }
            // Right: header, song details, transport, bottom actions.
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 28.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    if (sleepOn) { Box(Modifier.padding(bottom = 8.dp)) { sleepStrip() } }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Playlist", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.weight(1f).clickable(onClick = onBack))
                        Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_more), contentDescription = "Menu", tint = InkBlack, modifier = Modifier.clickable { setOverlay(if (overlay == 1) 0 else 1) })
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SourceOrMixing(state.mixing, sourceLabel ?: if (fixture != null) "[Playlist/Source]" else sourceOf(state.mediaId), 15.sp, GrayText, animate = fixture == null)
                    Text(if (state.hasTrack) state.title else "Nothing playing", fontSize = 28.sp, fontWeight = FontWeight.Medium, color = InkBlack,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, letterSpacing = (-0.6).sp)
                    Text(formatMs(state.positionMs) + " / " + formatMs(state.durationMs), fontSize = 14.sp, color = GrayText, fontFamily = mono)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.pressScale().size(56.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.FigmaWhite)
                        .tapOrHold({ PlayerManager.previous() }, { PlayerManager.startSeekHold(-1) }, { PlayerManager.stopSeekHold() })
                        .semantics { onClick("Previous track") { PlayerManager.previous(); true } }, contentAlignment = Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_previous), contentDescription = "Previous", tint = InkBlack) }
                    com.abhi.musicapp.ui.components.PlayPauseButton(state.isPlaying, { PlayerManager.togglePlayPause() }, size = 56.dp, glyph = 16.dp, reducedMotion = reduced)
                    Box(Modifier.pressScale().size(56.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.FigmaWhite)
                        .tapOrHold({ PlayerManager.next() }, { PlayerManager.startSeekHold(1) }, { PlayerManager.stopSeekHold() })
                        .semantics { onClick("Next track") { PlayerManager.next(); true } }, contentAlignment = Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_next), contentDescription = "Next", tint = InkBlack) }
                }
                Column {
                    if (overlay == 2 || overlay == 3) {
                        val left = overlay == 3
                        // Same choices as portrait, laid out as a row above the corner buttons.
                        Row(Modifier.padding(bottom = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(sheet).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            (if (left) outputItems else modeItems).forEach { item ->
                                Box(Modifier.size(44.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.Raised)
                                    .then(if (item.selected) Modifier.border(1.5.dp, com.abhi.musicapp.ui.theme.Orangs, CircleShape) else Modifier)
                                    .clickable(onClickLabel = item.label) { if (left) pickOutput(item) else pickMode(item) }, contentAlignment = Alignment.Center) {
                                    Icon(androidx.compose.ui.res.painterResource(item.icon), contentDescription = item.label, tint = if (item.selected) com.abhi.musicapp.ui.theme.Orangs else InkBlack, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Box(Modifier.pressScale().size(52.dp).clip(CircleShape).background(circle).clickable { setOverlay(if (overlay == 3) 0 else 3) }, contentAlignment = Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(outIcon), contentDescription = outLabel, tint = InkBlack, modifier = Modifier.size(22.dp)) }
                        Row(Modifier.heightIn(min = 24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { if (fixture == null) setOverlay(8) }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_queue), contentDescription = null, tint = InkBlack)
                            Text("Queue", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, softWrap = false)
                        }
                        Box(Modifier.pressScale().size(52.dp).clip(CircleShape).background(circle).clickable { setOverlay(if (overlay == 2) 0 else 2) }, contentAlignment = Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(modeIcon), contentDescription = "Sound mode", tint = InkBlack, modifier = Modifier.size(22.dp)) }
                    }
                }
            }
        }
    }
}
