package com.abhi.justmusic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.justmusic.res.Res
import com.abhi.justmusic.res.hi_back
import com.abhi.justmusic.res.hi_next
import com.abhi.justmusic.res.hi_pause
import com.abhi.justmusic.res.hi_play
import com.abhi.justmusic.res.hi_previous
import org.jetbrains.compose.resources.painterResource

/** The player: the cover, the name, the song's own shape as its time line, three buttons, and the queue below. */
@Composable
fun Player(phone: Phone, now: Playing, onBack: () -> Unit) {
    val song = now.song ?: return; val session = phone.session
    val wave by produceState<FloatArray?>(null, song.id) { value = null; value = phone.wave(song) ?: Waves.drawn(song.id) }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("player")) {
        val art = (maxHeight.value - 50f - 238f - 150f).coerceIn(180f, 560f)
        Box(Modifier.fillMaxWidth().height((art + 200).dp)) {
            Backdrop(song, Palette.bg, Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f })
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Palette.bg.copy(alpha = 0.35f), 1f to Palette.bg)))
        }
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 8.dp, end = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphButton(Res.drawable.hi_back, "Back", Modifier.testTag("back"), onClick = onBack); Spacer(Modifier.width(2.dp))
                    Mono("from phone"); Spacer(Modifier.weight(1f)); Mono(if (now.done) "the list has ended" else "ends with the list")
                }
            }
            item(key = "art") { Cover(song, Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(art.dp).clip(RoundedCornerShape(30.dp))) }
            item(key = "controls") {
                Column(Modifier.fillMaxWidth().height(238.dp)) {
                    Spacer(Modifier.height(16.dp))
                    Text(song.title, fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp).semantics { heading() })
                    Text(song.artist.ifBlank { "Unknown artist" }, fontSize = 15.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp))
                    Spacer(Modifier.weight(1f))
                    WaveLine(now.positionMs, now.durationMs, wave, session::seek, Modifier.padding(horizontal = 22.dp))
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth().padding(bottom = 13.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        GlyphButton(Res.drawable.hi_previous, "Previous", Modifier.size(56.dp)) { session.previous() }
                        Box(Modifier.size(66.dp).pressScale().clip(CircleShape).background(Orangs).clickable { session.toggle() }.testTag("toggle"), contentAlignment = Alignment.Center) {
                            Icon(painterResource(if (now.on) Res.drawable.hi_pause else Res.drawable.hi_play), if (now.on) "Pause" else "Play", tint = OnAccent, modifier = Modifier.size(25.dp)) }
                        GlyphButton(Res.drawable.hi_next, "Next", Modifier.size(56.dp)) { session.next() }
                    }
                }
            }
            item(key = "queue") { Hair(); Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) { Text("Queue", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkBlack); Spacer(Modifier.width(10.dp)); Mono("${now.index + 1}/${now.songs.size}") } }
            itemsIndexed(now.songs) { i, s -> SongLine(s, i == now.index) { session.go(i) } }
        }
    }
}

/** Time as the song's own shape, tall where it is loud. Touch it anywhere or slide along it; the song moves when the finger lifts. Same as in the Android app. */
@Composable
private fun WaveLine(position: Long, duration: Long, wave: FloatArray?, onSeek: (Long) -> Unit, modifier: Modifier) {
    var held by remember { mutableFloatStateOf(-1f) }
    val seek by rememberUpdatedState(onSeek); val length by rememberUpdatedState(duration)
    val at = if (held >= 0f) held else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = if (held >= 0f) (held * duration).toLong() else position
    val lit = Orangs; val dim = GrayText.copy(alpha = 0.5f)
    val grown by animateFloatAsState(if (wave == null) 0f else 1f, if (LocalStill.current) tween(0) else spring(0.72f, 160f), label = "wave")
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(44.dp).testTag("timeLine")
            .semantics { contentDescription = "Song position"; stateDescription = clock(shown); progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f); setProgress { v -> seek((v * length).toLong()); true } }
            .pointerInput(Unit) { detectTapGestures { if (length > 0) seek(((it.x / size.width).coerceIn(0f, 1f) * length).toLong()) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragStart = { if (length > 0) held = (it.x / size.width).coerceIn(0f, 1f) }, onDragCancel = { held = -1f },
                    onDragEnd = { if (held >= 0f) seek((held * length).toLong()); held = -1f }) { c, _ -> c.consume(); if (length > 0) held = (c.position.x / size.width).coerceIn(0f, 1f) }
            }) {
            val w = 1.7f.dp.toPx(); val step = 3.dp.toPx(); val n = (size.width / step).toInt().coerceAtLeast(1); val head = at * n; val mid = size.height / 2
            for (i in 0 until n) {
                var v = 0f; if (wave != null) { val a = i * wave.size / n; val b = maxOf(a + 1, (i + 1) * wave.size / n); for (k in a until minOf(b, wave.size)) v = maxOf(v, wave[k]) }
                val h = w + (size.height - w) * v * grown; val x = (i + 0.5f) * step
                drawLine(lerp(dim, lit, (head - i).coerceIn(0f, 1f)), Offset(x, mid - h / 2 + w / 2), Offset(x, mid + h / 2 - w / 2), w, StrokeCap.Round)
            }
            if (held >= 0f) drawLine(lit, Offset(held * size.width, 0f), Offset(held * size.width, size.height), 2.5f.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Mono(clock(shown), color = InkBlack); Mono(if (duration > 0) clock(duration) else "--:--") }
    }
}
