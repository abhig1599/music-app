package com.abhi.musicapp.ui.quiet

import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.download.DirectEngine
import com.abhi.musicapp.download.DownloadCenter
import com.abhi.musicapp.library.LibraryRepository
import com.abhi.musicapp.library.ListenLog
import com.abhi.musicapp.library.Mine
import com.abhi.musicapp.library.PlaylistOnline
import com.abhi.musicapp.library.PlaylistStore
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.library.YourMix
import com.abhi.musicapp.online.AlbumHit
import com.abhi.musicapp.online.ArtistHit
import com.abhi.musicapp.online.Catalogue
import com.abhi.musicapp.online.ChartFeed
import com.abhi.musicapp.online.Charts
import com.abhi.musicapp.online.HomeServer
import com.abhi.musicapp.online.InternetArchive
import com.abhi.musicapp.online.OnlineCollection
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.online.OnlineSource
import com.abhi.musicapp.online.OnlineTrack
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.Podcasts
import com.abhi.musicapp.online.SavedOnline
import com.abhi.musicapp.online.SyncedPlaylists
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.components.UrlThumb
import com.abhi.musicapp.ui.theme.InkBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything that opens as a list of songs. One page draws them all ([ListPage]). */
sealed class Place(val title: String, val kind: String) {
    class Chart(val topic: ChartFeed.Topic, title: String = topic.label) : Place(title, "chart")
    class Collections(title: String, val topic: ChartFeed.Topic) : Place(title, "free")
    class Album(val hit: AlbumHit) : Place(hit.title, "album")
    class Artist(val hit: ArtistHit?, val name: String) : Place(name, "artist")
    class Bundle(val c: OnlineCollection) : Place(c.title, if (c.source == OnlineSource.PODCAST) "podcast" else "album")
    class Synced(val link: String, title: String) : Place(title, "playlist")
    class Playlist(val name: String) : Place(name, "playlist")
    class PhoneAlbum(val name: String) : Place(name, "album")
    class PhoneArtist(val name: String) : Place(name.ifBlank { "Unknown artist" }, "artist")
    class Folder(val name: String) : Place(name, "folder")
    class Like(val song: Song) : Place("25 like ${song.title}", "made for this song")
    data object Mix : Place("Your mix", "made on this phone")
    data object News : Place("New from your artists", "last 60 days")
    data object Saved : Place("Liked songs", "saved")
    data object Server : Place("My server", "server")
    class Fixed(title: String, val songs: List<Song>, val albums: List<AlbumHit> = emptyList(), kind: String = "chart") : Place(title, kind)
}

/** What a list holds. [albums] and [bundles] open further lists. */
data class Held(val songs: List<Song> = emptyList(), val albums: List<AlbumHit> = emptyList(), val bundles: List<OnlineCollection> = emptyList(), val note: String? = null)

