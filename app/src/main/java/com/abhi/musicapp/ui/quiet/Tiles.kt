package com.abhi.musicapp.ui.quiet

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.ui.components.ArtBackdrop
import com.abhi.musicapp.ui.components.ArtworkThumb
import com.abhi.musicapp.ui.components.UrlThumb
import com.abhi.musicapp.ui.components.musicBlob
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.reducedMotion
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette

/*
 * The larger pieces: tiles for the few things that matter most on a page, above the plain rows for everything else. They
 * carry the covers' own colours; rows stay calm.
 */

/** A name, a fact and a sign. [cover]: a picture's address, shown in place of the app's drawn sign. */
@Composable
fun Tile(name: String, fact: String, modifier: Modifier = Modifier, icon: Int? = null, cover: String? = null, tag: String = name, onClick: () -> Unit) {
    val tall = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Box(modifier.height((116 * tall).dp).pressScale().clip(RoundedCornerShape(20.dp)).background(Palette.panel).clickable(onClick = onClick).testTag("line_$tag")) {
        if (icon == null) Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
            if (cover != null) UrlThumb(cover, name, 46.dp, 12.dp) else Icon(painterResource(musicBlob(name)), null, tint = Palette.dimTick, modifier = Modifier.size(46.dp))
        }
        Column(Modifier.matchParentSize().padding(14.dp)) {
            if (icon != null) Icon(painterResource(icon), null, tint = InkBlack, modifier = Modifier.size(24.dp))
            Spacer(Modifier.weight(1f))
            Text(name, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (fact.isNotEmpty()) Mono(fact, size = 12, lines = 1)
        }
    }
}

/** Tiles side by side, two to a row. */
@Composable
fun Pair2(vararg tiles: @Composable (Modifier) -> Unit) {
    Column(Modifier.padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.toList().chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { it(Modifier.weight(1f)) }; if (r.size == 1) Spacer(Modifier.weight(1f)) } }
    }
}

/** The day's mix: its covers fanned out over their own colours, and the one play button of the page. */
@Composable
fun MixTile(songs: List<Song>, onOpen: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(172.dp).pressScale(0.98f).clip(RoundedCornerShape(26.dp)).background(Palette.raised).clickable(onClickLabel = "Open the list", onClick = onOpen).testTag("line_Your mix")) {
        ArtBackdrop(songs.firstOrNull()?.id, Palette.raised, Modifier.matchParentSize()); Box(Modifier.matchParentSize().background(Palette.raised.copy(alpha = 0.66f)))
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).size(132.dp, 120.dp)) {
            songs.take(3).reversed().forEachIndexed { k, s -> val i = minOf(songs.size, 3) - 1 - k // the first song lies on top
                ArtworkThumb(s.id, (92 - 8 * i).dp, 16.dp, Modifier.align(Alignment.CenterStart).offset(x = (i * 26).dp).rotate(-7f + 8f * i).border(2.dp, Palette.raised, RoundedCornerShape(16.dp))) }
        }
        Column(Modifier.matchParentSize().padding(18.dp)) {
            Text("Your mix", fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Mono("${songs.size} songs, made today", Modifier.padding(top = 2.dp).width(150.dp), color = InkBlack.copy(alpha = 0.7f), size = 12)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(52.dp).pressScale().clip(CircleShape).background(Orangs).clickable(onClick = onPlay).testTag("playMix"), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.hi_play), "Play your mix", tint = OnAccent, modifier = Modifier.size(20.dp)) }
        }
    }
}

/** A song as a picture with its name under it, for a row that is slid sideways. */
@Composable
fun CoverCard(song: Song, onMore: () -> Unit = {}, onClick: () -> Unit) {
    Column(Modifier.width(116.dp).pressScale().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).testTag("lately_${song.id}")) {
        ArtworkThumb(song.id, 116.dp, 16.dp)
        Text(neat(song.title), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(song.artist.ifBlank { "Unknown artist" }, fontSize = 12.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Up to four covers as one picture: the sign of a list of songs. */
@Composable
fun Collage(ids: List<Long>, seed: String, size: Dp = 52.dp) {
    val four = ids.distinct().take(4)
    if (four.size < 4) { if (four.isEmpty()) UrlThumb(null, seed, size, 12.dp) else ArtworkThumb(four[0], size, 12.dp); return }
    Column(Modifier.size(size).clip(RoundedCornerShape(12.dp))) { four.chunked(2).forEach { r -> Row { r.forEach { ArtworkThumb(it, size / 2, 0.dp) } } } }
}

/** A list as a row with its picture. */
@Composable
fun ArtLine(title: String, state: String, detail: String? = null, tag: String = title, art: @Composable () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("line_$tag").heightIn(min = 68.dp).padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        art(); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (state.isNotEmpty()) { Spacer(Modifier.width(12.dp)); Mono(state, lines = 1) }
    }
}

/** Waiting, drawn with the dial's ticks: a light runs round them. [at] fixes it for renders. */
@Composable
fun TickSpinner(size: Dp, modifier: Modifier = Modifier, dim: Color = Palette.dimTick, ticks: Int = 32, length: Float = 0.2f) {
    val lit = Orangs; val still = reducedMotion()
    val turn = if (still) null else rememberInfiniteTransition(label = "wait").animateFloat(0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart), label = "turn")
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2; val head = (turn?.value ?: 0.3f) * ticks
        for (i in 0 until ticks) { val behind = ((head - i) % ticks + ticks) % ticks; val glow = (1f - behind / (ticks * 0.42f)).coerceIn(0f, 1f)
            val a = Math.toRadians(360.0 * i / ticks - 90); val d = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat()); val long = r * length * (1f + 0.45f * glow)
            drawLine(androidx.compose.ui.graphics.lerp(dim, lit, glow), center + d * (r - long), center + d * r, 2.dp.toPx(), StrokeCap.Round) }
    }
}
