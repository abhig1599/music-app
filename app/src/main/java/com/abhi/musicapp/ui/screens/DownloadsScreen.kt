package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.download.DownloadCenter
import com.abhi.musicapp.download.DownloadEngine
import com.abhi.musicapp.download.DownloadException
import com.abhi.musicapp.download.DownloadJob
import com.abhi.musicapp.download.RemotePlaylist
import com.abhi.musicapp.download.RemoteTrack
import com.abhi.musicapp.ui.components.musicBlob
import com.abhi.musicapp.ui.theme.Contrast
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.OnContrast
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Raised
import kotlinx.coroutines.launch

/** Figma states of the Download playlist flow (nodes 59-888 / 59-1056 / 59-1147 / list frames), for render tests. */
enum class DlFixture { None, LinkAdded, Loading, Songs }

private enum class Source { YOUTUBE, SPOTIFY }

/**
 * Download Playlist (Figma 59-888 .. 59-1231). Pick YouTube (Spotify is coming soon), paste a playlist or video link,
 * tap the download button to list its songs, drop any you don't want (X), then "+ add all Songs" queues them. The
 * queue keeps running in the background; "Downloads" opens its progress. Use only for audio you have the right to save.
 */
@Composable
fun DownloadsScreen(onBack: () -> Unit, fixture: DlFixture = DlFixture.None, onOpenQueue: () -> Unit = {}, startWithSpotify: Boolean = false) {
    val ctx = LocalContext.current
    val live = fixture == DlFixture.None
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(if (startWithSpotify) Source.SPOTIFY else Source.YOUTUBE) }
    var playlistName by remember { mutableStateOf("") }
    var link by remember { mutableStateOf(if (live) "" else "www.youtube/playlist") }
    var loading by remember { mutableStateOf(fixture == DlFixture.Loading) }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<RemotePlaylist?>(if (fixture == DlFixture.Songs) RemotePlaylist("Liked videos",
        listOf("Rolling in the Deep" to "Adele", "Shape of You" to "Ed Sheeran", "Stay" to "Justin Bieber", "Blinding Lights" to "The Weeknd").mapIndexed { i, (t, a) -> RemoteTrack("f$i", t, a, 0, "") }) else null) }
    var removed by remember { mutableStateOf(setOf<String>()) }
    var queued by remember { mutableStateOf(false) }
    if (live) LaunchedEffect(Unit) { DownloadCenter.load(ctx) }
    val jobs by DownloadCenter.jobs.collectAsState()
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val fetch: () -> Unit = {
        if (live && link.isNotBlank() && !loading) {
            keyboard?.hide(); loading = true; error = null; found = null; removed = emptySet(); queued = false
            scope.launch {
                try { found = DownloadEngine.current.inspect(ctx, link.trim()).also { playlistName = it.title } }
                catch (e: DownloadException) { error = e.message }
                catch (e: Exception) { error = "That link couldn't be read: ${e.message ?: "unknown error"}." }
                loading = false
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 41.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Raised).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.hi_back), "Back", tint = InkBlack, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    val activeCount = jobs.count { it.status != DownloadJob.Status.DONE }
                    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(Panel).clickable(onClick = onOpenQueue).padding(horizontal = 10.dp, vertical = 8.dp).testTag("openDownloads"),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Downloads", fontFamily = GeistMono, fontSize = 14.sp, color = InkBlack)
                        if (activeCount > 0) { Spacer(Modifier.width(6.dp)); Text("$activeCount", fontFamily = GeistMono, fontSize = 12.sp, color = Orangs) }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(if (live) "Download Playlist" else "Downlaod Playlist", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkBlack)
                Spacer(Modifier.height(20.dp))
                // Source: Spotify (coming soon) and YouTube. The active one is solid orange (the 10% accent), the other neutral.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val sp = source == Source.SPOTIFY
                    Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (sp) Orangs else Raised).clickable { source = Source.SPOTIFY }
                        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.hi_spotify), null, tint = if (sp) OnAccent else InkBlack, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Spotify", fontFamily = GeistMono, fontSize = 13.sp, fontWeight = if (sp) FontWeight.Medium else FontWeight.Normal, color = if (sp) OnAccent else InkBlack)
                    }
                    val yt = source == Source.YOUTUBE
                    Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (yt) Orangs else Raised).clickable { source = Source.YOUTUBE }
                        .padding(horizontal = 16.dp).testTag("sourceYouTube"), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.hi_youtube), null, tint = if (yt) OnAccent else InkBlack, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("YouTube", fontFamily = GeistMono, fontSize = 13.sp, fontWeight = if (yt) FontWeight.Medium else FontWeight.Normal, color = if (yt) OnAccent else InkBlack)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (source == Source.SPOTIFY) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.hi_spotify), null, tint = GrayText, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Spotify is coming soon", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                    Spacer(Modifier.height(6.dp))
                    Text("Use a YouTube playlist link for now.", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, textAlign = TextAlign.Center)
                }
            }
            return@LazyColumn
        }
        item {
            // Link field with Paste, and the download button (spins while the playlist is read).
            Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp)).background(Raised).border(1.dp, Hairline, RoundedCornerShape(10.dp))
                    .padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (link.isEmpty()) Text("Add playlist link...", fontSize = 15.sp, color = GrayText, maxLines = 1)
                        BasicTextField(link, { link = it; error = null }, singleLine = true, enabled = live,
                            textStyle = TextStyle(fontSize = 15.sp, color = InkBlack), cursorBrush = androidx.compose.ui.graphics.SolidColor(Orangs),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { fetch() }), modifier = Modifier.fillMaxWidth().testTag("playlistLink"))
                    }
                    if (link.isEmpty()) Text("Paste", fontFamily = GeistMono, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = OnAccent,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Orangs).clickable(enabled = live) { clip.getText()?.text?.trim()?.let { link = it } }
                            .padding(horizontal = 10.dp, vertical = 6.dp))
                }
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(if (link.isNotBlank()) Orangs else Raised)
                    .clickable(enabled = link.isNotBlank() && !loading) { fetch() }.testTag("fetchPlaylist"), contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = if (link.isNotBlank()) OnAccent else InkBlack, strokeWidth = 2.dp)
                    else Icon(painterResource(R.drawable.hi_download), "Read playlist", tint = if (link.isNotBlank()) OnAccent else InkBlack, modifier = Modifier.size(20.dp))
                }
            }
        }
        error?.let { e -> item { Text(e, fontFamily = GeistMono, fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFE5484D), modifier = Modifier.padding(top = 4.dp)) } }
        if (loading) item {
            Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(musicBlob("loading")), null, tint = GrayText, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(8.dp))
                Text("Loading playlist", fontSize = 14.sp, color = InkBlack)
                Text("The first time can take a few seconds", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
            }
        }
        val pl = found
        if (pl != null) {
            val chosen = pl.tracks.filterNot { it.id in removed }
            val byId = jobs.associateBy { it.trackId }
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    if (queued) {
                        // Figma "Start Downloading / downloaded 10 songs".
                        val doneCount = chosen.count { byId[it.id]?.status == DownloadJob.Status.DONE }
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(painterResource(musicBlob(pl.title)), null, tint = Orangs, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(if (doneCount == chosen.size) "All downloaded" else "Downloading", fontSize = 14.sp, color = InkBlack)
                            Text("downloaded $doneCount of ${chosen.size} songs", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
                        }
                    } else {
                        Text("${chosen.size} songs", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
                        Spacer(Modifier.height(8.dp))
                        // Saved as a playlist under this name (the YouTube playlist's own title unless you change it).
                        Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(Raised).border(1.dp, Hairline, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Playlist", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
                            Spacer(Modifier.width(10.dp))
                            BasicTextField(playlistName, { playlistName = it }, singleLine = true, enabled = live,
                                textStyle = TextStyle(fontSize = 15.sp, color = InkBlack), cursorBrush = androidx.compose.ui.graphics.SolidColor(Orangs),
                                modifier = Modifier.weight(1f).testTag("playlistName"))
                            Icon(painterResource(R.drawable.hi_playlist_add), null, tint = GrayText, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (chosen.isEmpty()) Panel else Orangs)
                            .clickable(enabled = live && chosen.isNotEmpty()) { DownloadCenter.enqueue(ctx, playlistName.trim().ifBlank { pl.title }, chosen); queued = true }.testTag("addAll"),
                            contentAlignment = Alignment.Center) {
                            Text("+ add all Songs", fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (chosen.isEmpty()) GrayText else OnAccent)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Only download audio you have the right to save.", fontFamily = GeistMono, fontSize = 10.sp, color = GrayText)
                    }
                }
            }
            items(chosen.size, key = { chosen[it].id }) { i ->
                val t = chosen[i]
                TrackRow(t.title, t.artist.ifBlank { "Unknown artist" }, byId[t.id].takeIf { queued }) {
                    if (!queued) removed = removed + t.id
                }
            }
        }
    }
}

