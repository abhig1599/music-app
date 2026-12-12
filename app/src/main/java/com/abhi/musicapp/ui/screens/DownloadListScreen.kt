package com.abhi.musicapp.ui.screens

import androidx.compose.runtime.collectAsState
import com.abhi.musicapp.download.DownloadJob.Status as S
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import com.abhi.musicapp.ui.theme.GrayText

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite

/**
 * Figma "Download Detail" (59-2079). FIXTURE ONLY: no download engine exists (source/ToS question open), so no route points here.
 * Geometry estimated from the 68% view (rows ~72dp, gap 6); not Design-panel reads. Row states: 0 error "!", 1 progress+pause, 2 done check, 3 X.
 */
private val RowFill: androidx.compose.ui.graphics.Color @androidx.compose.runtime.Composable get() = com.abhi.musicapp.ui.theme.Raised // SAMPLED from reference pixels (Figma panel shows "White" fill; opacity not read)
private val RowStroke: androidx.compose.ui.graphics.Color @androidx.compose.runtime.Composable get() = com.abhi.musicapp.ui.theme.GrayLight // Figma panel: D9D9D9, 1, Inside
private val Bg2Fill: androidx.compose.ui.graphics.Color @androidx.compose.runtime.Composable get() = com.abhi.musicapp.ui.theme.Palette.panel // Figma token Bg 2

