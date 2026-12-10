package com.abhi.musicapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.theme.Contrast
import com.abhi.musicapp.ui.theme.OnContrast
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite

/**
 * Pause bars (t = 0) to play triangle (t = 1) as two quads whose corners slide into place. Each pause bar becomes
 * one half of the triangle, so the glyph reshapes in place instead of swapping icons. Points are in a unit box.
 */
internal fun playPauseQuads(t: Float): List<List<Offset>> {
    fun lerp(a: Offset, b: Offset) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    // Pause: two bars, 0.30 wide, 0.20 apart, full height.
    val l = listOf(Offset(0.10f, 0f), Offset(0.40f, 0f), Offset(0.40f, 1f), Offset(0.10f, 1f))
    val r = listOf(Offset(0.60f, 0f), Offset(0.90f, 0f), Offset(0.90f, 1f), Offset(0.60f, 1f))
    // Play: triangle (0.14,0) (0.14,1) (1,0.5), optically centred, split at x = 0.57 into a left quad and a right sliver.
    val splitX = 0.57f
    val k = (splitX - 0.14f) / (1f - 0.14f)
    val topAtSplit = Offset(splitX, 0.5f * k)
    val botAtSplit = Offset(splitX, 1f - 0.5f * k)
    val tl = listOf(Offset(0.14f, 0f), topAtSplit, botAtSplit, Offset(0.14f, 1f))
    val tr = listOf(topAtSplit, Offset(1f, 0.5f), Offset(1f, 0.5f), botAtSplit)
    return listOf(l.zip(tl, ::lerp), r.zip(tr, ::lerp))
}

/**
 * The transport's centre button. The glyph morphs between pause and play with a critically damped spring (no
 * overshoot); the fill shifts from orange (playing) to the contrast colour (paused). Press feedback starts at once.
 */
@Composable
fun PlayPauseButton(
    isPlaying: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 63.dp,
    glyph: Dp = 18.dp,
    reducedMotion: Boolean = false,
    /** Glyph only (no filled circle), e.g. on the dark mini player; [plainColor] is the glyph colour. */
    plain: Boolean = false,
    plainColor: androidx.compose.ui.graphics.Color = PureWhite,
) {
    val t by animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = 900f),
        label = "playPauseMorph",
    )
    val bg by animateColorAsState(if (isPlaying) Orangs else Contrast, if (reducedMotion) snap() else tween(160), label = "playPauseFill")
    val fg by animateColorAsState(if (isPlaying) PureWhite else OnContrast, if (reducedMotion) snap() else tween(160), label = "playPauseGlyph")
    Box(
        modifier = modifier
            .pressScale()
            .size(size)
            .clip(CircleShape)
            .background(if (plain) androidx.compose.ui.graphics.Color.Transparent else bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)
            .semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(glyph)) { drawPlayPause(t, if (plain) plainColor else fg) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlayPause(t: Float, color: Color) {
    val w = size.width
    val h = size.height
    val corner = w * 0.09f
    for (quad in playPauseQuads(t)) {
        val path = Path().apply {
            moveTo(quad[0].x * w, quad[0].y * h)
            for (i in 1 until quad.size) lineTo(quad[i].x * w, quad[i].y * h)
            close()
        }
        drawPath(path, color)
        // A thin stroke in the same colour rounds the corners without a separate rounded-polygon path.
        drawPath(path, color, style = Stroke(width = corner, join = StrokeJoin.Round))
    }
}
