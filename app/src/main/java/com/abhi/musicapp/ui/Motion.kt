package com.abhi.musicapp.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * Motion helpers (native Compose, no extra library). Motion is fluid and interruptible (springs, not fixed
 * durations) and respects the system "Remove animations" / animator-duration-scale 0 setting.
 */
@Composable
fun reducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Timing rule for the whole app: the response is never slow, the settle can take its time.
 * Tap feedback lands in [TAP_MS]; sheets travel in [SHEET_IN_MS]/[SHEET_OUT_MS]; list rows follow [ROW_STAGGER_MS] apart.
 */
object MotionSpec {
    const val TAP_MS = 100
    const val SHEET_IN_MS = 220
    const val SHEET_OUT_MS = 170
    const val ROW_STAGGER_MS = 15
    /** Rows that stagger in; later rows arrive with the last of these. */
    const val STAGGERED_ROWS = 5
    /** Ease used for anything that enters: fast start, long soft landing. */
    val EnterEasing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** Ease used for anything that leaves: gentle start, quick finish. */
    val ExitEasing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}

/** Press feedback: the element sinks to [pressedScale] within [MotionSpec.TAP_MS] and returns without overshoot. Does not consume touches. */
fun Modifier.pressScale(pressedScale: Float = 0.94f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val reduce = reducedMotion()
    val s by animateFloatAsState(
        targetValue = if (pressed && !reduce) pressedScale else 1f,
        animationSpec = if (pressed) androidx.compose.animation.core.tween(MotionSpec.TAP_MS, easing = MotionSpec.EnterEasing)
            else spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                waitForUpOrCancellation()
                pressed = false
            }
        }
}

/**
 * Tap runs [onTap]; holding for 350 ms starts [onHoldStart] and releasing (or the touch being cancelled, or the
 * view leaving the screen) runs [onHoldEnd]. A hold never also counts as a tap.
 */
fun Modifier.tapOrHold(onTap: () -> Unit, onHoldStart: () -> Unit, onHoldEnd: () -> Unit): Modifier = composed {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tap = androidx.compose.runtime.rememberUpdatedState(onTap)
    val start = androidx.compose.runtime.rememberUpdatedState(onHoldStart)
    val end = androidx.compose.runtime.rememberUpdatedState(onHoldEnd)
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { end.value() } }
    pointerInput(Unit) {
        detectTapGestures(onPress = {
            var holding = false
            val job = scope.launch { kotlinx.coroutines.delay(350); holding = true; start.value() }
            val released = tryAwaitRelease()
            job.cancel()
            if (holding) end.value() else if (released) tap.value()
        })
    }
}
