package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.library.PlaylistStore
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack

/**
 * Shipped (non-fixture) add-to-playlist flow, backed by [PlaylistStore]. Visual style borrows the Figma
 * 'Add to playlist' sheet / 'New playlist' card colours, but the layout is NOT measured from Figma (adaptation).
 * Never deletes audio files.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(songId: Long, onDone: () -> Unit) {
    // Lark-style: "+ New playlist" first, then every playlist with a cover mark and count. Tap adds (or removes, when the
    // song is already in it: it carries a check). A short "Added to ..." confirms, then the sheet closes on its own.
    val context = LocalContext.current
    val store = remember { PlaylistStore(context) }
    // Counts use the library already in memory (no MediaStore read on the UI thread while the sheet opens).
    var visibleIds by remember { mutableStateOf(com.abhi.musicapp.library.LibraryRepository.lastSongs?.map { it.id }?.toSet() ?: emptySet()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { visibleIds = com.abhi.musicapp.library.LibraryRepository.querySongsAsync(context).map { it.id }.toSet() }
    var playlists by remember { mutableStateOf(store.load()) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var doneName by remember { mutableStateOf<String?>(null) }
    var removed by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(doneName) { if (doneName != null) { kotlinx.coroutines.delay(650); onDone() } }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Material's modal sheet lives in its own window and sits on top of the keyboard (the name field and the
    // Create button stay visible while typing, like an iPhone sheet), the same as the Add API Key sheet.
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDone,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = com.abhi.musicapp.ui.theme.SheetFill, tonalElevation = 0.dp, scrimColor = com.abhi.musicapp.ui.theme.Scrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 14.dp).size(40.dp, 5.dp).clip(androidx.compose.foundation.shape.CircleShape).background(com.abhi.musicapp.ui.theme.Panel)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).navigationBarsPadding()) {
            val n = doneName
            if (n != null) {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_check_circle), null, tint = com.abhi.musicapp.ui.theme.Orangs, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(if (removed) "Removed from $n" else "Added to $n", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                }
                Spacer(Modifier.height(24.dp))
                return@Column
            }
            Text(if (creating) "New playlist" else "Add to playlist", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = InkBlack)
            Spacer(Modifier.height(12.dp))
            if (songId == -1L) { // online songs have ids below -1000
                Text("No song is loaded.", fontSize = 14.sp, color = GrayText); Spacer(Modifier.height(24.dp)); return@Column
            }
            if (creating) {
                // Shared by the Create button and the keyboard's Done key (the keyboard can cover the buttons).
                fun createAndAdd() {
                    if (name.isBlank()) return
                    if (store.create(name)) { store.addSong(name.trim(), songId); doneName = name.trim() }
                    else error = "A playlist with that name already exists."
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                com.abhi.musicapp.ui.components.InputBox(
                    name, { name = it; error = null }, "Playlist name",
                    fieldModifier = Modifier.focusRequesterCompat(focus),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { createAndAdd() }),
                )
                error?.let { Text(it, fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Raised)
                        .border(1.dp, com.abhi.musicapp.ui.theme.Hairline, RoundedCornerShape(10.dp)).clickable { creating = false; name = "" },
                        contentAlignment = Alignment.Center) { Text("Cancel", fontFamily = com.abhi.musicapp.ui.theme.GeistMono, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack) }
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (name.isBlank()) com.abhi.musicapp.ui.theme.Panel else com.abhi.musicapp.ui.theme.Orangs)
                        .clickable(enabled = name.isNotBlank()) {
                            createAndAdd()
                        }, contentAlignment = Alignment.Center) { Text("Create & add", fontFamily = com.abhi.musicapp.ui.theme.GeistMono, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (name.isBlank()) GrayText else com.abhi.musicapp.ui.theme.OnAccent) }
                }
                Spacer(Modifier.height(24.dp))
                return@Column
            }
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).clickable { creating = true }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Raised)
                        .border(1.dp, com.abhi.musicapp.ui.theme.Hairline, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        Text("+", fontSize = 26.sp, color = InkBlack)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text("New playlist", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                }
                playlists.forEach { p ->
                    val has = songId in p.songIds
                    Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).clickable {
                        if (has) { store.removeSong(p.name, songId); removed = true } else { store.addSong(p.name, songId); removed = false }
                        playlists = store.load(); doneName = p.name
                    }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Panel), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.ui.components.musicBlob(p.name)), null, tint = GrayText, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1)
                            Text("${p.songIds.count { it in visibleIds || com.abhi.musicapp.online.OnlineTracks.isOnline(it) }} songs", fontSize = 13.sp, color = GrayText)
                        }
                        if (has) androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_check_circle), "In this playlist", tint = com.abhi.musicapp.ui.theme.Orangs, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private fun Modifier.androidxImePadding(): Modifier = this.imePadding()
private fun Modifier.graphicsLayerTranslate(f: Float): Modifier = this.then(Modifier.graphicsLayer { translationY = f * size.height })
private fun Modifier.focusRequesterCompat(r: androidx.compose.ui.focus.FocusRequester): Modifier = this.focusRequester(r)
