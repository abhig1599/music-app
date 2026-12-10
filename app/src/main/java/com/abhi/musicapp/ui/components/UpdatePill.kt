package com.abhi.musicapp.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite
import com.abhi.musicapp.update.AppUpdater

/**
 * Home header pill (Figma "Home page- update avilable": orange, Geist Mono). Absent when there is no update.
 * Tap downloads in place; a ring around the icon fills with the download; when done the pill installs.
 */
@Composable
fun UpdatePill(state: AppUpdater.State, onDownload: () -> Unit, onInstall: () -> Unit, modifier: Modifier = Modifier) {
    if (state is AppUpdater.State.None) return
    val label = when (state) {
        is AppUpdater.State.Available -> "Update available"
        is AppUpdater.State.Downloading -> "Downloading " + (state.fraction * 100).toInt() + "%"
        is AppUpdater.State.Ready -> "Install update"
        is AppUpdater.State.Failed -> "Retry update"
        AppUpdater.State.None -> ""
    }
    val progress by animateFloatAsState(
        when (state) { is AppUpdater.State.Downloading -> state.fraction; is AppUpdater.State.Ready -> 1f; else -> 0f },
        tween(220), label = "updateRing",
    )
    Row(
        modifier.pressScale().clip(RoundedCornerShape(8.dp)).background(Orangs)
            .clickable(enabled = state !is AppUpdater.State.Downloading) {
                if (state is AppUpdater.State.Ready) onInstall() else onDownload()
            }
            .animateContentSize()
            .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("updatePill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            val downloading = state is AppUpdater.State.Downloading || state is AppUpdater.State.Ready
            if (downloading) Canvas(Modifier.size(24.dp)) {
                val w = 2.dp.toPx()
                drawCircle(com.abhi.musicapp.ui.theme.OnAccent.copy(alpha = 0.25f), radius = size.minDimension / 2f - w / 2f, style = Stroke(w))
                drawArc(com.abhi.musicapp.ui.theme.OnAccent, -90f, 360f * progress, false, topLeft = androidx.compose.ui.geometry.Offset(w / 2f, w / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            }
            Icon(
                painterResource(if (state is AppUpdater.State.Ready) R.drawable.hi_tick else R.drawable.hi_update),
                contentDescription = null, tint = com.abhi.musicapp.ui.theme.OnAccent, modifier = Modifier.size(if (downloading) 13.dp else 18.dp),
            )
        }
        Text(label, fontFamily = GeistMono, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = com.abhi.musicapp.ui.theme.OnAccent, maxLines = 1)
    }
}
