package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.layout.heightIn
import com.abhi.musicapp.ui.theme.Bg
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
 * Download Playlist (Figma 59-888 .. 59-1231). Pick Spotify or YouTube, paste a playlist or video link,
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
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val fetch: () -> Unit = {
        val wrongSource = when {
            source == Source.SPOTIFY && !com.abhi.musicapp.download.SpotifyPlaylists.isSpotifyLink(link.trim()) ->
                "Only Spotify playlist links work here. For a YouTube link, switch to YouTube."
            source == Source.YOUTUBE && !isYouTubeLink(link.trim()) ->
                "Only YouTube links work here. For a Spotify link, switch to Spotify."
            else -> null
        }
        if (live && link.isNotBlank() && wrongSource != null) { error = wrongSource; found = null }
        else if (live && link.isNotBlank() && !loading) {
            keyboard?.hide(); loading = true; error = null; found = null; removed = emptySet(); queued = false
            scope.launch {
                try {
                    val l = link.trim()
                    found = (if (source == Source.SPOTIFY) com.abhi.musicapp.download.SpotifyPlaylists.read(l)
                        else DownloadEngine.current.inspect(ctx, l)).also { playlistName = it.title }
                }
                catch (e: DownloadException) { error = e.message }
                catch (e: Exception) { error = "That link couldn't be read: ${e.message ?: "unknown error"}." }
                loading = false
            }
        }
    }

    val pl = found
    var renaming by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 41.dp, bottom = if (pl != null) 112.dp else 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                // Source: Spotify and YouTube. The active one uses the neutral selected fill; orange is kept for the main action.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val sp = source == Source.SPOTIFY
                    Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (sp) com.abhi.musicapp.ui.theme.SelectedFill else Raised).clickable { if (source != Source.SPOTIFY) { source = Source.SPOTIFY; link = ""; found = null; error = null; queued = false } }
                        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.hi_spotify), null, tint = if (sp) com.abhi.musicapp.ui.theme.OnSelected else InkBlack, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Spotify", fontFamily = GeistMono, fontSize = 13.sp, fontWeight = if (sp) FontWeight.Medium else FontWeight.Normal, color = if (sp) com.abhi.musicapp.ui.theme.OnSelected else InkBlack)
                    }
                    val yt = source == Source.YOUTUBE
                    Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (yt) com.abhi.musicapp.ui.theme.SelectedFill else Raised).clickable { if (source != Source.YOUTUBE) { source = Source.YOUTUBE; link = ""; found = null; error = null; queued = false } }
                        .padding(horizontal = 16.dp).testTag("sourceYouTube"), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.hi_youtube), null, tint = if (yt) com.abhi.musicapp.ui.theme.OnSelected else InkBlack, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("YouTube", fontFamily = GeistMono, fontSize = 13.sp, fontWeight = if (yt) FontWeight.Medium else FontWeight.Normal, color = if (yt) com.abhi.musicapp.ui.theme.OnSelected else InkBlack)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        item {
            // Link field with Paste, and the download button (spins while the playlist is read).
            Row(Modifier.fillMaxWidth().height(com.abhi.musicapp.ui.components.InputSpec.Height), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.abhi.musicapp.ui.components.InputBox(
                    link, { link = it; error = null }, if (source == Source.SPOTIFY) "Spotify playlist link" else "YouTube playlist or video link", modifier = Modifier.weight(1f), enabled = live,
                    fieldModifier = Modifier.testTag("playlistLink"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { fetch() }),
                )
                // Primary only while it is the next step (a link typed, nothing loaded); once a playlist shows, the pinned
                // Download button is the one primary action and this becomes a secondary button.
                val fetchPrimary = link.isNotBlank() && found == null
                val fetchShape = RoundedCornerShape(com.abhi.musicapp.ui.components.InputSpec.Radius)
                Box(Modifier.size(com.abhi.musicapp.ui.components.InputSpec.Height).clip(fetchShape).background(if (fetchPrimary) Orangs else Raised)
                    .then(if (fetchPrimary) Modifier else Modifier.border(1.dp, Hairline, fetchShape))
                    .clickable(enabled = link.isNotBlank() && !loading) { fetch() }.testTag("fetchPlaylist"), contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = if (fetchPrimary) OnAccent else InkBlack, strokeWidth = 2.dp)
                    else Icon(painterResource(R.drawable.hi_download), "Read playlist", tint = if (fetchPrimary) OnAccent else InkBlack, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (source == Source.SPOTIFY && found == null && error == null && !loading) item {
            Text("Public playlists · first ${com.abhi.musicapp.download.SpotifyPlaylists.EMBED_LIMIT} songs", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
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
        if (pl != null) {
            val chosen = pl.tracks.filterNot { it.id in removed }
            val byId = jobs.associateBy { it.trackId }
            item {
                // The playlist as one bordered card: header (name, count, rename), then the numbered song list.
                val shape = RoundedCornerShape(16.dp)
                Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape).testTag("playlistCard")) {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Panel), contentAlignment = Alignment.Center) {
                            Icon(painterResource(if (source == Source.SPOTIFY) R.drawable.hi_spotify else R.drawable.hi_youtube), null, tint = InkBlack, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(playlistName.ifBlank { pl.title }, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val doneCount = chosen.count { byId[it.id]?.status == DownloadJob.Status.DONE }
                            Text(
                                if (queued) (if (doneCount == chosen.size) "All ${chosen.size} downloaded" else "Downloading · $doneCount of ${chosen.size}")
                                else (if (chosen.size == 1) "1 song" else "${chosen.size} songs") + " · " + (if (source == Source.SPOTIFY) "Spotify" else "YouTube"),
                                fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, maxLines = 1)
                        }
                        if (!queued && live) Text(if (renaming) "Done" else "Rename", fontFamily = GeistMono, fontSize = 12.sp, color = InkBlack,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Panel).clickable { renaming = !renaming }.padding(horizontal = 10.dp, vertical = 7.dp).testTag("renamePlaylist"))
                    }
                    if (renaming && !queued) Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                        com.abhi.musicapp.ui.components.InputBox(playlistName, { playlistName = it }, "Playlist name", fieldModifier = Modifier.testTag("playlistName"),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { renaming = false; keyboard?.hide() }))
                    }
                    if (queued) {
                        val done = chosen.count { byId[it.id]?.status == DownloadJob.Status.DONE }
                        val f = if (chosen.isEmpty()) 0f else done.toFloat() / chosen.size
                        Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Panel)) {
                            Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(Orangs))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    chosen.forEachIndexed { i, t ->
                        if (i > 0) Box(Modifier.padding(start = 50.dp).fillMaxWidth().height(1.dp).background(Hairline))
                        TrackRow(i + 1, t.title, t.artist.ifBlank { "Unknown artist" }, byId[t.id].takeIf { queued }) { if (!queued) removed = removed + t.id }
                    }
                    if (chosen.isEmpty()) Text("No songs left. Load the link again to start over.", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(16.dp))
                }
            }
            item { Text("Only download audio you have the right to save.", fontFamily = GeistMono, fontSize = 10.sp, color = GrayText, modifier = Modifier.padding(top = 4.dp, start = 4.dp)) }
        }
    }
    // One action, pinned where the thumb is: download, then a way to the download list.
    if (pl != null) {
        val chosen = pl.tracks.filterNot { it.id in removed }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Bg)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            val enabled = live && (queued || chosen.isNotEmpty())
            Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding().fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
                .background(if (queued) Raised else if (chosen.isEmpty()) Panel else Orangs)
                .then(if (queued) Modifier.border(1.dp, Hairline, RoundedCornerShape(12.dp)) else Modifier)
                .clickable(enabled = enabled) {
                    if (queued) onOpenQueue()
                    else { renaming = false; DownloadCenter.enqueue(ctx, playlistName.trim().ifBlank { pl.title }, chosen); queued = true }
                }.testTag("addAll"), contentAlignment = Alignment.Center) {
                Text(when { queued -> "View downloads"; chosen.size == 1 -> "Download 1 song"; else -> "Download ${chosen.size} songs" },
                    fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    color = if (queued) InkBlack else if (chosen.isEmpty()) GrayText else OnAccent)
            }
        }
    }
    }
}

/** One numbered song row inside the playlist card; X before queueing, download state after. */
@Composable
private fun TrackRow(n: Int, title: String, sub: String, job: DownloadJob?, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(n.toString().padStart(2, '0'), fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, modifier = Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 12.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (job == null) Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.hi_close), "Remove $title", tint = GrayText, modifier = Modifier.size(16.dp))
        } else JobState(job)
    }
}

/** Accepts youtube.com (www, m, music) and youtu.be links. */
internal fun isYouTubeLink(link: String): Boolean =
    Regex("""^(https?://)?([a-z0-9-]+\.)?(youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE).containsMatchIn(link.trim())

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