/** The songs on the phone and in the user's playlists, kept while the app runs. */
object Library {
    private val _songs = kotlinx.coroutines.flow.MutableStateFlow<List<Song>>(emptyList())
    val songs: kotlinx.coroutines.flow.StateFlow<List<Song>> = _songs
    private var frozen = false // tests bring their own songs
    suspend fun refresh(c: Context) { if (frozen) return; _songs.value = LibraryRepository.lastSongs ?: _songs.value; _songs.value = LibraryRepository.querySongsAsync(c); withContext(Dispatchers.IO) { OnlineTracks.remember(SavedOnline.load(c)) } }
    suspend fun saved(c: Context): List<Song> = withContext(Dispatchers.IO) { SavedOnline.load(c) }.also { OnlineTracks.remember(it) }.map { it.toSong() }
    suspend fun playlist(c: Context, name: String): List<Song> = withContext(Dispatchers.IO) {
        val ids = PlaylistStore(c).load().firstOrNull { it.name == name }?.songIds.orEmpty()
        val byId = _songs.value.ifEmpty { LibraryRepository.querySongs(c) }.associateBy { it.id } + PlaylistOnline.songs(c).associateBy { it.id }
        ids.mapNotNull { byId[it] }
    }
    suspend fun mix(c: Context): List<Song> = withContext(Dispatchers.Default) { YourMix.pick(_songs.value + saved(c), ListenLog.load(c)) }
    /** The same song on this phone, when an online one is asked for: it needs no internet and plays with the screen off. */
    fun owned(s: Song): Song? = if (!com.abhi.musicapp.playback.Session.isVideo(s)) null else onPhone(com.abhi.musicapp.download.RemoteTrack("", s.title, s.artist, (s.durationMs / 1000).toInt(), ""))
    /** The copy of [t] that is already here. */
    fun onPhone(t: com.abhi.musicapp.download.RemoteTrack): Song? = com.abhi.musicapp.download.OnPhone(_songs.value, DownloadCenter.jobs.value).of(t)
    /** The last songs that were listened to, newest first, that can still be played. */
    suspend fun lately(c: Context, n: Int = 10): List<Song> = withContext(Dispatchers.IO) { val phone = _songs.value.associateBy { it.id }
        ListenLog.load(c).asReversed().asSequence().filter { it.ms > 20_000 }.distinctBy { it.id }.mapNotNull { phone[it.id] ?: OnlineTracks.get(it.id)?.toSong() }.take(n).toList() }
    internal fun setForTest(l: List<Song>?) { frozen = l != null; _songs.value = l.orEmpty() }
}

private fun List<OnlineTrack>.known(): List<Song> { OnlineTracks.remember(this); return map { it.toSong() } }

private suspend fun read(c: Context, p: Place, cc: String): Held = when (p) {
    is Place.Album -> Held(Catalogue.album(p.hit.id, cc).known(), note = listOf(p.hit.artist, p.hit.year).filter { it.isNotBlank() }.joinToString(", "))
    is Place.Artist -> { val a = p.hit ?: Catalogue.artists(p.name, cc, 1).firstOrNull() ?: throw OnlineException("No artist called ${p.name} was found.")
        val (songs, albums) = Catalogue.artist(a.id, cc); Held(songs.known(), albums, note = a.genre) }
    is Place.Bundle -> Held((if (p.c.source == OnlineSource.PODCAST) Podcasts.episodes(p.c) else InternetArchive.tracks(p.c)).known(), note = listOfNotNull(p.c.subtitle, p.c.licence).joinToString(", "))
    is Place.Synced -> withContext(Dispatchers.IO) { SyncedPlaylists.load(c).firstOrNull { it.link == p.link } }?.let { Held(it.tracks.known(), note = it.platform + when { !SyncedPlaylists.live(it) -> ""; it.platform == "Spotify" && it.tracks.size == 100 -> ", first 100 songs"; else -> ", synced " + ago(it.updatedAt) }) } ?: Held()
    is Place.Playlist -> Held(Library.playlist(c, p.name))
    is Place.PhoneAlbum -> Held(Library.songs.value.filter { it.album == p.name }.sortedBy { it.track })
    is Place.PhoneArtist -> Held(Library.songs.value.filter { it.artist.trim().equals(p.name.trim(), true) })
    is Place.Folder -> Held(LibraryRepository.folders(Library.songs.value).firstOrNull { it.first == p.name }?.second.orEmpty())
    is Place.Like -> { val t = OnlineTracks.get(p.song.id) ?: OnlineTrack(OnlineSource.YOUTUBE, "phone:${p.song.id}", p.song.title, p.song.artist, (p.song.durationMs / 1000).toInt(), ""); Held(Catalogue.like(c, t).known(), note = "from YouTube") }
    Place.Mix -> Held(Library.mix(c))
    Place.News -> Held(albums = Catalogue.news(c, cc))
    Place.Saved -> Held(Library.saved(c))
    Place.Server -> Held(HomeServer.songs(c, "").known())
    is Place.Fixed -> Held(p.songs, p.albums)
    is Place.Chart, is Place.Collections -> Held()
}

/** The first [n] songs, or as many as fit into [minutes]. Songs of unknown length count as four minutes. */
internal fun portion(songs: List<Song>, n: Int? = null, minutes: Int? = null): List<Song> {
    if (n != null) return songs.take(n)
    var left = (minutes ?: return songs) * 60_000L
    return songs.takeWhile { s -> val fits = left > 0; left -= s.durationMs.takeIf { it > 0 } ?: 240_000L; fits }
}