/** One song: placeholder art, title, "by artist", and the right-hand state (X before queueing; status after). */
@Composable
private fun TrackRow(title: String, sub: String, job: DownloadJob?, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).background(Raised).border(1.dp, Hairline, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Panel), contentAlignment = Alignment.Center) {
            Icon(painterResource(musicBlob(title)), null, tint = GrayText, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("by $sub", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (job == null) Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.hi_close), "Remove $title", tint = InkBlack, modifier = Modifier.size(20.dp))
        } else JobState(job)
    }
}

/** Figma Download Detail states: ! failed, orange ring while downloading, filled check when done, empty ring while waiting. */
@Composable
internal fun JobState(job: DownloadJob) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        when (job.status) {
            DownloadJob.Status.DONE -> Icon(painterResource(R.drawable.hi_check_circle), "Downloaded", tint = Orangs, modifier = Modifier.size(24.dp))
            DownloadJob.Status.FAILED -> Icon(painterResource(R.drawable.hi_alert), "Failed", tint = androidx.compose.ui.graphics.Color(0xFFE5484D), modifier = Modifier.size(24.dp))
            DownloadJob.Status.DOWNLOADING -> {
                val ring = Orangs; val track = Panel
                val p by androidx.compose.animation.core.animateFloatAsState(job.progress, label = "dlRing")
                Canvas(Modifier.size(26.dp)) {
                    val w = 2.5.dp.toPx()
                    drawCircle(track, radius = size.minDimension / 2f - w / 2f, style = Stroke(w))
                    drawArc(ring, -90f, 360f * p, false, topLeft = androidx.compose.ui.geometry.Offset(w / 2f, w / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                }
                Icon(painterResource(R.drawable.hi_pause), null, tint = InkBlack, modifier = Modifier.size(11.dp))
            }
            DownloadJob.Status.PENDING -> {
                val track = Panel
                Canvas(Modifier.size(26.dp)) { drawCircle(track, radius = size.minDimension / 2f - 1.25.dp.toPx(), style = Stroke(2.5.dp.toPx())) }
            }
        }
    }
}
