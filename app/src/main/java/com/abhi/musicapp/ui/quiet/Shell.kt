package com.abhi.musicapp.ui.quiet

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Arrangement
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.download.DownloadCenter
import com.abhi.musicapp.library.BinStore
import com.abhi.musicapp.library.Mine
import com.abhi.musicapp.library.PlaylistOnline
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.online.Charts
import com.abhi.musicapp.online.OnlineSource
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.SavedOnline
import com.abhi.musicapp.online.VideoQueue
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.playback.Session
import com.abhi.musicapp.ui.HomeMode
import com.abhi.musicapp.ui.components.DragToCancel
import com.abhi.musicapp.ui.screens.AddToPlaylistSheet
import com.abhi.musicapp.ui.screens.EditSongSheet
import com.abhi.musicapp.ui.screens.SleepTimerSheet
import com.abhi.musicapp.ui.screens.SpeedSheet
import com.abhi.musicapp.ui.screens.formatMs
import com.abhi.musicapp.ui.screens.openWeb
import com.abhi.musicapp.ui.screens.shareCurrent
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette
import kotlinx.coroutines.launch

/** The list of downloads, or, while there are none, the page where a link is pasted. */
internal fun downloadsRoute() = if (DownloadCenter.jobs.value.isEmpty()) "downloads?source=youtube" else "downloads/queue"

/** Height of the bar while a video plays in it. */
private const val BAR = 103

/**
 * The app: four places (now, find, mine, more) and what is playing. [go] opens one of the deeper pages by its route.
 *
 * The player page stays in place under the others, so a video goes on from where it was when the user comes back to it.
 */
