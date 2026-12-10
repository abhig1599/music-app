package com.abhi.musicapp.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.playback.OutputKind
import com.abhi.musicapp.playback.SoundMode
import com.abhi.musicapp.ui.MotionSpec
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.theme.Contrast
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnContrast
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Raised
import com.abhi.musicapp.ui.theme.SheetFill

/** One choice in a player rail: an output device or a sound mode. */
data class RailItem(val key: String, @DrawableRes val icon: Int, val label: String, val selected: Boolean)

@DrawableRes fun outputIcon(kind: OutputKind): Int = when (kind) {
    OutputKind.SPEAKER -> R.drawable.hi_out_speaker
    OutputKind.PHONE -> R.drawable.hi_out_phone
    OutputKind.WIRED_HEADPHONES -> R.drawable.hi_out_headphones
    OutputKind.BLUETOOTH -> R.drawable.hi_out_bluetooth
    OutputKind.USB -> R.drawable.hi_out_usb
    OutputKind.UNKNOWN -> R.drawable.hi_out_unknown
}

@DrawableRes fun soundModeIcon(mode: SoundMode): Int = when (mode) {
    SoundMode.RING -> R.drawable.hi_mode_ring
    SoundMode.VIBRATE -> R.drawable.hi_mode_vibrate
    SoundMode.SILENT -> R.drawable.hi_mode_silent
    SoundMode.DND -> R.drawable.hi_mode_dnd
}

fun soundModeLabel(mode: SoundMode): String = when (mode) {
    SoundMode.RING -> "Ring"
    SoundMode.VIBRATE -> "Vibrate"
    SoundMode.SILENT -> "Silent"
    SoundMode.DND -> "DND"
}

private val BUTTON = 72.dp
private val CHIP = 64.dp
private val GAP = 6.dp
private val PAD = 4.dp

/** Height of the open capsule: the chips, 6dp apart and 4dp from the top, then the 72dp button. */
fun railHeight(count: Int): Dp = if (count == 0) BUTTON else PAD + CHIP * count + GAP * count + BUTTON

/**
 * The 72dp corner button of the player, which opens upward into a capsule of icon-only choices (like the speaker /
 * earpiece switch during a call). Closed, it shows the active choice. Open, the button turns dark and shows
 * [openIcon] (the active output, or a close mark). The chips ride on the capsule's height, so opening and closing are
 * one continuous motion: the capsule grows and each chip fades in as the edge passes it, nearest the button first.
 */
@Composable
fun RailCapsule(
    items: List<RailItem>,
    open: Boolean,
    @DrawableRes closedIcon: Int,
    closedLabel: String,
    onToggle: () -> Unit,
    onPick: (RailItem) -> Unit,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    @DrawableRes openIcon: Int = closedIcon,
) {
    val full = railHeight(items.size)
    val h by animateDpAsState(if (open) full else BUTTON,
        if (reducedMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 420f), label = "railHeight")
    val progress = if (full <= BUTTON) 0f else ((h - BUTTON) / (full - BUTTON)).coerceIn(0f, 1.05f)
    val capsule = com.abhi.musicapp.ui.theme.Palette.sheet
    // Outer box is the full open size with the capsule pinned to its bottom, so the button never moves while the capsule grows.
    Box(modifier.width(BUTTON).height(full)) {
    Box(Modifier.align(Alignment.BottomCenter).width(BUTTON).height(h).clip(RoundedCornerShape(BUTTON / 2)).background(if (progress > 0.01f) capsule else Panel)) {
        if (progress > 0.01f) Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = BUTTON + GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val n = items.size
            items.forEachIndexed { i, item ->
                val fromBottom = n - 1 - i
                val appear = ((progress * n - fromBottom) / 1.2f).coerceIn(0f, 1f)
                RailChip(item, Modifier.graphicsLayer {
                    alpha = appear
                    val sc = 0.86f + 0.14f * appear
                    scaleX = sc; scaleY = sc
                    translationY = (1f - appear) * 8.dp.toPx()
                }) { onPick(item) }
            }
        }
        val dark = progress > 0.5f
        Box(
            Modifier.align(Alignment.BottomCenter).pressScale().size(BUTTON).clip(CircleShape)
                .background(androidx.compose.ui.graphics.lerp(Panel, Contrast, progress.coerceIn(0f, 1f)))
                .clickable(onClickLabel = if (open) "Close" else "Change") { onToggle() }
                .semantics { contentDescription = closedLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(if (dark) openIcon else closedIcon), contentDescription = null,
                tint = androidx.compose.ui.graphics.lerp(InkBlack, OnContrast, progress.coerceIn(0f, 1f)), modifier = Modifier.size(24.dp))
        }
    }
}
}

@Composable
private fun RailChip(item: RailItem, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(CHIP).clip(CircleShape).background(Raised)
            .clickable(onClick = onClick)
            .semantics { role = Role.RadioButton; selected = item.selected; contentDescription = item.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(item.icon), contentDescription = null, tint = if (item.selected) Orangs else InkBlack, modifier = Modifier.size(24.dp))
    }
}
