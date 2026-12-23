package com.abhi.musicapp.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.R
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.OnSelected
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.SelectedFill
import kotlinx.coroutines.launch

/** How far above the card the middle of the cancel circle sits, and how near the finger must come to be caught by it. */
internal const val CANCEL_ABOVE_DP = 32f
internal const val CANCEL_REACH_DP = 46f

/** True when the finger is close enough to the circle to let go. All in the same unit. */
internal fun caught(finger: Offset, circle: Offset, reach: Float) = (finger - circle).getDistance() <= reach || finger.y < circle.y && kotlin.math.abs(finger.x - circle.x) <= reach * 2

/**
 * Press and hold the mini player and it lifts off the page under the finger; a round cancel button springs up above it.
 * Bring the finger near the button and the card is drawn into it; let go there and the music stops. Let go anywhere else
 * and the card springs back. Everything is a spring that starts from where the last one was, so changing your mind is smooth.
 *
 * [content] gets a flag that is true while the card is lifted, so the tap that opens the player isn't fired by letting go.
 */
@Composable
fun DragToCancel(onCancel: () -> Unit, modifier: Modifier = Modifier, preview: Boolean = false, content: @Composable (lifted: () -> Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val still = com.abhi.musicapp.ui.reducedMotion()
    val cancel by rememberUpdatedState(onCancel)
    var lifted by remember { mutableStateOf(preview) }
    var over by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    val move = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val lift by animateFloatAsState(if (lifted && !over && !gone) 1f else 0f, spring(0.72f, 420f), label = "lift")
    val pull by animateFloatAsState(if (over || gone) 1f else 0f, spring(if (gone) 1f else 0.78f, if (gone) 520f else 380f), label = "pull")
    val vanish = remember { Animatable(0f) }
    val button by animateFloatAsState(if (lifted && !gone) 1f else 0f, spring(0.62f, 460f), label = "button")
    val grow by animateFloatAsState(if (over && !gone) 1f else 0f, spring(0.5f, 520f), label = "grow")

    Box(modifier.fillMaxWidth()
        .semantics { customActions = listOf(CustomAccessibilityAction("Stop and close the player") { cancel(); true }) }
        .pointerInput(Unit) {
            val circle = { Offset(size.width / 2f, -CANCEL_ABOVE_DP.dp.toPx()) }
            val reach = CANCEL_REACH_DP.dp.toPx()
            fun home() { lifted = false; over = false; scope.launch { move.animateTo(Offset.Zero, spring(0.7f, 320f)) } }
            var start = Offset.Zero
            detectDragGesturesAfterLongPress(
                onDragStart = { if (!gone) { start = it; lifted = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress) } },
                onDrag = { change, _ ->
                    change.consume()
                    if (gone) return@detectDragGesturesAfterLongPress
                    val now = caught(change.position, circle(), if (over) reach * 1.35f else reach) // leaving takes a little more than arriving, so it never flickers
                    if (now != over) { over = now; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    // Up follows the finger. Sideways and down resist, so it feels attached to its place.
                    val d = change.position - start
                    val to = if (now) circle() - Offset(size.width / 2f, size.height / 2f) else Offset(d.x * 0.35f, if (d.y < 0) d.y * 0.85f else d.y * 0.2f)
                    scope.launch { if (now) move.animateTo(to, spring(0.8f, 420f)) else move.animateTo(to, spring(1f, 2600f)) }
                },
                onDragCancel = { if (!gone) home() },
                onDragEnd = {
                    if (gone) Unit else if (!over) home() else {
                        gone = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch { if (!still) vanish.animateTo(1f, spring(1f, 480f)); cancel() }
                    }
                })
        }, contentAlignment = Alignment.TopCenter) {
        Box(Modifier.graphicsLayer {
            translationX = move.value.x; translationY = move.value.y
            val s = (1f + 0.03f * lift) * (1f - 0.62f * pull) * (1f - vanish.value)
            scaleX = s; scaleY = s
            alpha = (1f - 0.35f * pull) * (1f - vanish.value)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }) { content { lifted } }
        // The circle: comes up from the card, swells and turns orange when the card is over it.
        if (button > 0.01f) Box(Modifier.offset(y = (-CANCEL_ABOVE_DP - 28f).dp).graphicsLayer {
            val s = button * (0.78f + 0.22f * grow); scaleX = s; scaleY = s
            translationY = (1f - button) * 40.dp.toPx(); alpha = button.coerceIn(0f, 1f)
        }.size(56.dp).shadow(10.dp, CircleShape).background(lerp(SelectedFill, Orangs, grow.coerceIn(0f, 1f)), CircleShape).testTag("cancelSong"), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.hi_close), "Stop the song", tint = lerp(OnSelected, OnAccent, grow.coerceIn(0f, 1f)), modifier = Modifier.size(22.dp))
        }
    }
}