@Composable
fun QuietShell(go: (String) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    remember { Quiet.begin(ctx); DownloadCenter.load(ctx); true }
    var changed by remember { mutableIntStateOf(0) }
    DisposableEffect(ctx) { // songs may have come or gone while another app was in front
        val owner = ctx as? androidx.lifecycle.LifecycleOwner
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) changed++ }
        owner?.lifecycle?.addObserver(o); onDispose { owner?.lifecycle?.removeObserver(o) }
    }
    LaunchedEffect(changed) { Library.refresh(ctx) }
    // Playlists brought from Spotify, YouTube Music and Apple Music: looked at whenever the app comes to the front.
    LaunchedEffect(changed) {
        val n = com.abhi.musicapp.online.SyncedPlaylists.refreshStale(ctx)
        if (n.songs > 0) Quiet.note = "${n.songs} new ${if (n.songs == 1) "song" else "songs"} in " + if (n.lists == 1) n.name else "${n.lists} playlists"
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.abhi.musicapp.online.SyncJob.plan(ctx); com.abhi.musicapp.update.UpdateJob.plan(ctx) }
    }
    LaunchedEffect(Unit) { com.abhi.musicapp.library.PlaylistImport.run(ctx).let { if (it > 0) changed++ } }
    var menu by remember { mutableStateOf<Song?>(null) }; var sheet by remember { mutableStateOf("") }; var custom by remember { mutableStateOf(false) }
    val tools = rememberTools(go) { sheet = it }
    val ss by Session.state.collectAsState(); val vq by VideoQueue.state.collectAsState(); val ps by PlayerManager.state.collectAsState()
    val current = if (ss.video) vq.now?.id ?: -1L else ps.mediaId
    val here = Quiet.stack.lastOrNull()
    val has = if (ss.video) vq.now != null else ps.hasTrack
    val atNow = Quiet.player && has
    LaunchedEffect(has) { if (!has) Quiet.player = false }
    // On the other pages a video goes on in the bar at the bottom, where it can still be seen.
    val docked = !atNow && ss.video && has && !ss.done
    androidx.activity.compose.BackHandler(enabled = atNow || here != null || Quiet.tab != Mine.start(ctx)) { if (!Quiet.back()) Quiet.tab = Mine.start(ctx) }
    fun artist(name: String) { val first = name.split(",", "&", " feat").first().trim(); if (current >= 0 && !HomeMode.online(ctx)) Quiet.open(Place.PhoneArtist(name)) else Quiet.open(Place.Artist(null, first)) }

    val downloads by DownloadCenter.jobs.collectAsState(); val arrived = downloads.count { it.status == com.abhi.musicapp.download.DownloadJob.Status.DONE }
    LaunchedEffect(arrived) { if (arrived > 0) Library.refresh(ctx) } // a finished download is in Mine at once
    androidx.compose.runtime.CompositionLocalProvider(LocalOpenDownloads provides { go(downloadsRoute()) }) { Column(Modifier.fillMaxSize().background(Palette.bg)) {
        val still = com.abhi.musicapp.ui.reducedMotion(); val rise = remember { androidx.compose.animation.core.Animatable(1f) }
        LaunchedEffect(atNow) { if (atNow && !still) { rise.snapTo(0f); rise.animateTo(1f, tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing)) } }
        Box(Modifier.weight(1f)) {
            // The player keeps its place in the tree, so its video never starts over: the whole page, or the picture in the bar.
            Box(when { atNow -> Modifier.fillMaxSize().graphicsLayer { alpha = 0.3f + 0.7f * rise.value; translationY = (1f - rise.value) * 56.dp.toPx() }
                docked -> Modifier.zIndex(1f).align(Alignment.BottomStart).padding(start = 14.dp, bottom = 9.dp).size(150.dp, 84.dp).clip(RoundedCornerShape(14.dp)).testTag("docked")
                else -> Modifier.fillMaxSize().clearAndSetSemantics {} }) {
                NowPage(atNow || docked, { menu = it }, { sheet = "ends" }, ::artist, { go("groupplay") }, mini = if (docked) ({ Quiet.player = true }) else null)
            }
            if (docked) Strip(true, Modifier.align(Alignment.BottomCenter))
            if (!atNow) Box(Modifier.fillMaxSize().padding(bottom = if (docked) BAR.dp else 0.dp).background(Palette.bg).pointerShield()) {
                Crossfade(here ?: Quiet.tab, animationSpec = tween(if (com.abhi.musicapp.ui.reducedMotion()) 0 else 160), label = "place") { at ->
                    when (at) {
                        is Place -> ListPage(at, current, { menu = it }) { go("playlist/" + android.net.Uri.encode(it)) }
                        Mine.Tab.FIND -> FindPage(current, tools, { menu = it }, { link -> go("downloads?source=${if (link.contains("spotify", true)) "spotify" else "youtube"}&link=" + android.net.Uri.encode(link)) })
                        Mine.Tab.MINE -> MinePage(current, changed) { menu = it }
                        Mine.Tab.MORE -> MorePage(tools)
                        else -> NothingYet()
                    }
                }
            }
            Note(Modifier.align(Alignment.BottomCenter).padding(bottom = if (docked) BAR.dp else 0.dp))
        }
        // While typing, all the room goes to the answers.
        val typing = keyboardUp()
        if (!atNow && has && !ss.done && !ss.video && !typing) Strip(false)
        if (!typing && !atNow) Dock()
    } }
    menu?.let { s -> SongMenu(s, s.id == current, { menu = null }, { menu = null; changed++ }) }
    when (sheet) {
        "ends" -> EndsSheet({ sheet = "" }) { sheet = ""; custom = true }
        "yours" -> YoursSheet { sheet = "" }; "output" -> OutputSheet { sheet = "" }; "ring" -> RingSheet { sheet = "" }; "speed" -> SpeedSheet { sheet = "" }
    }
    if (Quiet.bring) BringSheet({ Quiet.bring = false }) { one -> changed++; Quiet.bring = false; Quiet.stack.clear(); Quiet.tab = Mine.Tab.MINE; Quiet.shelf = Shelf.PLAYLISTS; if (one != null) Quiet.open(Place.Synced(one.link, one.title)) }
    if (custom) SleepTimerSheet { custom = false }
}

