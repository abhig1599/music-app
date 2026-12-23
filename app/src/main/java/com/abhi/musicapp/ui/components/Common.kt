@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.abhi.musicapp.ui.components

import androidx.compose.foundation.layout.fillMaxHeight
import com.abhi.musicapp.ui.pressScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.theme.Bg
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite
import com.abhi.musicapp.ui.theme.SurfaceSoft
import kotlin.math.cos
import kotlin.math.sin

/** Large screen title like his "Playlist" home header. */
@Composable
fun ScreenTitle(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = InkBlack)
        Spacer(Modifier.weight(1f))
        if (trailing != null) Text(trailing, fontSize = 14.sp, color = GrayText)
    }
}

/** White rounded tile with a monoline icon, used in the home 2x2 grid. */
@Composable
fun IconTile(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(com.abhi.musicapp.ui.theme.Palette.raised)
            .clickable(onClick = onClick)
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = InkBlack, modifier = Modifier.size(28.dp))
    }
}

/** Filter chip row: "All 20", "Folders 02", ... the active chip uses the neutral selected fill (orange is for primary actions). */
@Composable
fun FilterChip(label: String, count: String?, active: Boolean, onClick: () -> Unit) {
    val bg = if (active) com.abhi.musicapp.ui.theme.SelectedFill else SurfaceSoft
    val fg = if (active) com.abhi.musicapp.ui.theme.OnSelected else InkBlack
    Row(
        modifier = Modifier
            .height(37.dp)
            .clip(RoundedCornerShape(8.72.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = fg, fontSize = 16.sp, maxLines = 1, softWrap = false, fontFamily = com.abhi.musicapp.ui.theme.GeistMono)
        if (count != null) {
            Spacer(Modifier.width(2.dp))
            Text(count, color = if (active) com.abhi.musicapp.ui.theme.OnSelected.copy(alpha = 0.7f) else GrayText, fontSize = 11.sp,
                modifier = Modifier.offset(y = (-6).dp))
        }
    }
}

/** The Figma "music icons" marks (frame 110:1029), used as art when a song or playlist has no cover. Same key, same mark. */
private val MUSIC_BLOBS = intArrayOf(
    com.abhi.musicapp.R.drawable.music_blob_1, com.abhi.musicapp.R.drawable.music_blob_2, com.abhi.musicapp.R.drawable.music_blob_3,
    com.abhi.musicapp.R.drawable.music_blob_4, com.abhi.musicapp.R.drawable.music_blob_5, com.abhi.musicapp.R.drawable.music_blob_6,
    com.abhi.musicapp.R.drawable.music_blob_7, com.abhi.musicapp.R.drawable.music_blob_8,
)

@androidx.annotation.DrawableRes
fun musicBlob(key: Any?): Int = MUSIC_BLOBS[Math.floorMod(key.hashCode(), MUSIC_BLOBS.size)]

/** Song row card: artwork thumb, title, subtitle, trailing slot. [active] marks the playing row (its mark turns orange, as in Figma). */
@Composable
fun SongRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
    active: Boolean = false,
    /** Long-press: the song's actions (play next, add to queue, playlist, share). Null = no long-press. */
    onLongClick: (() -> Unit)? = null,
    /** A fixed mark instead of the music blob: folders show a folder, playlists a playlist, so the two never look alike. */
    leadingIcon: Int? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 3.dp) // Figma: rows 351 wide at x20, gap 6
            .clip(RoundedCornerShape(10.dp))
            .background(com.abhi.musicapp.ui.theme.FigmaWhite)
            .border(1.dp, com.abhi.musicapp.ui.theme.Palette.hairline, RoundedCornerShape(10.dp))
            .then(if (onLongClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier.clickable(onClick = onClick))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(GrayLight),
            contentAlignment = Alignment.Center,
        ) {
            // No cover: one of his Figma music marks, muted, orange only for the row that is playing.
            if (leadingIcon != null) Icon(androidx.compose.ui.res.painterResource(leadingIcon), contentDescription = null, tint = if (active) Orangs else GrayText, modifier = Modifier.size(24.dp))
            else Icon(androidx.compose.ui.res.painterResource(musicBlob(title)), contentDescription = null, tint = if (active) Orangs else GrayText, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = InkBlack, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = GrayText, fontSize = 13.sp)
        }
        trailing()
    }
}

/**
 * The signature circular tick-dial: a ring of short rays, the played fraction
 * in Orangs, the rest Gray-light. Used for the home scan dial and, larger,
 * as the player progress ring.
 */
/**
 * Figma Player dial: 48 strokes at irregular angles (degrees clockwise from the top), measured from the
 * design at 145% zoom (centre fitted, +-0.4 deg). Anchors sit on multiples of 15; the stroke after each
 * anchor sits 5.6..7.6 deg later, so gaps alternate between about 5.6 and 9.4 deg (mean 7.5).
 */
