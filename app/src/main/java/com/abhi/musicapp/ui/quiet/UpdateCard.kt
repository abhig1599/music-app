package com.abhi.musicapp.ui.quiet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette
import com.abhi.musicapp.update.AppUpdater

/** A new version: its number, what is new, and the one step to take next. Takes no room when there is none. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier, fixture: AppUpdater.State? = null) {
    val ctx = LocalContext.current; val real by AppUpdater.state.collectAsState(); val s = fixture ?: real
    if (s is AppUpdater.State.None) return
    val version = when (s) { is AppUpdater.State.Available -> s.version; is AppUpdater.State.Downloading -> s.version; is AppUpdater.State.Ready -> s.version; is AppUpdater.State.Failed -> s.version; AppUpdater.State.None -> "" }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.panel).padding(16.dp).testTag("updateCard")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("New version", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = InkBlack)
                Mono(when (s) { is AppUpdater.State.Downloading -> "downloading ${(s.fraction * 100).toInt()}%"; is AppUpdater.State.Ready -> "$version, ready"; is AppUpdater.State.Failed -> "download failed"; else -> version }, size = 12)
            }
            when (s) {
                is AppUpdater.State.Available -> PageButton("Download", { AppUpdater.download(ctx) })
                is AppUpdater.State.Failed -> PageButton("Try again", { AppUpdater.download(ctx) })
                is AppUpdater.State.Ready -> PageButton("Install", { AppUpdater.install(ctx) }, primary = true)
                else -> {}
            }
        }
        if (s is AppUpdater.State.Downloading) Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Palette.dimTick)) { Box(Modifier.fillMaxWidth(s.fraction.coerceIn(0.02f, 1f)).height(4.dp).clip(CircleShape).background(Orangs)) }
        if (s is AppUpdater.State.Available && s.notes.isNotEmpty()) Column(Modifier.padding(top = 10.dp)) { s.notes.take(3).forEach { Text(it, fontSize = 14.sp, lineHeight = 21.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    }
}