/** Whether the keyboard is on screen. Asked of the window after every layout: the app isn't drawn behind the system bars, so Compose isn't told. */
@Composable
private fun keyboardUp(): Boolean {
    val view = androidx.compose.ui.platform.LocalView.current; var up by remember { mutableStateOf(false) }
    DisposableEffect(view) {
        val l = android.view.ViewTreeObserver.OnGlobalLayoutListener { up = androidx.core.view.ViewCompat.getRootWindowInsets(view)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true }
        view.viewTreeObserver.addOnGlobalLayoutListener(l); onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(l) }
    }
    return up
}

/** Keeps touches from reaching the player underneath. */
private fun Modifier.pointerShield() = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

@Composable
private fun Dock() {
    Column(Modifier.background(Palette.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.hairline))
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 10.dp)) {
            Mine.Tab.entries.forEach { t -> val on = t == Quiet.tab
                Column(Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Tab) { Quiet.go(t) }.semantics { selected = on }.testTag("tab_${t.label}"), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(17.dp)); Mono(t.label, color = if (on) InkBlack else GrayText, size = 15); Spacer(Modifier.height(5.dp))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(if (on) Orangs else Color.Transparent))
                }
            }
        }
    }
}

/** What is playing, on every page but its own. Hold it and drag it up to stop the music. */
@Composable
private fun Strip(video: Boolean, modifier: Modifier = Modifier) {
    val ps by PlayerManager.state.collectAsState(); val vq by VideoQueue.state.collectAsState()
    val title = if (video) vq.now?.title.orEmpty() else ps.title; val artist = if (video) vq.now?.artist.orEmpty() else ps.artist
    val c = Session.control; val pos = if (video) c?.positionMs ?: 0L else ps.positionMs
    val part = if (video) 0f else if (ps.durationMs > 0) (ps.positionMs.toFloat() / ps.durationMs).coerceIn(0f, 1f) else 0f
    Box(modifier) { DragToCancel({ Session.close() }) { lifted ->
        Box(Modifier.fillMaxWidth().background(Palette.bg)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.hairline)); Box(Modifier.fillMaxWidth(part).height(2.dp).background(Orangs))
            Row(Modifier.fillMaxWidth().height(if (video) (BAR - 1).dp else 62.dp).clickable(onClickLabel = "Open the player") { if (!lifted()) Quiet.player = true }.testTag("strip").padding(start = if (video) 178.dp else 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!video) { com.abhi.musicapp.ui.components.ArtworkThumb(ps.mediaId, 44.dp, 12.dp); Spacer(Modifier.width(12.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(neat(title), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist.ifBlank { "Unknown artist" }, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!video) { Spacer(Modifier.width(12.dp)); Mono(formatMs(pos), color = InkBlack, size = 14); Spacer(Modifier.width(4.dp)) }
                val playing = if (video) c?.isPlaying == true else ps.isPlaying
                GlyphButton(if (playing) R.drawable.hi_pause else R.drawable.hi_play, if (playing) "Pause" else "Play") { if (!lifted()) { if (video) Session.toggle() else PlayerManager.togglePlayPause() } }
            }
        }
    } }
}

@Composable
private fun Note(modifier: Modifier) {
    val n = Quiet.note; var last by remember { mutableStateOf("") }; if (n != null) last = n
    LaunchedEffect(n) { if (n != null) { kotlinx.coroutines.delay(2_600); Quiet.note = null } }
    AnimatedVisibility(n != null, modifier.padding(horizontal = 22.dp, vertical = 14.dp), enter = fadeIn(tween(140)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(InkBlack).padding(horizontal = 16.dp, vertical = 13.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("note")) { Text(last, fontSize = 14.sp, lineHeight = 19.sp, color = Palette.bg) }
    }
}

/** The player before anything was chosen: a place to type, the day's mix, what was heard lately, and two shortcuts. */
@Composable
fun NothingYet(lately: List<Song>? = null, day: java.time.LocalDateTime = java.time.LocalDateTime.now()) {
    val ctx = LocalContext.current; val songs by Library.songs.collectAsState(); val online = HomeMode.online(ctx); Mine.version.intValue
    val mix by androidx.compose.runtime.produceState(emptyList<Song>(), songs) { if (songs.size >= 5) value = Library.mix(ctx) }
    val heard by androidx.compose.runtime.produceState(lately ?: emptyList(), songs) { if (lately == null) value = Library.lately(ctx) }
    val cc = remember { Charts.country(ctx) }; val chart = online && Mine.charts(ctx) && Mine.uses(ctx, Mine.Source.YOUTUBE)
    val covers by androidx.compose.runtime.produceState(emptyMap<String, String>(), chart) { if (chart) value = com.abhi.musicapp.online.ChartFeed.covers(ctx, cc) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("nothingYet")) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 14.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Mono(day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH).lowercase() + when (day.hour) { in 5..11 -> " morning"; in 12..16 -> " afternoon"; in 17..21 -> " evening"; else -> " night" }, Modifier.weight(1f))
            DownloadButton(onClick = LocalOpenDownloads.current)
        }
        Text("What do you want to hear?", fontSize = 34.sp, lineHeight = 39.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.padding(start = 22.dp, end = 48.dp, top = 2.dp, bottom = 18.dp))
        UpdateCard(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 14.dp))
        Row(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(Palette.panel).clickable { Quiet.typing = true; Quiet.go(Mine.Tab.FIND) }.testTag("line_Search").padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.hi_search), null, tint = GrayText, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
            Text("Song, artist or link", fontSize = 16.sp, color = GrayText, maxLines = 1)
        }
        Spacer(Modifier.height(18.dp))
        if (mix.isNotEmpty()) MixTile(mix, { Quiet.open(Place.Mix) }) { Quiet.play(mix) }
        if (songs.isNotEmpty() || chart) { Spacer(Modifier.height(10.dp))
            Pair2(*listOfNotNull<@Composable (Modifier) -> Unit>(
                if (songs.isNotEmpty()) { m -> Tile("Shuffle all", "${songs.size} songs", m, R.drawable.hi_shuffle) { Quiet.play(songs.shuffled()) } } else null,
                if (chart) { m -> val name = com.abhi.musicapp.online.ChartFeed.title(cc); val t = com.abhi.musicapp.online.ChartFeed.topics(cc)[0]; Tile(name, "this week", m, cover = covers[t.label]) { Quiet.open(Place.Chart(t, name)) } } else null).toTypedArray()) }
        if (heard.size >= 3) { Over("Heard lately")
            androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(heard.size) { i -> CoverCard(heard[i]) { Quiet.play(heard, i) } } } }
        if (songs.isEmpty() && !chart) Empty("No songs yet", "Search for one to start.")
        Spacer(Modifier.height(28.dp))
    }
}

