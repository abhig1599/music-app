package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite
import com.abhi.musicapp.ui.theme.SurfaceSoft

/** Figma frames "Search" / "Search with past records" (47-13667) / "Search with recommendations" (47-13936). Render states only. */
enum class SearchFixture { None, PastRecords, Recommendations }

/** Recent searches (Figma "Search with past records"): newest first, at most 8, kept on the phone only. */
internal object SearchHistory {
    private const val KEY = "search_history"
    fun load(ctx: android.content.Context): List<String> =
        ctx.getSharedPreferences("music_app_prefs", 0).getString(KEY, "")!!.split('\n').filter { it.isNotBlank() }
    fun add(ctx: android.content.Context, q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        save(ctx, (listOf(t) + load(ctx).filterNot { it.equals(t, ignoreCase = true) }).take(8))
    }
    fun remove(ctx: android.content.Context, q: String) = save(ctx, load(ctx) - q)
    fun clear(ctx: android.content.Context) = save(ctx, emptyList())
    private fun save(ctx: android.content.Context, l: List<String>) =
        ctx.getSharedPreferences("music_app_prefs", 0).edit().putString(KEY, l.joinToString("\n")).apply()
}

/**
 * Search. Opens ready to type: the field is focused and the keyboard is up. Results update as you type (title, artist,
 * folder), with the matched part in orange. Before typing it shows your recent searches (tap to reuse, X to remove,
 * "Clear all"). Tapping a song plays from that result list and opens the player.
 */
@Composable
fun SearchScreen(onBack: () -> Unit, fixture: SearchFixture = SearchFixture.None, onOpenPlayer: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val live = fixture == SearchFixture.None
    var library by remember { mutableStateOf<List<com.abhi.musicapp.library.Song>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (live) library = com.abhi.musicapp.library.LibraryRepository.querySongsAsync(context) }
    var typed by remember { mutableStateOf(if (fixture == SearchFixture.Recommendations) "Hello" else "") }
    var history by remember { mutableStateOf(if (fixture == SearchFixture.PastRecords) listOf("Malcolm Todd", "Love songs", "Earrings") else if (live) SearchHistory.load(context) else emptyList()) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // Arrive ready to type: focus the field and raise the keyboard as the screen settles in.
    if (live) androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(120); runCatching { focus.requestFocus() }; keyboard?.show() }
    val q = typed.trim()
    val matches = if (q.isEmpty()) emptyList() else library.filter {
        it.title.contains(q, true) || it.artist.contains(q, true) || it.folder.substringAfterLast('/').contains(q, true)
    }
    val open: (Int) -> Unit = { i ->
        SearchHistory.add(context, q); keyboard?.hide()
        com.abhi.musicapp.playback.PlayerManager.playAll(matches, i); onOpenPlayer()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(40.dp))
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(com.abhi.musicapp.ui.theme.Raised).clickable { keyboard?.hide(); onBack() },
                contentAlignment = Alignment.Center) {
                Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_back), "Back", tint = InkBlack, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text("Search", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkBlack)
        }
        Spacer(Modifier.height(20.dp))
        var focused by remember { mutableStateOf(false) }
        val edge by androidx.compose.animation.animateColorAsState(if (focused) Orangs else com.abhi.musicapp.ui.theme.Hairline, androidx.compose.animation.core.tween(160), label = "fieldEdge")
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(com.abhi.musicapp.ui.theme.Raised)
                .border(if (focused) 1.5.dp else 1.dp, edge, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_search), null, tint = if (focused) Orangs else GrayText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (typed.isEmpty()) Text("Songs, artists or folders", fontSize = 17.sp, color = GrayText, maxLines = 1)
                BasicTextField(
                    typed, { typed = it }, singleLine = true, enabled = live,
                    textStyle = TextStyle(fontSize = 17.sp, color = InkBlack),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Orangs),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { SearchHistory.add(context, q); history = SearchHistory.load(context); keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused }.testTag("searchField"),
                )
            }
            if (typed.isNotEmpty()) Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { typed = ""; runCatching { focus.requestFocus() } }, contentAlignment = Alignment.Center) {
                Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_close), "Clear", tint = GrayText, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            if (q.isEmpty()) {
                if (history.isNotEmpty()) {
                    item { Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = GrayText, modifier = Modifier.weight(1f))
                        Text("Clear all", fontSize = 14.sp, color = Orangs, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = live) { SearchHistory.clear(context); history = emptyList() }.padding(6.dp))
                    } }
                    items(history.size) { k -> val h = history[k]
                        Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = live) { typed = h }.padding(start = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_search), null, tint = GrayText, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(h, fontSize = 16.sp, color = InkBlack, modifier = Modifier.weight(1f), maxLines = 1)
                            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(enabled = live) { SearchHistory.remove(context, h); history = SearchHistory.load(context) }, contentAlignment = Alignment.Center) {
                                Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_close), "Remove $h", tint = GrayText, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else item {
                    Text("Search your songs by title, artist or folder.", fontSize = 15.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                }
            } else if (live && matches.isEmpty()) item {
                Text("No songs match \u201C$q\u201D.", fontSize = 15.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            } else {
                val shown: List<Triple<Long, String, String>> = if (live) matches.map { Triple(it.id, it.title, it.artist) }
                    else listOf(Triple(1L, "Hello", "Adele"), Triple(2L, "Hello", "Lionel Richie"), Triple(3L, "Hello World", "Belle Perez"))
                items(shown.size) { i -> val (id, title, artist) = shown[i]
                    Row(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp)).background(com.abhi.musicapp.ui.theme.Raised)
                        .border(1.dp, com.abhi.musicapp.ui.theme.Hairline, RoundedCornerShape(12.dp)).clickable(enabled = live) { open(i) }.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        com.abhi.musicapp.ui.components.ArtworkThumb(id, 50.dp, 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(highlight(title, q), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(highlight(artist.ifBlank { "Unknown artist" }, q), fontFamily = GeistMono, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** [text] with every match of [q] in the accent colour. */
@Composable
private fun highlight(text: String, q: String): androidx.compose.ui.text.AnnotatedString {
    val accent = Orangs
    return androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        if (q.isEmpty()) return@buildAnnotatedString
        var from = 0
        while (true) {
            val at = text.indexOf(q, from, ignoreCase = true); if (at < 0) break
            addStyle(androidx.compose.ui.text.SpanStyle(color = accent), at, at + q.length); from = at + q.length
        }
    }
}