internal val FIGMA_DIAL_ANGLES: DoubleArray = run {
    val mid = doubleArrayOf(6.0, 22.6, 36.4, 52.4, 66.8, 80.6, 97.2, 111.2, 127.6, 141.4, 157.2, 172.0,
        185.8, 202.6, 216.2, 232.4, 246.8, 260.6, 277.4, 291.2, 307.6, 321.6, 337.4, 352.2)
    DoubleArray(48) { if (it % 2 == 0) (it / 2) * 15.0 else mid[it / 2] }
}

@Composable
fun TickDial(
    progress: Float,
    modifier: Modifier = Modifier,
    ticks: Int = 48,
    pointer: Boolean = false,
    /** Player dial: ticks up to the played fraction are solid orange, the next two fade to light orange, the rest grey. false keeps the fixed Figma cluster. */
    showProgress: Boolean = false,
    /** Audio-reactive ticks: per-band levels 0..1 (low to high frequency). A tick grows inward from its Figma start by its band's level; null = fixed ticks. Read at draw time so only the Canvas redraws. */
    levels: (() -> FloatArray?)? = null,
    center: @Composable () -> Unit = {},
) {
    // Capture theme colors outside the non-composable draw lambda.
    val litTick = Orangs
    val dimTick = GrayLight
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outer = size.minDimension / 2f
            val inner = if (pointer) outer * (108.5f / 150.5f) else outer * 0.72f
            val lv = levels?.invoke()
            val lit = if (pointer && ticks == FIGMA_DIAL_ANGLES.size) FIGMA_DIAL_ANGLES.count { it < progress.coerceIn(0f, 1f) * 360.0 - 1e-6 } else (ticks * progress.coerceIn(0f, 1f)).toInt()
            for (i in 0 until ticks) {
                val deg = if (pointer && ticks == FIGMA_DIAL_ANGLES.size) FIGMA_DIAL_ANGLES[i] else i * 360.0 / ticks
                val angle = Math.toRadians(deg - 90.0)
                // pointer = his player dial: thin grey ticks, orange cluster fixed at the top
                // (centre tick full, neighbours fading). Cluster behaviour vs progress is unverified.
                val d = minOf(i, ticks - i)
                val ahead = i - lit
                val color = if (pointer && showProgress) {
                    when { progress <= 0f -> dimTick; i < lit -> litTick; ahead == 0 -> litTick.copy(alpha = 0.6f); ahead == 1 -> litTick.copy(alpha = 0.35f); else -> dimTick }
                } else if (pointer) {
                    when (d) {
                        0 -> litTick
                        1 -> litTick.copy(alpha = 0.6f)
                        2 -> litTick.copy(alpha = 0.35f)
                        else -> dimTick
                    }
                } else if (i < lit) litTick else dimTick
                val start = Offset(
                    (cx + inner * cos(angle)).toFloat(),
                    (cy + inner * sin(angle)).toFloat(),
                )
                val end = Offset(
                    (cx + outer * cos(angle)).toFloat(),
                    (cy + outer * sin(angle)).toFloat(),
                )
                // Figma: head tick inner r~92 (vs 108.5), its two neighbours ~102.
                val grow = when {
                    !pointer -> 0f
                    showProgress && progress > 0f -> when { i == lit - 1 -> 0.11f; i == lit - 2 || ahead == 0 -> 0.043f; else -> 0f }
                    showProgress -> 0f
                    d == 0 -> 0.11f
                    d == 1 -> 0.043f
                    else -> 0f
                }
                // Audio: low frequencies at the top of the ring, mirrored left/right, highs at the bottom.
                val react = if (lv != null && pointer) {
                    val f = (deg / 360.0).toFloat(); val pos = 1f - kotlin.math.abs(2f * f - 1f)
                    lv[(pos * (lv.size - 1)).toInt().coerceIn(0, lv.size - 1)] * 0.15f
                } else 0f
                val g = maxOf(grow, react)
                val s2 = if (g > 0f) Offset(
                    (cx + (inner - outer * g) * cos(angle)).toFloat(),
                    (cy + (inner - outer * g) * sin(angle)).toFloat(),
                ) else start
                drawLine(color = color, start = s2, end = end, strokeWidth = if (pointer) outer * (5f / 150.5f) else outer * 0.06f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        Box(modifier = Modifier.fillMaxSize(if (pointer) 0.7f else 0.62f), contentAlignment = Alignment.Center) { center() }
    }
}

/** Mini player bar. variant: true = dark bar with small pause; false = orange "Pause" bar. */
@Composable
fun MiniPlayer(
    title: String,
    time: String,
    darkVariant: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (darkVariant) com.abhi.musicapp.ui.theme.Contrast else Orangs
    val fg = if (darkVariant) com.abhi.musicapp.ui.theme.OnContrast else InkBlack
    val edge = if (darkVariant && com.abhi.musicapp.ui.theme.Palette.isDark) com.abhi.musicapp.ui.theme.Palette.hairline else androidx.compose.ui.graphics.Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp) // Figma: x18, 355 wide
            .testTag("miniPlayer") // whole bar incl. margins; tests bound-check rows against this top edge
            .pressScale(0.97f)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, edge, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (darkVariant) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, color = fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(time.padStart(5, '0'), color = GrayText, fontSize = 11.sp)
            }
            val padded = time.padStart(5, '0')
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    padded.forEach { ch ->
                        if (ch == ':') withStyle(androidx.compose.ui.text.SpanStyle(color = Orangs)) { append(ch) }
                        else append(ch)
                    }
                },
                color = fg, fontSize = 34.sp,
                fontFamily = com.abhi.musicapp.ui.theme.GeistMono,
            )
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = fg)
        } else {
            Text("Pause", color = fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(title, color = fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(time, color = fg, fontSize = 13.sp)
            }
        }
    }
}

