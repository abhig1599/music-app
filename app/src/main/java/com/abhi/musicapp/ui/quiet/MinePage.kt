package com.abhi.musicapp.ui.quiet

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.LibraryRepository
import com.abhi.musicapp.library.Mine
import com.abhi.musicapp.library.PlayCounts
import com.abhi.musicapp.library.PlaylistStore
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.library.SongSort
import com.abhi.musicapp.library.SortOrder
import com.abhi.musicapp.online.HomeServer
import com.abhi.musicapp.online.SyncedPlaylist
import com.abhi.musicapp.online.SyncedPlaylists
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.screens.artistsOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the user keeps: songs on the phone and saved ones, playlists of every kind, albums, artists, folders. */
@Composable
fun MinePage(current: Long, changed: Int, onMenu: (Song) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val phone by Library.songs.collectAsState()
    var saved by remember { mutableStateOf(emptyList<Song>()) }
    var synced by remember { mutableStateOf(emptyList<SyncedPlaylist>()) }
    var tick by remember { mutableIntStateOf(0) }
    val lists = remember(tick, changed) { PlaylistStore(ctx).load() }
    var sorting by remember { mutableStateOf(false) }; var adding by remember { mutableStateOf(false) }; var looking by remember { mutableStateOf(false) }
    SongSort.load(ctx); val order by SongSort.order
    LaunchedEffect(changed, tick, SyncedPlaylists.version.intValue) { saved = Library.saved(ctx); synced = withContext(Dispatchers.IO) { SyncedPlaylists.load(ctx) } }
    val songs = remember(phone, saved, order) { SongSort.apply(phone, order) { PlayCounts.get(ctx, it) }.let { if (order == SortOrder.A_TO_Z || order == SortOrder.ARTIST) SongSort.apply(phone + saved, order) else it + saved } }
    val granted = remember(phone, tick) { LibraryRepository.hasAudioPermission(ctx) }
    Column(Modifier.fillMaxSize()) {
        Title("Mine") {
            DownloadButton(onClick = LocalOpenDownloads.current)
            if (Quiet.shelf == Shelf.SONGS) GlyphButton(R.drawable.hi_sort, "Sort") { sorting = true }
        }
        Words(Shelf.entries.map { it to it.label }, Quiet.shelf) { Quiet.shelf = it }
        LazyColumn(Modifier.weight(1f).testTag("mine"), contentPadding = PaddingValues(bottom = 8.dp)) {
            val noAccess: () -> Unit = { LibraryRepository.openAppSettings(ctx) }
            if (!granted && phone.isEmpty() && Quiet.shelf != Shelf.PLAYLISTS) item { Empty("The app can't see your songs", "Allow music access in settings.", "Open settings", noAccess) }
            else when (Quiet.shelf) {
                Shelf.SONGS -> {
                    if (songs.size > 1) item { Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Mono("${songs.size} songs", Modifier.weight(1f)); Doings2("shuffle" to { Quiet.play(songs.shuffled()) }, "play all" to { Quiet.play(songs) }) } }
                    items(songs.size) { i -> SongLine(songs[i], songs[i].id == current, onMore = { onMenu(songs[i]) }) { Quiet.play(songs, i) } }
                    item { if (songs.isEmpty()) Empty("No songs yet", "Your songs show up here.") }
                    item { Doings((if (looking) "scanning\u2026" else "scan for new songs") to { if (!looking) { looking = true; val before = phone.map { it.id }.toSet()
                        LibraryRepository.rescan(ctx) { r -> scope.launch { Library.refresh(ctx); looking = false; Quiet.note = LibraryRepository.scanSummary(r.status, before, Library.songs.value.map { it.id }.toSet()) } } } }) }
                }
                Shelf.PLAYLISTS -> {
                    item { Spacer(Modifier.height(8.dp)) }
                    item { ArtLine("Liked songs", if (saved.isEmpty()) "none" else "${saved.size}", art = { Collage(saved.map { it.id }, "saved") }) { Quiet.open(Place.Saved) } }
                    item { ArtLine("Your mix", "today", art = { Collage(emptyList(), "Your mix") }) { Quiet.open(Place.Mix) } }
                    if (HomeServer.login(ctx) != null) item { ArtLine("My server", "server", art = { Collage(emptyList(), "server") }) { Quiet.open(Place.Server) } }
                    items(lists.size) { i -> val p = lists[i]; ArtLine(p.name, "${p.songIds.size}", tag = "playlist_${p.name}", art = { Collage(p.songIds, p.name) }) { Quiet.open(Place.Playlist(p.name)) } }
                    items(synced.size) { i -> val p = synced[i]; ArtLine(p.title, p.platform.lowercase(), detail = "${p.tracks.size} songs" + if (SyncedPlaylists.live(p)) ", " + ago(p.updatedAt) else "", tag = "synced_${p.title}", art = { com.abhi.musicapp.ui.components.UrlThumb(p.tracks.firstNotNullOfOrNull { it.artUrl }, p.title, 52.dp, 12.dp) }) { Quiet.open(Place.Synced(p.link, p.title)) } }
                    item { Spacer(Modifier.height(10.dp)); Line("New playlist", icon = R.drawable.hi_playlist_add) { adding = true }; Line("Bring playlists", "", R.drawable.hi_folder_sync, "Spotify, YouTube Music, Apple Music") { Quiet.bring = true } }
                }
                Shelf.ALBUMS -> { val a = phone.filter { it.album.isNotBlank() }.groupBy { it.album }.toList().sortedBy { it.first.lowercase() }
                    items(a.size) { i -> ArtLine(a[i].first, "${a[i].second.size}", detail = a[i].second.map { it.artist }.filter { it.isNotBlank() }.distinct().let { if (it.size == 1) it[0] else "Several artists" }, art = { com.abhi.musicapp.ui.components.ArtworkThumb(a[i].second.first().id, 52.dp, 12.dp) }) { Quiet.open(Place.PhoneAlbum(a[i].first)) } }
                    item { TheEnd(if (a.isEmpty()) "no albums on this phone" else "${a.size} albums") } }
                Shelf.ARTISTS -> { val a = artistsOf(phone); val f = Mine.followed(ctx).toList()
                    if (f.isNotEmpty()) { item { Over("following") }; items(f.size) { i -> Line(f[i].second, "", tag = "followed") { Quiet.open(Place.Artist(com.abhi.musicapp.online.ArtistHit(f[i].first, f[i].second, ""), f[i].second)) } }; item { Over("on this phone") } }
                    items(a.size) { i -> ArtLine(a[i].first.ifEmpty { "Unknown artist" }, "${a[i].second.size}", art = { com.abhi.musicapp.ui.components.ArtworkThumb(a[i].second.first().id, 52.dp, 26.dp) }) { Quiet.open(Place.PhoneArtist(a[i].first)) } }
                    item { TheEnd("${a.size} artists") } }
                Shelf.FOLDERS -> { val f = LibraryRepository.folders(phone)
                    items(f.size) { i -> ArtLine(f[i].first, "${f[i].second.size}", art = { Collage(f[i].second.take(12).map { it.id }, f[i].first) }) { Quiet.open(Place.Folder(f[i].first)) } }
                    item { TheEnd("${f.size} folders") } }
            }
        }
    }
    if (sorting) Sheet("Sort songs", null, { sorting = false }) { SortOrder.entries.forEach { o -> Line(o.label, if (o == order) "chosen" else "") { SongSort.set(ctx, o); sorting = false } } }
    if (adding) Sheet("New playlist", null, { adding = false }) {
        var name by remember { mutableStateOf("") }; var problem by remember { mutableStateOf<String?>(null) }
        fun make() { if (PlaylistStore(ctx).create(name)) { adding = false; tick++; Quiet.open(Place.Playlist(name.trim())) } else problem = if (name.isBlank()) "Give it a name." else "There is one with that name already." }
        Column(Modifier.padding(horizontal = 22.dp)) {
            InputBox(name, { name = it; problem = null }, "Name", keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { make() }), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done))
            problem?.let { Mono(it, Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp)); PageButton("Make it", { make() }, Modifier.fillMaxWidth(), primary = true)
        }
    }
}
