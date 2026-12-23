package com.abhi.musicapp.ui.quiet

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.Mine
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.online.OnlineSource
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.ui.components.ArtworkThumb
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Scrim
import com.abhi.musicapp.ui.theme.themed

/*
 * The parts every page of the app is made of. One look: no cards inside cards, a hairline between rows, one typeface for
 * words and Geist Mono for facts (times, counts, states, where a song is from). Colour means "playing now".
 */

/** Where the user is. Kept for as long as the app runs, so coming back from another page lands in the same place. */
object Quiet {
    var tab by mutableStateOf(Mine.Tab.NOW)
    /** Lists opened from Find or Mine, on top of that tab. */
    val stack = mutableStateListOf<Place>()
    var query by mutableStateOf("")
    var shelf by mutableStateOf(Shelf.SONGS)
    /** A short line at the bottom that goes away by itself. */
    var note by mutableStateOf<String?>(null)
    /** A link or some words another app shared with this one; Find opens with it. */
    var incoming by mutableStateOf<String?>(null)
    /** Find opens with the keyboard up. */
    var typing by mutableStateOf(false)
    /** The sheet that brings playlists over from other services. */
    var bring by mutableStateOf(false)
    /** The player is open, on top of the page it was opened from. */
    var player by mutableStateOf(false)
    /** How deep the lists were when one was opened from the player: going back to there shows the player again. */
    private var playerUnder = -1
    private var started = false

    fun begin(c: android.content.Context) { if (!started) { started = true; if (query.isEmpty()) tab = Mine.start(c) } }
    fun go(t: Mine.Tab) { player = false; playerUnder = -1; if (t == tab) stack.clear() else { stack.clear(); tab = t } }
    fun open(p: Place) { if (player) { playerUnder = stack.size; player = false }; stack.add(p) }
    /** One step back: out of the player, else out of the last list. False when there is nothing to leave. */
    fun back(): Boolean = when {
        player -> { player = false; true }
        stack.isNotEmpty() -> { stack.removeAt(stack.lastIndex); if (stack.size == playerUnder) { playerUnder = -1; player = true }; true }
        else -> false
    }
    fun play(songs: List<Song>, at: Int = 0) { com.abhi.musicapp.playback.Session.play(songs.map { Library.owned(it) ?: it }, at); playerUnder = -1; player = true }
    internal fun resetForTest() { started = false; tab = Mine.Tab.NOW; stack.clear(); query = ""; shelf = Shelf.SONGS; note = null; incoming = null; typing = false; bring = false; player = false; playerUnder = -1 }
}
/** Opens the list of downloads. */
val LocalOpenDownloads = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

enum class Shelf(val label: String) { SONGS("songs"), PLAYLISTS("playlists"), ALBUMS("albums"), ARTISTS("artists"), FOLDERS("folders") }

/** The accent as text: darkened on the light theme so it can be read. */
val AccentText: Color @Composable get() = themed(lerp(Orangs, Color.Black, 0.28f), Orangs)

private val neatKept = android.util.LruCache<String, String>(600)
private val neatJunk = Regex("""(?i)\b(official|video|audio|lyrics?|lyrical|visuali[sz]er|full song|hd|hq|4k|8k|remaster(ed)?|mv|m/v|from)\b""")
/** A song's name as it is shown: without "(Official Video)", "| Label | Actors" and hashtags. The name itself is not changed. */
fun neat(title: String): String = neatKept.get(title) ?: run {
    val part = title.split('|', '\uFF5C').map { p -> p.replace(Regex("""[(\[][^)\]]*[)\]]""")) { if (neatJunk.containsMatchIn(it.value)) "" else it.value }.replace(Regex("""(?i)#(new|video|song|\w*music)?\b"""), " ").replace("@", "")
        .replace(Regex("""(?i)\s+(official|full|music|lyrical|hd|4k)*\s*(music video|video song|full song|full video|lyrical|lyric video|official video|official audio)\s*$"""), "").replace(Regex("""\.(mp3|m4a|flac|wav|ogg|opus)$"""), "").replace(Regex("""\s+"""), " ").trim(' ', '-', ',') }.firstOrNull { it.length > 1 }
    (part ?: title).also { neatKept.put(title, it) }
}

/** "just now", "5 min ago", "3 h ago", "2 days ago". */
fun ago(at: Long, now: Long = System.currentTimeMillis()): String { val m = (now - at) / 60_000; return when { m < 2 -> "just now"; m < 60 -> "$m min ago"; m < 48 * 60 -> "${m / 60} h ago"; else -> "${m / 1440} days ago" } }

/** Where a song comes from, in one word. */
fun sourceWord(id: Long): String = when (OnlineTracks.get(id)?.source) {
    null -> if (OnlineTracks.isOnline(id)) "online" else "phone"
    OnlineSource.YOUTUBE -> "youtube"; OnlineSource.AUDIUS -> "audius"; OnlineSource.ARCHIVE -> "archive"; OnlineSource.PODCAST -> "podcast"; OnlineSource.SERVER -> "server"; OnlineSource.PREVIEW -> "preview"
}

@Composable
fun Title(text: String, end: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 14.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = InkBlack, letterSpacing = (-0.9).sp, modifier = Modifier.weight(1f).semantics { heading() })
        end()
    }
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier, color: Color = GrayText, size: Int = 13, align: TextAlign? = null, lines: Int = 2) =
    Text(text, modifier, fontFamily = GeistMono, fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.Medium, color = color, textAlign = align, maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Ellipsis)

/** The name of a group, and what can be done with all of it. */
@Composable
fun Over(text: String, action: String? = null, onAction: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 28.dp, bottom = 6.dp).heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text.replaceFirstChar { it.uppercase() }, fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.weight(1f).semantics { heading() })
    if (action != null) Mono(action, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).testTag("do_$action").padding(horizontal = 10.dp, vertical = 6.dp))
}