/** Simple labeled section header like "Read Doc.". */
@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = InkBlack,
    )
}

/**
 * The floating now-playing bar on Home (Figma "Home page - song playing" 45:12859): a 355 x 82 card, radius 14,
 * Black 1E1E1E, padding 14, 18dp side margins and 24dp above the bottom edge. Row: song name (16, F0F0F0) over the
 * folder (13, 6B6B6B), then the time in Geist Mono 32 with an orange colon, then a plain play/pause glyph; under it a
 * 1dp progress line (Gray-light track, orange fill). On the dark theme the card goes a shade deeper with a fine edge
 * and a soft shadow, so it still floats apart from the charcoal page. Tapping the bar opens the player.
 */
@Composable
fun NowPlayingBar(
    title: String,
    folder: String,
    time: String,
    isPlaying: Boolean,
    progress: Float,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    /** Set: hold and drag the bar up to the round button to stop the music (see [DragToCancel]). */
    onCancel: (() -> Unit)? = null,
    liftedPreview: Boolean = false,
) {
    val p = com.abhi.musicapp.ui.theme.Palette
    val shape = RoundedCornerShape(14.dp)
    // Theme colours (raised card, ink type), set apart by a fade of the page colour underneath it.
    // Dark: the theme's raised card. Light: the Figma black card (user, 2026-12-11), so it stands off the ivory page.
    val fill = if (p.isDark) p.raised else androidx.compose.ui.graphics.Color(0xFF1E1E1E)
    val light = if (p.isDark) p.ink else androidx.compose.ui.graphics.Color(0xFFF0F0F0)
    val muted = if (p.isDark) p.inkMuted else androidx.compose.ui.graphics.Color(0xFF8A8A86)
    Box(Modifier.fillMaxWidth()) {
    // The list fades into the page colour behind the bar, so the bar reads as a separate floating layer.
    Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
        0f to p.bg.copy(alpha = 0f), 0.35f to p.bg.copy(alpha = 0.85f), 1f to p.bg)))
    val card = @Composable { lifted: () -> Boolean ->
    Column(
        Modifier.fillMaxWidth()
            .testTag("miniPlayer")
            .pressScale(0.98f)
            .shadow(12.dp, shape, ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
            .clip(shape)
            .background(fill)
            .border(1.dp, if (p.isDark) p.hairline else androidx.compose.ui.graphics.Color.Transparent, shape)
            .clickable { if (!lifted()) onOpen() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Compact hierarchy: the song leads, the folder recedes, the time is the one large element.
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, color = light, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(folder, color = muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    time.forEach { ch -> if (ch == ':') withStyle(androidx.compose.ui.text.SpanStyle(color = Orangs)) { append(ch) } else append(ch) }
                },
                color = light, fontSize = 26.sp, fontWeight = FontWeight.Medium, fontFamily = com.abhi.musicapp.ui.theme.GeistMono, maxLines = 1,
            )
            Spacer(Modifier.width(14.dp))
            com.abhi.musicapp.ui.components.PlayPauseButton(isPlaying, { if (!lifted()) onToggle() }, size = 34.dp, glyph = 14.dp, plain = true, plainColor = light)
        }
        // 1dp progress line: theme track, orange played part.
        Box(Modifier.fillMaxWidth().height(1.dp).background(if (p.isDark) p.dimTick else androidx.compose.ui.graphics.Color(0xFFD9D9D9).copy(alpha = 0.35f))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(1.dp).background(Orangs))
        }
    }
    }
    val place = Modifier.padding(start = 18.dp, end = 17.dp, top = 28.dp, bottom = 24.dp)
    if (onCancel == null) Box(place) { card { false } } else DragToCancel(onCancel, place, liftedPreview, card)
    }
}


/**
 * Decoration for a text field that fills its whole box: the text stays vertically centred, and a tap anywhere
 * on the box (not only on the thin line of text) focuses the field and opens the keyboard.
 */
val CenteredFieldBox: @androidx.compose.runtime.Composable (@androidx.compose.runtime.Composable () -> Unit) -> Unit = { inner ->
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.fillMaxHeight(),
        contentAlignment = androidx.compose.ui.Alignment.CenterStart,
    ) { inner() }
}
