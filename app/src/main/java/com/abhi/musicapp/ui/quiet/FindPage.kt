package com.abhi.musicapp.ui.quiet

import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Palette
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.Mine
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.online.AlbumHit
import com.abhi.musicapp.online.ArtistHit
import com.abhi.musicapp.online.Audius
import com.abhi.musicapp.online.Catalogue
import com.abhi.musicapp.online.ChartFeed
import com.abhi.musicapp.online.Charts
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.SyncedPlaylists
import com.abhi.musicapp.online.YouTube
import com.abhi.musicapp.ui.HomeMode
import com.abhi.musicapp.ui.OnOffLine
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.screens.SearchHistory
import com.abhi.musicapp.ui.theme.GrayText
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** What the internet answered for some words. */
data class Answers(val songs: List<Song> = emptyList(), val artists: List<ArtistHit> = emptyList(), val albums: List<AlbumHit> = emptyList(), val free: List<Song> = emptyList(), val problem: String? = null)

/** Songs on the phone for some words: names that begin with them first, then the rest. */
internal fun onPhone(songs: List<Song>, q: String): List<Song> {
    val words = q.lowercase().split(' ').filter { it.isNotBlank() }; if (words.isEmpty()) return emptyList()
    return songs.filter { s -> val t = (s.title + " " + s.artist + " " + s.album + " " + s.folder.substringAfterLast('/')).lowercase(); words.all { it in t } }.sortedBy { if (it.title.startsWith(q, true)) 0 else if (it.title.contains(q, true)) 1 else 2 }
}

private suspend fun ask(q: String, cc: String, youtube: Boolean, audius: Boolean): Answers = coroutineScope {
    var problem: String? = null
    suspend fun <T> safely(f: suspend () -> List<T>): List<T> = try { f() } catch (e: OnlineException) { problem = e.message; emptyList() }
    val songs = async { if (youtube) safely { Charts.search(q, cc) } else emptyList() }
    val artists = async { if (youtube) safely { Catalogue.artists(q, cc, 5) }.filter { a -> q.split(' ').any { w -> a.name.contains(w, true) } }.distinctBy { it.name.lowercase() }.take(2) else emptyList() }
    val albums = async { if (youtube) safely { Catalogue.albums(q, cc, 8) }.filter { it.songs > 1 }.take(4) else emptyList() }
    val free = async { if (audius) safely { Audius.search(q) }.filter { t -> val x = (t.title + " " + t.artist).lowercase(); q.lowercase().split(' ').all { it in x } }.take(6) else emptyList() }
    val s = songs.await(); val f = free.await(); OnlineTracks.remember(s + f)
    Answers(s.map { it.toSong() }, artists.await(), albums.await(), f.map { it.toSong() }, problem.takeIf { s.isEmpty() && f.isEmpty() })
}

private object Asked { private val kept = object : android.util.LruCache<String, Answers>(40) {}; fun get(k: String): Answers? = kept.get(k); fun put(k: String, a: Answers) { kept.put(k, a) } }