/** The last line of a list. Lists here have one. */
@Composable
fun TheEnd(text: String) = Mono(text, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp), align = TextAlign.Center)

@Composable
fun Hair() = Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(1.dp).background(Palette.hairline))

@Composable
fun GlyphButton(icon: Int, label: String, modifier: Modifier = Modifier, tint: Color = InkBlack, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(painterResource(icon), label, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** Something to open or do: its name, and at the end its state or count. */
@Composable
fun Line(title: String, state: String = "", icon: Int? = null, detail: String? = null, tag: String = title, detailLines: Int = 2, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).testTag("line_$tag")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 22.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(painterResource(icon), null, tint = InkBlack, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(16.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, fontSize = 13.sp, lineHeight = 17.sp, color = GrayText, maxLines = detailLines, overflow = TextOverflow.Ellipsis)
            }
            if (state.isNotEmpty()) { Spacer(Modifier.width(12.dp)); Mono(state, align = TextAlign.End, modifier = Modifier.padding(start = 0.dp)) }
        }
        Box(Modifier.fillMaxWidth().padding(start = if (icon != null) 60.dp else 22.dp, end = 22.dp).height(1.dp).background(Palette.hairline))
    }
}

/** A song. The cover is grey until the song plays; where it is from stands at the end as one word. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongLine(song: Song, playing: Boolean, find: String = "", source: Boolean = true, tag: String = "song_${song.id}", onMore: () -> Unit, onClick: () -> Unit) {
    val ctx = LocalContext.current; Mine.version.intValue
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onMore, onLongClickLabel = "More").testTag(tag).semantics { selected = playing }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkThumb(song.id, 48.dp, 12.dp, grey = !playing && Mine.grey(ctx))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(marked(neat(song.title), find), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (playing) AccentText else InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(marked(song.artist.ifBlank { "Unknown artist" }, find), fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (source && OnlineTracks.isOnline(song.id)) { Spacer(Modifier.width(10.dp)); Mono(sourceWord(song.id), size = 12) } // on the phone is the usual case: said only when it isn't
        }
    }
}

/** The typed words stand out by weight, not colour. */
@Composable
private fun marked(text: String, q: String): AnnotatedString {
    val at = if (q.length < 2) -1 else text.indexOf(q, ignoreCase = true)
    if (at < 0) return AnnotatedString(text)
    return buildAnnotatedString { append(text.substring(0, at)); withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append(text.substring(at, at + q.length)) }; append(text.substring(at + q.length)) }
}

/** A row of words of which one is chosen. */
@Composable
fun <T> Words(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            options.forEach { (v, label) -> val on = v == chosen
                Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onChoose(v) }.semantics { selected = on }.testTag("word_$label").padding(horizontal = 10.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
                    Mono(label, Modifier.padding(top = 13.dp, bottom = 11.dp), if (on) InkBlack else GrayText, 15)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) Orangs else Color.Transparent))
                }
            }
        }
        Hair()
    }
}

/** A choice of a few, side by side. */
@Composable
fun <T> Pick(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 22.dp).clip(RoundedCornerShape(12.dp)).background(Panel).padding(4.dp)) {
        options.forEach { (v, label) -> val on = v == chosen
            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(9.dp)).background(if (on) InkBlack else Color.Transparent).clickable { onChoose(v) }.semantics { selected = on }.testTag("pick_$label"), contentAlignment = Alignment.Center) {
                Mono(label, color = if (on) Palette.bg else GrayText, size = 14)
            }
        }
    }
}

/** Two or three actions in words at the end of a line. */
@Composable
fun Doings2(vararg what: Pair<String, () -> Unit>) = what.forEach { (label, f) -> Mono(label, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = f).testTag("do_$label").padding(horizontal = 10.dp, vertical = 12.dp), InkBlack, 14, lines = 1) }

/** Small actions in words, side by side. */
@Composable
fun Doings(vararg what: Pair<String, () -> Unit>) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        what.forEach { (label, f) -> Mono(label, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = f).testTag("do_$label").padding(horizontal = 10.dp, vertical = 14.dp), InkBlack, 14) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, detail: String? = null, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Palette.bg, tonalElevation = 0.dp, scrimColor = Scrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(Palette.dimTick)) }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.3).sp, modifier = Modifier.padding(horizontal = 22.dp).padding(top = 6.dp).semantics { heading() })
            if (detail != null) Text(detail, fontSize = 15.sp, lineHeight = 21.sp, color = GrayText, modifier = Modifier.padding(horizontal = 22.dp).padding(top = 2.dp))
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun SwitchLine(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Column { Box(Modifier.padding(horizontal = 22.dp)) { com.abhi.musicapp.ui.components.SwitchRow(title, detail, on, onChange) }; Hair() }
}

/** Nothing to show, and what can be done about it. */
@Composable
fun Empty(title: String, detail: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 30.dp)) {
        Text(title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        if (detail != null) { Spacer(Modifier.height(6.dp)); Text(detail, fontSize = 15.sp, lineHeight = 21.sp, color = GrayText) }
        if (action != null) { Spacer(Modifier.height(18.dp)); com.abhi.musicapp.ui.components.PageButton(action, onAction) }
    }
}

/** Quiet bars where rows will be. */
@Composable
fun Waiting(rows: Int = 6) = Column {
    repeat(rows) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Panel)); Spacer(Modifier.width(14.dp))
            Column { Box(Modifier.size(150.dp, 11.dp).clip(CircleShape).background(Panel)); Spacer(Modifier.height(9.dp)); Box(Modifier.size(90.dp, 9.dp).clip(CircleShape).background(Panel)) }
        }
    }
}