@Composable
fun DownloadListFixture(onBack: () -> Unit = {}) {
    val inkC = InkBlack
    FigmaPage("Downloads", onBack, titleSize = 30.sp, chevronBack = true, trailing = {
        Text("Pause all", fontFamily = GeistMono, fontSize = 18.sp, lineHeight = 23.sp, softWrap = false, color = InkBlack,
            modifier = Modifier.clip(RoundedCornerShape(8.72.dp)).background(Bg2Fill).padding(7.dp))
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Row(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp)).background(RowFill).horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { // Figma Group 5: 475x46, radius 10, White fill band (chip inset ~5 is measured from capture) // Figma row overflows the frame (more chips off-screen)
                listOf(Triple("All", "20", true), Triple("Pending", "02", false), Triple("Downloaded", "06", false)).forEach { (t, n, sel) ->
                    val c = if (sel) com.abhi.musicapp.ui.theme.OnSelected else InkBlack
                    Row(Modifier.clip(RoundedCornerShape(8.72.dp)).background(if (sel) com.abhi.musicapp.ui.theme.SelectedFill else Bg2Fill).padding(6.97.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.62.dp), verticalAlignment = Alignment.Top) {
                        Text(t, fontFamily = GeistMono, fontSize = 18.sp, lineHeight = 23.sp, color = c, softWrap = false) // Figma: Geist Mono Regular 18
                        Text(n, fontSize = 13.21.sp, lineHeight = 15.sp, color = c, softWrap = false) // Figma: Inter Regular 12.21 (system sans stands in)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 1, 2, 3).forEach { state ->
                    Row(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(10.dp)).background(RowFill).border(1.dp, RowStroke, RoundedCornerShape(10.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(50.dp).clip(RoundedCornerShape(8.dp)).background(GrayLight)) // photo not shipped
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Rolling in the Deep", fontSize = 18.sp, fontWeight = FontWeight.Normal, color = InkBlack)
                            Text("Playlist Name", fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                        }
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            when (state) {
                                0 -> Box(Modifier.size(26.67.dp).border(2.dp, InkBlack, CircleShape), contentAlignment = Alignment.Center) { Text("!", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = InkBlack) }
                                1 -> { CircularProgressIndicator(progress = { 0.6f }, color = Orangs, trackColor = GrayLight, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(2) { Box(Modifier.width(2.dp).height(8.dp).clip(RoundedCornerShape(1.dp)).background(InkBlack)) } } } // pause bar sizes INFERRED, not read
                                2 -> Box(Modifier.size(24.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.Contrast), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, null, tint = com.abhi.musicapp.ui.theme.OnContrast, modifier = Modifier.size(14.dp)) }
                                else -> androidx.compose.foundation.Canvas(Modifier.size(12.dp)) { // Figma: 12x12 vector in 24x24 frame, 2px round Black stroke
                                    val w = 2.dp.toPx()
                                    drawLine(inkC, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, size.height), w, androidx.compose.ui.graphics.StrokeCap.Round)
                                    drawLine(inkC, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), w, androidx.compose.ui.graphics.StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Downloads (Figma "Download Detail" 59-2079): Pause all / Resume all, tabs All / Pending / Downloaded / Failed with
 * counts, and each song's state. Tap a failed song to try again, a downloaded one to play it; X removes it from
 * this list (a downloaded song stays in your library).
 */
@androidx.compose.runtime.Composable
fun DownloadQueueScreen(onBack: () -> Unit, onOpenPlayer: () -> Unit, onAddPlaylist: () -> Unit = {}) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.abhi.musicapp.download.DownloadCenter.load(ctx) }
    val jobs by com.abhi.musicapp.download.DownloadCenter.jobs.collectAsState()
    val paused by com.abhi.musicapp.download.DownloadCenter.paused.collectAsState()
    var tab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val tabs = listOf(
        "All" to jobs,
        "Pending" to jobs.filter { it.status == S.PENDING || it.status == S.DOWNLOADING },
        "Downloaded" to jobs.filter { it.status == S.DONE },
        "Failed" to jobs.filter { it.status == S.FAILED },
    )
    val shown = tabs[tab].second
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 41.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column {
                Box(Modifier.size(44.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.Raised).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_back), "Back", tint = InkBlack, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Downloads", fontSize = 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = InkBlack, modifier = Modifier.weight(1f))
                    val busy = jobs.any { it.status == S.PENDING || it.status == S.DOWNLOADING }
                    if (busy || paused) Text(if (paused) "Resume all" else "Pause all", fontFamily = GeistMono, fontSize = 14.sp, color = InkBlack,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(com.abhi.musicapp.ui.theme.Panel)
                            .clickable { if (paused) com.abhi.musicapp.download.DownloadCenter.resumeAll(ctx) else com.abhi.musicapp.download.DownloadCenter.pauseAll(ctx) }
                            .padding(horizontal = 10.dp, vertical = 8.dp).testTag("pauseAll"))
                }
                Spacer(Modifier.height(12.dp))
                // Start a new download from here too.
                Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Orangs).clickable(onClick = onAddPlaylist)
                    .testTag("addPlaylistLink"), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_link), null, tint = com.abhi.musicapp.ui.theme.OnAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download a playlist", fontFamily = GeistMono, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = com.abhi.musicapp.ui.theme.OnAccent)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabs.forEachIndexed { i, (label, list) ->
                        com.abhi.musicapp.ui.components.FilterChip(label, list.size.toString().padStart(2, '0'), active = tab == i) { tab = i }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (shown.isEmpty()) item {
            Text(if (jobs.isEmpty()) "Nothing downloaded yet. Add a YouTube playlist link on the Download Playlist page." else "Nothing here.",
                fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp))
        }
        items(shown.size, key = { shown[it].trackId }) { i ->
            val j = shown[i]
            Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).background(com.abhi.musicapp.ui.theme.Raised)
                .border(1.dp, com.abhi.musicapp.ui.theme.Hairline, RoundedCornerShape(12.dp))
                .clickable {
                    when (j.status) {
                        S.FAILED -> com.abhi.musicapp.download.DownloadCenter.retry(ctx, j.trackId)
                        S.DONE -> com.abhi.musicapp.library.LibraryRepository.lastSongs?.let { all ->
                            val song = all.firstOrNull { it.id == j.mediaId }
                            if (song != null) { com.abhi.musicapp.playback.PlayerManager.playAll(listOf(song), 0); onOpenPlayer() }
                        }
                        else -> {}
                    }
                }.padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Panel), contentAlignment = Alignment.Center) {
                    Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.ui.components.musicBlob(j.title)), null, tint = if (j.status == S.DOWNLOADING) com.abhi.musicapp.ui.theme.Orangs else GrayText, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(j.title, fontSize = 15.sp, color = InkBlack, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(if (j.status == S.FAILED) (j.error ?: "Failed") + " · tap to retry" else j.playlist, fontFamily = GeistMono, fontSize = 11.sp,
                        color = if (j.status == S.FAILED) androidx.compose.ui.graphics.Color(0xFFE5484D) else GrayText, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                JobState(j)
                Box(Modifier.size(36.dp).clip(CircleShape).clickable { com.abhi.musicapp.download.DownloadCenter.remove(ctx, j.trackId) }, contentAlignment = Alignment.Center) {
                    Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_close), "Remove ${j.title} from the list", tint = GrayText, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
