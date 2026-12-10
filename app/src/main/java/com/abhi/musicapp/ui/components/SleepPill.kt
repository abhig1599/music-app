package com.abhi.musicapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite

private val Stroke: androidx.compose.ui.graphics.Color @androidx.compose.runtime.Composable get() = com.abhi.musicapp.ui.theme.Palette.hairline   // read from Figma
private val Chip: androidx.compose.ui.graphics.Color @androidx.compose.runtime.Composable get() = com.abhi.musicapp.ui.theme.Palette.panel     // Bg 2, read from style definition

@Composable
private fun TimeChip(value: String, unit: String) {
    Row(
        Modifier.clip(RoundedCornerShape(8.72.dp)).background(Chip).padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, fontFamily = GeistMono, fontSize = 16.51.sp, color = InkBlack)
        Spacer(Modifier.width(2.62.dp))
        Text(unit, fontSize = 13.21.sp, color = com.abhi.musicapp.ui.theme.GrayText) // Figma: Inter Regular 12.21 (system sans stands in)
    }
}

/** Ticks read from Figma: 25 lines, 23 long, 2px stroke D3D3D1, gap 7 (168 wide). Orange cluster position/alpha is an ESTIMATE. */
@Composable
private fun Ticks(modifier: Modifier, orangeAt: Int?) {
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { // 2dp stroke + 5 = 7dp pitch (Figma lines have zero layout width, gap 7)
        // The current position is one stroke at full orange; its neighbours fade out (35%, then 25%) as in the Figma strip.
        val dim = com.abhi.musicapp.ui.theme.themed(com.abhi.musicapp.ui.theme.Palette.dimTick, com.abhi.musicapp.ui.theme.Palette.inkMuted.copy(alpha = 0.4f))
        repeat(25) { i ->
            val d = if (orangeAt == null) 99 else kotlin.math.abs(i - orangeAt)
            val c = when (d) { 0 -> Orangs; 1 -> Orangs.copy(alpha = 0.35f); 2 -> Orangs.copy(alpha = 0.25f); else -> dim }
            Box(Modifier.width(2.dp).height(23.dp).clip(RoundedCornerShape(1.dp)).background(c))
        }
    }
}

/** Strip: 344 x 46, r10, white, 1px D3D3D1 stroke (read). Variants follow Frame 45. */
@Composable
fun SleepStrip(left: String, right: String?, timeUp: Boolean = false, orangeCluster: Boolean = false, topChip: String? = null, orangeIndex: Int = 11, onCancel: (() -> Unit)? = null) {
    Box(Modifier.width(344.dp)) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Palette.raised)
                .border(1.dp, Stroke, RoundedCornerShape(10.dp)).padding(6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimeChip(left, "M")
            // With a cancel mark (Figma counting strip: "1:01 M | ticks | 10:00 M  X") the ticks give up the room for it.
            Ticks(Modifier.width(if (onCancel != null && !timeUp) 140.dp else 170.dp), if (orangeCluster) orangeIndex.coerceIn(0, 24) else null)
            if (timeUp) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Orangs).padding(horizontal = 8.dp, vertical = 7.dp)) {
                    Text("Time-up", fontFamily = GeistMono, fontSize = 16.sp, color = com.abhi.musicapp.ui.theme.OnAccent)
                }
            } else if (right != null) {
                TimeChip(right, "M")
                if (onCancel != null) Icon(Icons.Filled.Close, contentDescription = "Cancel sleep timer", tint = InkBlack,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onCancel).padding(2.dp))
            }
        }
        if (topChip != null) {
            Row(
                Modifier.align(Alignment.TopCenter).offset(y = (-8).dp).clip(RoundedCornerShape(8.dp)).background(Orangs)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            ) { Text("$topChip M", fontFamily = GeistMono, fontSize = 12.sp, color = com.abhi.musicapp.ui.theme.OnAccent) }
        }
    }
}

/** "App exit in 0:10 S x" pill: 239.5 x 46, r10 (read). */
@Composable
fun AppExitPill(seconds: Int = 10, onCancel: (() -> Unit)? = null) {
    Row(
        Modifier.width(240.dp).height(46.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Palette.raised)
            .border(1.dp, Stroke, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("App exit in", fontFamily = GeistMono, fontSize = 16.sp, color = InkBlack)
        Spacer(Modifier.width(10.dp))
        TimeChip("0:" + seconds.coerceIn(0, 59).toString().padStart(2, '0'), "S")
        Spacer(Modifier.weight(1f))
        Icon(Icons.Filled.Close, if (onCancel != null) "Cancel app exit" else null, tint = InkBlack,
            modifier = if (onCancel != null) Modifier.clickable(onClick = onCancel) else Modifier)
    }
}

/** Frame 45 stack: vertical, gap 24 (read). Render fixture only; no timer behaviour. */
@Composable
fun SleepPillStack() {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SleepStrip("1:01", "10:01", orangeCluster = true, topChip = "1:01")
        SleepStrip("1:01", "10:01", orangeCluster = true)
        SleepStrip("1:01", null, timeUp = true)
        AppExitPill()
    }
}