/** Everything that can be done with a song, wherever it is from. [playing]: it is the one playing now. */
@Composable
fun SongMenu(song: Song, playing: Boolean, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current; val t = remember(song.id) { OnlineTracks.get(song.id) }
    var step by remember { mutableStateOf("") }; val online = HomeMode.online(ctx)
    when (step) { "list" -> { AddToPlaylistSheet(song.id) { onChanged() }; return }; "edit" -> { EditSongSheet(song, onChanged); return } }
    fun done(note: String) { Quiet.note = note; onDismiss() }
    if (step == "remove") { Sheet("Remove from this app?", "The file stays on your phone. Undo it from the bin.", onDismiss) { Line("Remove it", "", R.drawable.hi_delete) { BinStore(ctx).add(song.id); Quiet.note = "Removed. It is in the bin."; onChanged() }; Line("Keep it", onClick = onDismiss) }; return }
    if (step == "links") { val words = android.net.Uri.encode(song.artist + " " + song.title); val video = t?.key?.takeIf { it.startsWith("yt:") }?.removePrefix("yt:")
        Sheet("Open elsewhere", null, onDismiss) {
            Line("YouTube Music", "", R.drawable.hi_youtube) { openWeb(ctx, video?.let { "https://music.youtube.com/watch?v=$it" } ?: "https://music.youtube.com/search?q=$words"); onDismiss() }
            Line("Spotify", "", R.drawable.hi_spotify) { openWeb(ctx, t?.pageUrl?.takeIf { "spotify" in it } ?: "https://open.spotify.com/search/$words"); onDismiss() }
            if (t?.pageUrl != null && t.source != OnlineSource.YOUTUBE) Line(t.source.label, "", R.drawable.hi_link) { openWeb(ctx, t.pageUrl); onDismiss() }
        }; return }
    Sheet(neat(song.title), listOfNotNull(song.artist.ifBlank { "Unknown artist" }, t?.licence?.takeIf { it.isNotBlank() }).joinToString(", "), onDismiss) {
        if (!playing) { Line("Play next", icon = R.drawable.hi_play_next) { Session.playNext(song); done("Plays next") }; Line("Add to queue", icon = R.drawable.hi_add_queue) { Session.addToQueue(song); done("At the end of the queue") } }
        if (t != null && t.source != OnlineSource.SERVER) { val saved = remember { SavedOnline.load(ctx).any { it.id == t.id } }; Line(if (saved) "Liked" else "Like", "", if (saved) R.drawable.hi_heart_filled else R.drawable.hi_heart) { val on = SavedOnline.toggle(ctx, t); Quiet.note = if (on) "Liked" else "Removed from liked"; onChanged() } }
        Line("Add to playlist", icon = R.drawable.hi_playlist_add) { t?.let { PlaylistOnline.keep(ctx, it) }; step = "list" }
        if (online && Mine.uses(ctx, Mine.Source.YOUTUBE) && t?.source != OnlineSource.PODCAST) Line("25 like this", "a list", R.drawable.hi_music_note) { onDismiss(); Quiet.open(Place.Like(song)) }
        if (song.artist.isNotBlank() && t?.source != OnlineSource.PODCAST) Line("Go to the artist", icon = R.drawable.hi_user) { onDismiss(); Quiet.open(if (online) Place.Artist(null, song.artist.split(",", "&").first().trim()) else Place.PhoneArtist(song.artist)) }
        if (song.id >= 0 && song.album.isNotBlank()) Line("Go to the album", icon = R.drawable.hi_album) { onDismiss(); Quiet.open(Place.PhoneAlbum(song.album)) }
        if (t?.downloadUrl != null) { val entry = com.abhi.musicapp.download.DirectEngine.entry(t); val here = remember(t.id) { entry?.let { Library.onPhone(it) } != null }
            Line(if (here) "Download anyway" else "Download", if (here) "on your phone" else "", R.drawable.hi_download) { if (entry != null) { DownloadCenter.enqueue(ctx, t.source.label, listOf(entry), again = here); Flight.throwIn(t.artUrl, t.title) }; done("Downloading") } }
        if (t?.source == OnlineSource.YOUTUBE && t.streamUrl.isNotBlank()) Line("Hear 30 seconds", "preview", R.drawable.hi_sound) { onDismiss(); val pv = t.copy(source = OnlineSource.PREVIEW); OnlineTracks.remember(listOf(pv)); Quiet.play(listOf(pv.toSong())) }
        if (song.id >= 0) Line("Edit details", icon = R.drawable.hi_edit) { step = "edit" }
        Line("Share", icon = R.drawable.hi_share) { shareCurrent(ctx, song.id, song.title); onDismiss() }
        if (t != null) Line("Open elsewhere", icon = R.drawable.hi_link) { step = "links" }
        if (song.id >= 0) Line("Remove from this app", icon = R.drawable.hi_delete) { step = "remove" }
    }
}
