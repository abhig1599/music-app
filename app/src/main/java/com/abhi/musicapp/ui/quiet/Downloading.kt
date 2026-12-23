package com.abhi.musicapp.ui.quiet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.R
import com.abhi.musicapp.download.DownloadCenter
import com.abhi.musicapp.ui.components.UrlThumb
import com.abhi.musicapp.ui.reducedMotion
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette

/** A song on its way into the download button: thrown from where it was tapped, caught by the button with a small bounce. */
object Flight {
    internal class One(val id: Int, val art: String?, val seed: String, val from: Offset?)
    internal val flying = mutableStateListOf<One>()
    /** The middle of the download button on screen, if there is one. */
    internal var target by mutableStateOf<Offset?>(null)
    internal var caught by mutableIntStateOf(0)
    private var n = 0
    /** [from]: a point on the screen; without one it starts low in the middle, where menus and buttons are. */
    fun throwIn(art: String?, seed: String, from: Offset? = null) { if (flying.size < 4) flying += One(n++, art, seed, from) }
}

/** Draws the flights over everything. Put once, over the whole app. */
@Composable
fun FlightLayer() {
    val still = reducedMotion(); var origin by remember { mutableStateOf(Offset.Zero) }; var size by remember { mutableStateOf(Size.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot(); size = Size(it.size.width.toFloat(), it.size.height.toFloat()) }) {
        Flight.flying.forEach { f -> key(f.id) {
            val t = remember { Animatable(0f) }
            LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(60); t.animateTo(1f, tween(640, easing = FastOutSlowInEasing)) }; Flight.caught++; Flight.flying.remove(f) }
            Box(Modifier.size(56.dp).graphicsLayer {
                val p = t.value; val half = 28.dp.toPx()
                val a = (f.from ?: (origin + Offset(size.width / 2, size.height * 0.72f))) - origin
                val b = Flight.target?.minus(origin) ?: Offset(size.width - 44.dp.toPx(), 44.dp.toPx())
                val m = Offset((a.x * 0.75f + b.x * 0.25f), minOf(a.y, b.y) + (a.y - b.y) * 0.05f) // up first, then over: a throw
                val q = 1 - p; translationX = q * q * a.x + 2 * q * p * m.x + p * p * b.x - half; translationY = q * q * a.y + 2 * q * p * m.y + p * p * b.y - half
                val s = if (p < 0.15f) 0.7f + 2f * p else 1f - 0.72f * ((p - 0.15f) / 0.85f); scaleX = s; scaleY = s; rotationZ = 14f * p; alpha = if (still) 0f else (1f - (p - 0.9f) * 6f).coerceIn(0f, 1f)
            }) { UrlThumb(f.art, f.seed, 56.dp, 14.dp) }
        } }
    }
}

/**
 * The way to the downloads. Quiet while nothing is going on; while songs download a ring round it fills, like in a browser,
 * and at the end it shows a tick for a moment. [onlyBusy]: takes no room while nothing downloads.
 */
@Composable
fun DownloadButton(modifier: Modifier = Modifier, onlyBusy: Boolean = false, fixture: DownloadCenter.Ring? = null, onClick: () -> Unit) {
    val jobs by DownloadCenter.jobs.collectAsState(); val ring = fixture ?: remember(jobs) { DownloadCenter.ring(jobs) }
    var ready by remember { mutableStateOf(false) }; var was by remember { mutableStateOf(false) }
    LaunchedEffect(ring == null) { if (ring != null) { was = true; ready = false } else if (was) { was = false; ready = true; kotlinx.coroutines.delay(2_400); ready = false } }
    if (onlyBusy && ring == null && !ready && Flight.flying.isEmpty()) return
    val bounce = remember { Animatable(1f) }; val haptics = LocalHapticFeedback.current; var seen by remember { mutableIntStateOf(Flight.caught) }
    LaunchedEffect(Flight.caught) { if (Flight.caught != seen) { seen = Flight.caught; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); bounce.snapTo(1.32f); bounce.animateTo(1f, spring(0.38f, 420f)) } }
    val part by animateFloatAsState(ring?.part ?: if (ready) 1f else 0f, tween(300), label = "ring"); val lit = Orangs; val dim = Palette.dimTick
    var mine by remember { mutableStateOf<Offset?>(null) }
    DisposableEffect(Unit) { onDispose { if (Flight.target == mine) Flight.target = null } }
    Box(modifier.size(48.dp).onGloballyPositioned { mine = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f); Flight.target = mine }
        .graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }.clip(CircleShape).clickable(onClick = onClick).testTag("openDownloads")
        .semantics { contentDescription = "Downloads"; stateDescription = ring?.let { "${it.left} to go, ${(it.part * 100).toInt()} percent" + (it.leftSec?.let { s -> ", ${timeLeft(s)}" } ?: "") }.orEmpty() }, contentAlignment = Alignment.Center) {
        if (ring != null || ready) Canvas(Modifier.size(34.dp)) {
            val w = 2.5.dp.toPx(); val box = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
            drawArc(dim, 0f, 360f, false, at, box, style = Stroke(w)); drawArc(lit, -90f, 360f * part.coerceIn(0.03f, 1f), false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        if (ring != null && ring.left > 1) Mono("${ring.left}", color = InkBlack, size = if (ring.left > 99) 10 else 13, lines = 1)
        else Icon(painterResource(if (ready) R.drawable.hi_tick else R.drawable.hi_download), null, tint = if (ring != null || ready) InkBlack else GrayText, modifier = Modifier.size(if (ring != null || ready) 16.dp else 21.dp))
    }
}

/** "12 s left", "3 min left". */
fun timeLeft(sec: Int): String = if (sec < 60) "$sec s left" else "${(sec + 59) / 60} min left"
