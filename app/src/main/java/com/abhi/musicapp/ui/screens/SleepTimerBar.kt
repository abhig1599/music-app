package com.abhi.musicapp.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.playback.SleepState
import com.abhi.musicapp.playback.SleepTimer
import com.abhi.musicapp.playback.exitSecondsLeft
import com.abhi.musicapp.playback.sleepFraction
import com.abhi.musicapp.ui.MotionSpec
import com.abhi.musicapp.ui.components.AppExitPill
import com.abhi.musicapp.ui.components.SleepStrip

private fun variant(s: SleepState) = when (s) { is SleepState.Counting -> 0; is SleepState.FinishingSong -> 1; is SleepState.Exiting -> 2; else -> -1 }

/**
 * The sleep-timer strip in whichever of its three Figma states applies (counting / time-up / app exit in). Moving
 * between states cross-fades in place; the counting strip and the exit pill can cancel the timer.
 */
@Composable
fun SleepTimerBar(state: SleepState, now: Long, reducedMotion: Boolean = false, cancel: (() -> Unit)? = { SleepTimer.cancel() }) {
    AnimatedContent(
        targetState = state,
        contentKey = { variant(it) },
        transitionSpec = {
            if (reducedMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (fadeIn(tween(160, delayMillis = 30)) + scaleIn(tween(260, easing = MotionSpec.EnterEasing), initialScale = 0.96f)) togetherWith fadeOut(tween(140))
        },
        contentAlignment = Alignment.Center,
        label = "sleepVariant",
    ) { sl ->
        when (sl) {
            is SleepState.Counting -> {
                val remain = sl.endAtMs - now
                val frac = sleepFraction(sl.totalMs, sl.endAtMs, now)
                SleepStrip(clockText(sl.totalMs - remain), clockText(sl.totalMs), orangeCluster = true, orangeIndex = kotlin.math.round(frac * 24f).toInt(), onCancel = cancel)
            }
            is SleepState.FinishingSong -> SleepStrip(clockText(sl.totalMs), null, timeUp = true)
            is SleepState.Exiting -> AppExitPill(exitSecondsLeft(sl.deadlineMs, now), cancel)
            else -> {}
        }
    }
}

/**
 * App-wide host: once a sleep timer is set, its strip sits at the top of every screen (the player shows its own in
 * the Figma position). It slides open from the top and the page eases down under it; it closes the same way.
 */
@Composable
fun GlobalSleepBar(visibleHere: Boolean, reducedMotion: Boolean) {
    val state by SleepTimer.state.collectAsState()
    val now by SleepTimer.nowMs.collectAsState()
    // Keep drawing the last state while the strip closes, so it does not empty out before it is gone.
    val last = remember { arrayOf<SleepState>(SleepState.Off) }
    if (state != SleepState.Off) last[0] = state
    AnimatedVisibility(
        visible = visibleHere && state != SleepState.Off,
        enter = if (reducedMotion) fadeIn(tween(0)) else expandVertically(tween(MotionSpec.SHEET_IN_MS, easing = MotionSpec.EnterEasing), expandFrom = Alignment.Top) + fadeIn(tween(160, delayMillis = 30)),
        exit = if (reducedMotion) fadeOut(tween(0)) else shrinkVertically(tween(MotionSpec.SHEET_OUT_MS, easing = MotionSpec.ExitEasing), shrinkTowards = Alignment.Top) + fadeOut(tween(140)),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            SleepTimerBar(if (state != SleepState.Off) state else last[0], now, reducedMotion)
        }
    }
}