/** A list: its name, how much of it to play, its songs, and a last line. */
@Composable
fun ListPage(place: Place, current: Long, onMenu: (Song) -> Unit, onEditOrder: (String) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val cc = remember { Charts.country(ctx) }
    var again by remember(place) { mutableIntStateOf(0) }
    var held by remember(place) { mutableStateOf(if (place is Place.Fixed) Held(place.songs, place.albums) else null) }
    var problem by remember(place) { mutableStateOf<String?>(null) }
    var much by remember(place) { mutableStateOf("all") }
    var sure by remember(place) { mutableStateOf(false) }
    val topic = (place as? Place.Chart)?.topic ?: (place as? Place.Collections)?.topic
    if (topic != null) { // charts are kept on the phone and grow while they are open
        val feed by remember(place, again) { ChartFeed.of(ctx, topic, cc, again > 0) }.collectAsState()
        held = if (feed.empty) (if (feed.loading) null else Held()) else Held(remember(feed.tracks) { feed.tracks.map { it.toSong() } }, bundles = feed.collections)
        problem = if (feed.empty) feed.error else null
    } else LaunchedEffect(place, again, Mine.version.intValue, if (place is Place.Synced) SyncedPlaylists.version.intValue else 0) {
        if (place is Place.Fixed) return@LaunchedEffect
        problem = null
        try { held = read(ctx, place, cc) } catch (e: OnlineException) { problem = e.message }
    }
    val h = held; val songs = h?.songs.orEmpty()
    LazyColumn(Modifier.fillMaxSize().testTag("listPage"), contentPadding = PaddingValues(bottom = 8.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp)) { GlyphButton(R.drawable.hi_back, "Back") { Quiet.back() }; Spacer(Modifier.weight(1f)); DownloadButton(onlyBusy = true, onClick = LocalOpenDownloads.current) }
            if (songs.isNotEmpty()) Box(Modifier.padding(start = 22.dp, top = 8.dp, bottom = 16.dp)) { Collage(songs.take(4).map { it.id }, place.title, 124.dp) }
            Text(place.title, fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.7).sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp))
            val count = when { h == null -> null; h.songs.isNotEmpty() -> "${h.songs.size} ${if (place.kind == "podcast") "episodes" else if (h.songs.size == 1) "song" else "songs"}"; else -> null }
            Mono(listOfNotNull(place.kind, count, h?.note?.takeIf { it.isNotBlank() }).joinToString(", "), Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp))
            Spacer(Modifier.height(10.dp))
            when (place) {
                is Place.Playlist -> Doings("change order" to { onEditOrder(place.name) }, (if (sure) "tap again to delete" else "delete") to { if (sure) { PlaylistStore(ctx).delete(place.name); Quiet.note = "Playlist deleted. Its songs are still here."; Quiet.back() } else sure = true })
                is Place.Synced -> Doings(*listOfNotNull<Pair<String, () -> Unit>>(if (place.link.startsWith(SyncedPlaylists.FILE)) null else "sync now" to { Quiet.note = "Syncing\u2026"; scope.launch { try { SyncedPlaylists.sync(ctx, place.link); again++; Quiet.note = "Up to date" } catch (e: OnlineException) { Quiet.note = e.message } } },
                    (if (sure) "tap again to remove" else "remove") to { if (sure) { SyncedPlaylists.remove(ctx, place.link); Quiet.back() } else sure = true }).toTypedArray())
                is Place.Bundle -> if (place.c.source == OnlineSource.ARCHIVE && songs.isNotEmpty()) Doings("download all" to { val all = songs.mapNotNull { s -> OnlineTracks.get(s.id)?.let { DirectEngine.entry(it) } }; val new = all.filter { Library.onPhone(it) == null }
                    if (new.isNotEmpty()) { DownloadCenter.enqueue(ctx, place.title, new, asPlaylist = all.size > 1, again = true); Flight.throwIn(place.c.artUrl, place.title) }
                    Quiet.note = if (new.isEmpty()) "Already on your phone" else "Downloading ${new.size}" + if (new.size < all.size) ", skipped ${all.size - new.size}" else "" })
                is Place.Artist -> place.hit?.let { a -> Mine.version.intValue; val on = a.id in Mine.followed(ctx); Doings((if (on) "following" else "follow") to { Mine.follow(ctx, a.id, a.name, !on) }) }
                is Place.PhoneArtist -> if (place.name.isNotBlank()) Doings("all their music" to { Quiet.open(Place.Artist(null, place.name)) })
                else -> {}
            }
            if (songs.isNotEmpty()) {
                if (songs.size > 5) { Spacer(Modifier.height(8.dp)); Pick(listOf("5" to "5 songs", "30" to "30 min", "all" to "all"), much) { much = it } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun part(l: List<Song>) = when (much) { "5" -> portion(l, n = 5); "30" -> portion(l, minutes = 30); else -> l }
                    PageButton("Play", { Quiet.play(part(songs)) }, Modifier.weight(1.6f), primary = true)
                    if (songs.size > 1) PageButton("Shuffle", { Quiet.play(part(songs.shuffled())) }, Modifier.weight(1f))
                }
            }
        }
        val err = problem
        when {
            err != null -> item { Empty(err, null, "Try again") { again++ } }
            h == null -> item { if (place is Place.Like) Mono("finding songs\u2026", Modifier.padding(horizontal = 22.dp, vertical = 10.dp)); Waiting() }
            songs.isEmpty() && h.albums.isEmpty() && h.bundles.isEmpty() -> item {
                when (place) {
                    Place.Mix -> Empty("Not enough songs yet", "Add at least five songs.")
                    Place.News -> Empty("Nothing new right now", "From artists you follow and play.")
                    Place.Saved -> Empty("Nothing saved yet", "Tap the heart on a song.")
                    is Place.Playlist -> Empty("No songs in it yet", "Add some from a song's menu.")
                    else -> Empty("Nothing here right now", null, "Try again") { again++ }
                }
            }
            else -> {
                val artist = place is Place.Artist
                if (artist && songs.isNotEmpty()) item { Over("songs") }
                items(songs.size) { i -> SongLine(songs[i], songs[i].id == current, source = place !is Place.Folder && place !is Place.PhoneAlbum && place !is Place.PhoneArtist, tag = "row_$i", onMore = { onMenu(songs[i]) }) { Quiet.play(songs, i) } }
                if (h.albums.isNotEmpty()) {
                    if (artist) item { Over("albums and singles") }
                    items(h.albums.size) { i -> AlbumLine(h.albums[i], artist) }
                }
                items(h.bundles.size) { i -> BundleLine(h.bundles[i]) }
                item { TheEnd(if (songs.isNotEmpty() && h.albums.isEmpty()) "that's all ${songs.size}" else "that's everything") }
            }
        }
    }
}

@Composable
internal fun AlbumLine(a: AlbumHit, own: Boolean = false) = CoverLine(a.artUrl, "album" + a.id, a.title, if (own) (if (a.songs == 1) "single" else "${a.songs} songs") else a.artist, a.year) { Quiet.open(Place.Album(a)) }

@Composable
internal fun BundleLine(c: OnlineCollection) = CoverLine(c.artUrl, c.key, c.title, c.subtitle, if (c.source == OnlineSource.PODCAST) "podcast" else "archive") { Quiet.open(Place.Bundle(c)) }

/** A list as a row: cover, name, a detail, and one fact at the end. */
@Composable
internal fun CoverLine(art: String?, seed: String, title: String, detail: String, state: String, onClick: () -> Unit) {
    val ctx = LocalContext.current; Mine.version.intValue
    Column(Modifier.clickable(onClick = onClick).testTag("open_$title")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            UrlThumb(art, seed, 48.dp, 12.dp, grey = Mine.grey(ctx))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, fontSize = 13.sp, color = com.abhi.musicapp.ui.theme.GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp)); Mono(state, size = 12)
        }
    }
}