/**
 * One search. The phone answers first, then the internet, then the app's own tools. Links from Spotify, YouTube and Apple
 * Music are understood too. Before anything is typed there are the last searches and, as plain rows, places to look around.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FindPage(current: Long, tools: List<Tool>, onMenu: (Song) -> Unit, onDownload: (String) -> Unit, answers: Answers? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val keys = LocalSoftwareKeyboardController.current
    val online = HomeMode.online(ctx); Mine.version.intValue
    val cc = remember { Charts.country(ctx) }
    val library by Library.songs.collectAsState()
    val q = Quiet.query.trim()
    var got by remember { mutableStateOf(answers) }
    var again by remember { mutableIntStateOf(0) }
    var all by remember(q) { mutableStateOf(false) }
    var past by remember { mutableStateOf(SearchHistory.load(ctx)) }
    var adding by remember { mutableStateOf(false) }
    val covers by androidx.compose.runtime.produceState(emptyMap<String, String>(), Quiet.stack.size) { value = ChartFeed.covers(ctx, cc) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }; LaunchedEffect(Quiet.typing) { if (Quiet.typing) { Quiet.typing = false; runCatching { focus.requestFocus() }; keys?.show() } }
    val link = remember(q) { SyncedPlaylists.platform(q) }; val video = remember(q) { if (link == null) YouTube.videoId(q) else null }
    val youtube = Mine.uses(ctx, Mine.Source.YOUTUBE); val audius = Mine.uses(ctx, Mine.Source.AUDIUS)
    if (answers == null) LaunchedEffect(q, online, again, youtube, audius) {
        if (q.length < 2 || !online || link != null || video != null) { got = null; return@LaunchedEffect }
        val k = "$q|$youtube|$audius"; Asked.get(k)?.let { got = it; return@LaunchedEffect }
        got = null; kotlinx.coroutines.delay(400) // one question per pause in typing
        got = ask(q, cc, youtube, audius).also { if (it.problem == null) Asked.put(k, it) }
    }
    fun used() { SearchHistory.add(ctx, q); past = SearchHistory.load(ctx); keys?.hide() }
    val list = rememberLazyListState(); LaunchedEffect(q) { list.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Title("Find") { DownloadButton(Modifier.padding(end = 2.dp), onlyBusy = true, onClick = LocalOpenDownloads.current); OnOffLine(online, { if (online) 1f else 0f }, { HomeMode.set(ctx, it) }, Modifier.padding(end = 10.dp)) }
        LazyColumn(Modifier.weight(1f).testTag("find"), state = list, contentPadding = PaddingValues(bottom = 12.dp)) {
            when {
                q.isEmpty() -> {
                    if (past.isNotEmpty()) {
                        item(key = "recent") { Column(Modifier.testTag("recent")) { Over("recent", "clear") { SearchHistory.clear(ctx); past = emptyList() }
                            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                past.take(6).forEach { w -> Row(Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(Palette.panel).clickable { Quiet.query = w }.testTag("line_past").padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(w, fontSize = 15.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                                    Box(Modifier.size(40.dp, 44.dp).clickable { SearchHistory.remove(ctx, w); past = SearchHistory.load(ctx) }, contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.hi_close), "Forget $w", tint = GrayText, modifier = Modifier.size(14.dp)) } } }
                            } } }
                    }
                    item { Over("yours") }
                    item { Pair2(*listOfNotNull<@Composable (Modifier) -> Unit>({ m -> Tile("Your mix", "made today", m, R.drawable.hi_music_note) { Quiet.open(Place.Mix) } },
                        if (online) { m -> Tile("New releases", "your artists", m, R.drawable.hi_user) { Quiet.open(Place.News) } } else { m -> Tile("My songs", "${library.size} songs", m, R.drawable.hi_folder) { Quiet.go(Mine.Tab.MINE) } }).toTypedArray()) }
                    if (online) {
                        val topics = ChartFeed.topics(cc)
                        if (Mine.charts(ctx) && youtube) { item { Over("Look around") }
                            val charts = topics.filter { it.chart != null }
                            item { androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(charts.size) { i -> val t = charts[i]; val name = if (i == 0) ChartFeed.title(cc) else t.label
                                Tile(name, if (t.chart?.list != null) "100 songs" else "chart", Modifier.width(150.dp), cover = covers[t.label]) { Quiet.open(Place.Chart(t, name)) } } } } }
                        val free = topics.filter { it.more == "SONGS" && audius || it.more == "ALBUMS" && Mine.uses(ctx, Mine.Source.ARCHIVE) || it.more == "PODCASTS" && Mine.uses(ctx, Mine.Source.PODCASTS) }
                        if (free.isNotEmpty()) { item { Over("free to keep") }
                            items(free.size) { i -> val t = free[i]; val name = when (t.more) { "SONGS" -> "Songs from new artists"; "ALBUMS" -> "Whole albums"; else -> "Podcasts" }; Line(name) { Quiet.open(Place.Collections(name, t)) } } }
                    } else item { Empty("Looking on this phone only", "Nothing is sent online.") }
                }
                link != null -> {
                    item { Over("a $link playlist") }
                    item { Line(if (adding) "Reading it\u2026" else "Keep it here", "in step", R.drawable.hi_playlist_add, "Stays in sync") {
                        if (!adding) { adding = true; keys?.hide(); scope.launch { try { val p = SyncedPlaylists.sync(ctx, q); Quiet.query = ""; Quiet.open(Place.Synced(p.link, p.title)) } catch (e: OnlineException) { Quiet.note = e.message }; adding = false } } } }
                    if (link != "Apple Music") item { Line("Download its songs", "to phone", R.drawable.hi_download) { onDownload(q) } }
                }
                video != null -> item { VideoLink(video, { keys?.hide() }) }
                else -> {
                    val mine = onPhone(library, q); val t = tools.filter { it.answers(q) }.take(3); val g = got
                    if (t.isNotEmpty()) { item { Over("tools") }; items(t.size) { i -> Line(t[i].name, t[i].state, t[i].icon, tag = "tool_${t[i].name}") { used(); t[i].open() } } }
                    if (mine.isNotEmpty()) { item { Over("on this phone") }; val n = if (all) mine.size else minOf(6, mine.size)
                        items(n) { i -> SongLine(mine[i], mine[i].id == current, q, source = false, onMore = { onMenu(mine[i]) }) { used(); Quiet.play(mine, i) } } }
                    if (online && g != null) {
                        if (g.artists.isNotEmpty()) { item { Over("artists") }; items(g.artists.size) { i -> val a = g.artists[i]; Line(a.name, a.genre.lowercase(), tag = "artist") { used(); Quiet.open(Place.Artist(a, a.name)) } } }
                        if (g.songs.isNotEmpty()) { item { Over("songs") }; val n = if (all) g.songs.size else minOf(10, g.songs.size)
                            items(n) { i -> SongLine(g.songs[i], g.songs[i].id == current, q, source = false, onMore = { onMenu(g.songs[i]) }) { used(); Quiet.play(listOf(g.songs[i])) } } }
                        if (g.albums.isNotEmpty()) { item { Over("albums") }; items(g.albums.size) { i -> AlbumLine(g.albums[i]) } }
                        if (g.free.isNotEmpty()) { item { Over("free") }; items(g.free.size) { i -> SongLine(g.free[i], g.free[i].id == current, q, onMore = { onMenu(g.free[i]) }) { used(); Quiet.play(listOf(g.free[i])) } } }
                        g.problem?.let { p -> item { Empty(p, null, "Try again") { again++ } } }
                    }
                    if (online && g == null && q.length > 1) { item { Over("looking online\u2026") }; item { Waiting(3) } }
                    else { val more = !all && (mine.size > 6 || (g?.songs?.size ?: 0) > 10)
                        item { if (more) Box(Modifier.padding(top = 8.dp)) { Doings("show all of them" to { all = true }) } else TheEnd(if (mine.isEmpty() && t.isEmpty() && (g == null || g.songs.isEmpty() && g.albums.isEmpty() && g.artists.isEmpty() && g.free.isEmpty())) (if (online) "nothing found" else "not on this phone") else "that's everything") } }
                }
            }
        }
        InputBox(Quiet.query, { Quiet.query = it }, "Song, artist, link or tool", Modifier.padding(horizontal = 22.dp, vertical = 10.dp), fieldModifier = Modifier.testTag("findField").focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { if (q.isNotEmpty()) used() }),
            leading = { Icon(painterResource(R.drawable.hi_search), null, tint = GrayText, modifier = Modifier.size(20.dp)) },
            trailing = { if (Quiet.query.isNotEmpty()) GlyphButton(R.drawable.hi_close, "Clear", tint = GrayText) { Quiet.query = "" } })
    }
}

/** A pasted or shared YouTube video: what it is, keep its sound with one tap, or just play it. */
@Composable
private fun VideoLink(video: String, onUse: () -> Unit) {
    val ctx = LocalContext.current; val jobs by com.abhi.musicapp.download.DownloadCenter.jobs.collectAsState(); val job = jobs.firstOrNull { it.trackId == video }
    var again by remember(video) { mutableIntStateOf(0) }; var song by remember(video) { mutableStateOf<com.abhi.musicapp.online.OnlineTrack?>(null) }; var problem by remember(video) { mutableStateOf<String?>(null) }
    var from by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    LaunchedEffect(video, again) { problem = null; try { song = YouTube.song(video) } catch (e: OnlineException) { problem = e.message } }
    // The downloader takes a few seconds to wake up: that is done while the name is being read.
    LaunchedEffect(video) { runCatching { com.abhi.musicapp.download.DownloadEngine.current.prepare(ctx) } }
    problem?.let { Empty(it, null, "Try again") { again++ }; return }
    val songs by Library.songs.collectAsState(); val here = remember(song, songs, job?.status) { song?.let { Library.onPhone(com.abhi.musicapp.download.RemoteTrack(video, it.title, it.artist, 0, "")) } }
    val busy = job?.status == com.abhi.musicapp.download.DownloadJob.Status.PENDING || job?.status == com.abhi.musicapp.download.DownloadJob.Status.DOWNLOADING
    Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(22.dp)).background(Palette.panel).onGloballyPositioned { val o = it.positionInRoot(); from = androidx.compose.ui.geometry.Offset(o.x + it.size.width / 2f, o.y + it.size.height / 2f) }, contentAlignment = Alignment.Center) {
            val t = song; if (t == null) TickSpinner(56.dp) else { OnlineTracks.remember(listOf(t)); BigArt(t.id, Modifier.fillMaxSize()) }
        }
        Text(song?.title ?: "Reading the link\u2026", fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
        Mono(if (here != null && !busy) "already on your phone" else when (job?.status) { null -> song?.artist?.ifBlank { null } ?: "youtube"; com.abhi.musicapp.download.DownloadJob.Status.PENDING -> "waiting to download"
            com.abhi.musicapp.download.DownloadJob.Status.DOWNLOADING -> if (job.progress <= 0f) "starting\u2026" else "${(job.progress * 100).toInt()}%" + (job.leftSec?.let { ", " + timeLeft(it) } ?: ""); com.abhi.musicapp.download.DownloadJob.Status.DONE -> song?.artist.orEmpty(); else -> job.error ?: "The download failed." }, Modifier.padding(top = 4.dp).testTag("linkState"))
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun download() { song?.let { t -> onUse(); com.abhi.musicapp.download.DownloadCenter.enqueue(ctx, "YouTube", listOf(com.abhi.musicapp.download.RemoteTrack(video, t.title, t.artist, 0, YouTube.watch(video))), again = true); Flight.throwIn(t.artUrl, t.title, from) } }
            fun play() { song?.let { onUse(); Quiet.query = ""; Quiet.play(listOf(here ?: it.toSong())) } }
            val B = @Composable { label: String, icon: Int, main: Boolean, on: Boolean, w: Float, f: () -> Unit -> com.abhi.musicapp.ui.components.PageButton(label, f, Modifier.weight(w), primary = main, enabled = on, icon = icon) }
            if (here != null && !busy) { B("Play", R.drawable.hi_play, true, true, 1f) { play() }; B("Download anyway", R.drawable.hi_download, false, true, 1.6f) { download() } }
            else { B(if (busy) "Downloading" else "Download the song", R.drawable.hi_download, true, song != null && !busy, 1.6f) { download() }; B("Play", R.drawable.hi_play, false, song != null, 1f) { play() } }
        }
    }
}
