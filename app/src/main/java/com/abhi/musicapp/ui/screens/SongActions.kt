package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.components.ArtworkThumb
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Scrim
import com.abhi.musicapp.ui.theme.SheetFill

/**
 * Long-press a song (Lark Player / Apple Music context menu): Play next, Add to queue, Add to playlist, Share.
 * Queue actions confirm with a short line and close; Add to playlist opens the playlist sheet for that song.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(song: Song, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var addTo by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(note) { if (note != null) { kotlinx.coroutines.delay(600); onDismiss() } }
    if (addTo) { AddToPlaylistSheet(song.id) { onDismiss() }; return }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetFill, tonalElevation = 0.dp, scrimColor = Scrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Panel)) }) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 18.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkThumb(song.id, 50.dp, 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist.ifBlank { "Unknown artist" }, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            val n = note
            if (n != null) {
                Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.hi_check_circle), null, tint = com.abhi.musicapp.ui.theme.Orangs, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(n, fontSize = 16.sp, color = InkBlack)
                }
                return@Column
            }
            Action(R.drawable.hi_play_next, "Play next") { PlayerManager.playNext(song); note = "Plays next" }
            Action(R.drawable.hi_add_queue, "Add to queue") { PlayerManager.addToQueue(song); note = "Added to the queue" }
            Action(R.drawable.hi_playlist_add, "Add to playlist") { addTo = true }
            Action(R.drawable.hi_share, "Share") { shareCurrent(ctx, song.id, song.title); onDismiss() }
        }
    }
}

@Composable
private fun Action(icon: Int, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp).testTag("action_$label"),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = InkBlack, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, fontFamily = GeistMono, fontSize = 15.sp, color = InkBlack)
    }
}

/**
 * Artists tab: every artist with a song count; tapping opens that artist's songs. Untagged songs gather under
 * "Unknown artist", last.
 */
fun artistsOf(songs: List<Song>): List<Pair<String, List<Song>>> =
    songs.groupBy { it.artist.ifBlank { "" } }
        .map { (a, l) -> a to l.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }) }
        .sortedWith(compareBy<Pair<String, List<Song>>> { it.first.isEmpty() }.thenBy(String.CASE_INSENSITIVE_ORDER) { com.abhi.musicapp.library.SongSort.titleKey(it.first) })

/** One artist's songs; tap plays from there, long-press for actions. */
@Composable
fun ArtistScreen(name: String, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val ctx = LocalContext.current
    var songs by remember { mutableStateOf(com.abhi.musicapp.library.LibraryRepository.lastSongs?.let { l -> artistsOf(l).firstOrNull { it.first == name }?.second }.orEmpty()) }
    androidx.compose.runtime.LaunchedEffect(name) {
        songs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { artistsOf(com.abhi.musicapp.library.LibraryRepository.querySongs(ctx)).firstOrNull { it.first == name }?.second.orEmpty() }
    }
    var actions by remember { mutableStateOf<Song?>(null) }
    val now by PlayerManager.state.collectAsState()
    // Rows run edge to edge with their own 20dp margins (same as Home), under a header with the page's 22dp margin.
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(start = 22.dp, end = 20.dp, top = 41.dp, bottom = 16.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.Raised).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.hi_back), "Back", tint = InkBlack, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text(name.ifEmpty { "Unknown artist" }, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text("${songs.size} songs", fontFamily = GeistMono, fontSize = 13.sp, color = GrayText)
            }
        }
        items(songs.size) { i -> val s = songs[i]
            val on = now.isPlaying && now.mediaId == s.id
            com.abhi.musicapp.ui.components.SongRow(s.title, s.album.ifEmpty { s.artist.ifBlank { "Unknown artist" } },
                trailing = { if (on) com.abhi.musicapp.ui.components.NowPlayingGlyph(playing = true) },
                onClick = { PlayerManager.playAll(songs, i); onOpenPlayer() },
                active = on,
                onLongClick = { actions = s })
        }
    }
    actions?.let { SongActionsSheet(it) { actions = null } }
}
