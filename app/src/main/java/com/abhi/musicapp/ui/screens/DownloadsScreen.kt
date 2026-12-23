package com.abhi.musicapp.ui.screens

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
enum class DlFixture { None, LinkAdded, Loading, Songs, Copies }

private enum class Source { YOUTUBE, SPOTIFY }

/**
 * Download Playlist (Figma 59-888 .. 59-1231). Pick Spotify or YouTube, paste a playlist or video link,
 * tap the download button to list its songs, drop any you don't want (X), then "+ add all Songs" queues them. The
 * queue keeps running in the background; "Downloads" opens its progress. Use only for audio you have the right to save.
 */
@Composable
fun DownloadsScreen(onBack: () -> Unit, fixture: DlFixture = DlFixture.None, onOpenQueue: () -> Unit = {}, onOpenPlaylist: (String) -> Unit = {}, startWithSpotify: Boolean = false, startLink: String = "") {
    val ctx = LocalContext.current
    val live = fixture == DlFixture.None
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(if (startWithSpotify) Source.SPOTIFY else Source.YOUTUBE) }
    var playlistName by remember { mutableStateOf("") }
    var link by remember { mutableStateOf(if (live) startLink else "www.youtube/playlist") }
    var loading by remember { mutableStateOf(fixture == DlFixture.Loading) }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<RemotePlaylist?>(if (fixture == DlFixture.Songs || fixture == DlFixture.Copies) RemotePlaylist("Liked videos",
        listOf("Rolling in the Deep" to "Adele", "Shape of You" to "Ed Sheeran", "Stay" to "Justin Bieber", "Blinding Lights" to "The Weeknd").mapIndexed { i, (t, a) -> RemoteTrack("f$i", t, a, 0, "") }) else null) }
    var removed by remember { mutableStateOf(setOf<String>()) }
    var queued by remember { mutableStateOf(false) }
    // Songs of the list that are on the phone already: skipped, unless the user wants them anyway.
    var copies by remember { mutableStateOf<Map<String, Long>>(if (fixture == DlFixture.Copies) mapOf("f1" to 1L, "f3" to 2L) else emptyMap()) }
    var anyway by remember { mutableStateOf(false) }
    if (live) LaunchedEffect(Unit) { DownloadCenter.load(ctx); runCatching { DownloadEngine.current.prepare(ctx) } } // awake by the time a link is pasted
    val jobs by DownloadCenter.jobs.collectAsState()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val fetch: () -> Unit = {
        // The link itself says where it is from.
        val from = link.trim().let { if (com.abhi.musicapp.download.SpotifyPlaylists.isSpotifyLink(it)) Source.SPOTIFY else if (isYouTubeLink(it)) Source.YOUTUBE else null }
        if (from != null) source = from
        if (live && link.isNotBlank() && from == null) { error = "Paste a Spotify or YouTube link."; found = null }
        else if (live && link.isNotBlank() && !loading) {
            keyboard?.hide(); loading = true; error = null; found = null; removed = emptySet(); queued = false; copies = emptyMap(); anyway = false
            scope.launch {
                try {
                    val l = link.trim()
                    val list = if (source == Source.SPOTIFY) com.abhi.musicapp.download.SpotifyPlaylists.read(l) else com.abhi.musicapp.online.YouTubeData.read(ctx, l)
                    val here = com.abhi.musicapp.download.OnPhone(com.abhi.musicapp.library.LibraryRepository.querySongsAsync(ctx), DownloadCenter.jobs.value)
                    copies = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { list.tracks.mapNotNull { t -> here.of(t)?.let { t.id to it.id } }.toMap() }
                    playlistName = list.title; found = list
                    // One new song: there is nothing to choose, so it starts at once.
                    list.tracks.singleOrNull()?.takeIf { source == Source.YOUTUBE && copies.isEmpty() }?.let { t -> DownloadCenter.enqueue(ctx, "YouTube", listOf(t), again = true); queued = true; com.abhi.musicapp.ui.quiet.Flight.throwIn("https://i.ytimg.com/vi/${t.id}/hqdefault.jpg", t.title) }
                }
                catch (e: DownloadException) { error = e.message }
                catch (e: Exception) { error = "That link couldn't be read: ${e.message ?: "unknown error"}." }
                loading = false
            }
        }
    }

    if (live) LaunchedEffect(Unit) { if (startLink.isNotBlank()) fetch() }
    val pl = found
    var renaming by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = if (pl != null) 112.dp else 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column {
                com.abhi.musicapp.ui.components.PageHeader("Download", onBack) { com.abhi.musicapp.ui.quiet.DownloadButton(onClick = onOpenQueue) }
            }
        }
        item {
            // Link field with Paste, and the download button (spins while the playlist is read).
            Row(Modifier.fillMaxWidth().height(com.abhi.musicapp.ui.components.InputSpec.Height), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.abhi.musicapp.ui.components.InputBox(
                    link, { v -> val pasted = v.length - link.length > 10; link = v; error = null; if (live && pasted && (isYouTubeLink(v) || com.abhi.musicapp.download.SpotifyPlaylists.isSpotifyLink(v.trim()))) fetch() }, "Spotify or YouTube link", modifier = Modifier.weight(1f), enabled = live,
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
        if (found == null && error == null && !loading) item {
            Text("Playlists must be public", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
        }
        error?.let { e -> item { Text(e, fontFamily = GeistMono, fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFE5484D), modifier = Modifier.padding(top = 4.dp)) } }
        if (loading) item {
            Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(musicBlob("loading")), null, tint = GrayText, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(8.dp))
                Text("Loading playlist", fontSize = 14.sp, color = InkBlack)
                Text("A few seconds", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
            }
        }
        if (pl != null) {
            val chosen = pl.tracks.filterNot { it.id in removed }; val get = if (anyway) chosen else chosen.filterNot { it.id in copies }; val have = chosen.count { it.id in copies }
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
                            val doneCount = get.count { byId[it.id]?.status == DownloadJob.Status.DONE }
                            Text(
                                if (queued) (if (doneCount == get.size) "All here" else "Downloading · $doneCount of ${get.size}")
                                else (if (chosen.size == 1) "1 song" else if (source == Source.SPOTIFY && pl.tracks.size == com.abhi.musicapp.download.SpotifyPlaylists.EMBED_LIMIT) "first ${chosen.size} songs" else "${chosen.size} songs") + " · " + (if (source == Source.SPOTIFY) "Spotify" else "YouTube"),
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
                        val done = get.count { byId[it.id]?.status == DownloadJob.Status.DONE }
                        val f = if (get.isEmpty()) 1f else done.toFloat() / get.size
                        Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Panel)) {
                            Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(Orangs))
                        }
                    }
                    if (have > 0 && !queued) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp).testTag("copies")) {
                        Text(if (chosen.size == 1) "Already on your phone" else "$have already on your phone", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                        Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(4.dp)) {
                            listOf(false to "Skip", true to "Download anyway").forEach { (v, label) -> val on = v == anyway
                                Box(Modifier.weight(if (v) 1.6f else 1f).heightIn(min = 44.dp).clip(RoundedCornerShape(9.dp)).background(if (on) InkBlack else androidx.compose.ui.graphics.Color.Transparent).clickable { anyway = v }.semantics { selected = on }.testTag("copies_$label"), contentAlignment = Alignment.Center) {
                                    Text(label, fontFamily = GeistMono, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) Bg else GrayText) } }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    chosen.forEachIndexed { i, t ->
                        if (i > 0) Box(Modifier.padding(start = 50.dp).fillMaxWidth().height(1.dp).background(Hairline))
                        TrackRow(i + 1, t.title, t.artist.ifBlank { "Unknown artist" }, byId[t.id].takeIf { queued }, skipped = !anyway && t.id in copies) { if (!queued) removed = removed + t.id }
                    }
                    if (chosen.isEmpty()) Text("No songs left.", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, modifier = Modifier.padding(16.dp))
                }
            }
            item { Text("Only download audio you have the right to save.", fontFamily = GeistMono, fontSize = 10.sp, color = GrayText, modifier = Modifier.padding(top = 4.dp, start = 4.dp)) }
        }
    }
    // One action, pinned where the thumb is: download, then a way to the download list.
    if (pl != null) {
        val chosen = pl.tracks.filterNot { it.id in removed }; val get = if (anyway) chosen else chosen.filterNot { it.id in copies }; val list = chosen.size > 1
        val whole = queued && list && get.all { t -> jobs.any { it.trackId == t.id && it.status == DownloadJob.Status.DONE } } // all of it is here: the next step is to listen
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Bg)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            val enabled = live && (queued || get.isNotEmpty() || list)
            Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding().fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
                .background(if (whole) Orangs else if (queued) Raised else if (get.isEmpty() && !list) Panel else Orangs)
                .then(if (queued && !whole) Modifier.border(1.dp, Hairline, RoundedCornerShape(12.dp)) else Modifier)
                .clickable(enabled = enabled) {
                    if (whole) onOpenPlaylist(playlistName.trim().ifBlank { pl.title }) else if (queued) onOpenQueue()
                    else { renaming = false; val name = playlistName.trim().ifBlank { pl.title }
                        // The playlist is whole all the same: skipped songs are put in it from the phone.
                        val here = chosen.filterNot { t -> get.any { it.id == t.id } }.mapNotNull { copies[it.id] }
                        if (list && here.isNotEmpty()) { val store = com.abhi.musicapp.library.PlaylistStore(ctx); if (store.load().none { it.name == name }) store.create(name); store.addSongs(name, here) }
                        if (get.isNotEmpty()) { DownloadCenter.enqueue(ctx, name, get, asPlaylist = list, again = true); com.abhi.musicapp.ui.quiet.Flight.throwIn(null, pl.title) }
                        queued = true }
                }.testTag("addAll"), contentAlignment = Alignment.Center) {
                Text(when { whole -> "Open the playlist"; queued -> "View downloads"; get.isEmpty() -> if (list) "Make the playlist" else "Nothing to download"; get.size == 1 -> "Download 1 song"; else -> "Download ${get.size} songs" },
                    fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    color = if (whole) OnAccent else if (queued) InkBlack else if (get.isEmpty() && !list) GrayText else OnAccent)
            }
        }
    }
    }
}

/** One numbered song row inside the playlist card; X before queueing, download state after. */
@Composable
private fun TrackRow(n: Int, title: String, sub: String, job: DownloadJob?, skipped: Boolean = false, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(n.toString().padStart(2, '0'), fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, modifier = Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = if (skipped) GrayText else InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (skipped) "On your phone" else sub, fontSize = 12.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (skipped) Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.hi_tick), "Skipped", tint = GrayText, modifier = Modifier.size(18.dp)) }
        else if (job == null) Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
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
