package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.playback.SleepState
import com.abhi.musicapp.playback.SleepTimer
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs

private val SheetFill: androidx.compose.ui.graphics.Color @androidx.compose.runtime.Composable get() = com.abhi.musicapp.ui.theme.Palette.sheet
internal val SLEEP_PRESETS_MIN = listOf(10, 20, 30, 45, 60)
internal val SPEED_CHOICES = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/** "m:ss" with minutes allowed past 59 (the Figma chips show "10:01 M"). */
internal fun clockText(ms: Long): String { val t = (ms.coerceAtLeast(0) + 500) / 1000; return "%d:%02d".format(t / 60, t % 60) }

/** Custom time from the H and M boxes. Null when it is not a usable time (empty, 0, or over 24 h). */
internal fun customSleepMs(h: String, m: String): Long? {
    val hh = if (h.isEmpty()) 0 else h.toIntOrNull() ?: return null
    val mm = if (m.isEmpty()) 0 else m.toIntOrNull() ?: return null
    if (hh < 0 || mm < 0 || mm > 59) return null
    val total = (hh * 60L + mm) * 60_000L
    return if (total <= 0L || total > 24 * 3_600_000L) null else total
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun BottomSheet(heightDp: Int, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    // The same sheet for sleep, custom time, speed and lyrics. Material's modal sheet has its own window and sits on
    // top of the keyboard (the custom time fields and Continue stay visible while typing), like the Add API Key sheet.
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetFill, tonalElevation = 0.dp, scrimColor = com.abhi.musicapp.ui.theme.Scrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 16.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.Panel)) },
    ) {
        Column(Modifier.fillMaxWidth().height((heightDp - 31).dp).padding(horizontal = 24.dp), content = content)
    }
}

/** Figma "Sleep concept- set up": Turn off, 10/20/30/45 min, 1 hour, + custom, and "Play last one to end". */
@Composable
fun SleepTimerSheet(onDismiss: () -> Unit) {
    val state by SleepTimer.state.collectAsState()
    val lastToEnd by SleepTimer.playLastToEnd.collectAsState()
    var custom by remember { mutableStateOf(false) }
    if (custom) { CustomSleepSheet(onDismiss = onDismiss, onBack = { custom = false }); return }
    BottomSheet(heightDp = 540, onDismiss = onDismiss) {
        Text("Sleep timer", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        Spacer(Modifier.height(12.dp))
        @Composable fun row(label: String, selected: Boolean, onClick: () -> Unit) {
            Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontFamily = GeistMono, fontSize = 15.sp, color = if (selected) Orangs else InkBlack, modifier = Modifier.weight(1f))
                if (selected) Icon(Icons.Filled.Check, null, tint = Orangs, modifier = Modifier.size(18.dp))
            }
        }
        row("Turn off", state == SleepState.Off) { SleepTimer.cancel(); onDismiss() }
        SLEEP_PRESETS_MIN.forEach { m ->
            val label = if (m == 60) "1 hour later" else "$m min. later"
            val sel = (state as? SleepState.Counting)?.totalMs == m * 60_000L
            row(label, sel) { SleepTimer.start(m * 60_000L); onDismiss() }
        }
        Row(Modifier.fillMaxWidth().height(40.dp).clickable { custom = true }, verticalAlignment = Alignment.CenterVertically) {
            Text("+ custom", fontFamily = GeistMono, fontSize = 13.sp, color = InkBlack, modifier = Modifier.weight(1f))
            Text("set >", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Play last one to end", fontFamily = GeistMono, fontSize = 15.sp, color = InkBlack)
            }
            Switch(checked = lastToEnd, onCheckedChange = { SleepTimer.playLastToEnd.value = it },
                colors = SwitchDefaults.colors(checkedTrackColor = Orangs, checkedThumbColor = Color.White))
        }
    }
}

/** Figma "Sleep concept - custom no.": hours and minutes boxes and Continue. */
@Composable
internal fun CustomSleepSheet(onDismiss: () -> Unit, onBack: () -> Unit, initialH: String = "", initialM: String = "") {
    var h by remember { mutableStateOf(initialH) }
    var m by remember { mutableStateOf(initialM) }
    val ms = customSleepMs(h, m)
    BottomSheet(heightDp = 360, onDismiss = onDismiss) {
        Text("Custom time", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Same input box as everywhere else; the digits stay large and monospaced so the time reads at a glance.
            @Composable fun box(v: String, unit: String, set: (String) -> Unit, modifier: Modifier) {
                com.abhi.musicapp.ui.components.InputBox(
                    v, { set(it.filter(Char::isDigit).take(2)) }, "00", modifier = modifier,
                    textStyle = TextStyle(fontFamily = GeistMono, fontSize = 22.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    trailing = { Text(unit, fontFamily = GeistMono, fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(end = 8.dp)) },
                )
            }
            box(h, "H", { h = it }, Modifier.weight(1f))
            box(m, "M", { m = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(if (ms == null && (h.isNotEmpty() || m.isNotEmpty())) "Use 1 minute to 24 hours (minutes 0-59)." else "", fontSize = 11.sp, color = GrayText)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (ms != null) Orangs else GrayLight)
            .then(if (ms != null) Modifier.clickable { SleepTimer.start(ms); onDismiss() } else Modifier), contentAlignment = Alignment.Center) {
            Text("Continue", fontFamily = GeistMono, fontSize = 14.sp, color = if (ms != null) Color.White else GrayText)
        }
        Spacer(Modifier.height(10.dp))
        Text("Back", fontSize = 13.sp, color = GrayText, modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onBack).padding(8.dp))
    }
}

/** Figma "Speed" sheet, wired to Media3 playback speed. Applies to the current and following songs until changed. */
@Composable
fun SpeedSheet(onDismiss: () -> Unit) {
    val st by PlayerManager.state.collectAsState()
    BottomSheet(heightDp = 374, onDismiss = onDismiss) {
        Text("Speed", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        Spacer(Modifier.height(10.dp))
        SPEED_CHOICES.forEach { sp ->
            val sel = kotlin.math.abs(st.speed - sp) < 0.01f
            val label = if (sp == 1.0f) "1.0x (Default)" else "${sp}x".replace("0.5x", "0.5x")
            Row(Modifier.fillMaxWidth().height(40.dp).clickable { PlayerManager.setSpeed(sp); onDismiss() }, verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontFamily = GeistMono, fontSize = 13.sp, color = if (sel) Orangs else InkBlack, modifier = Modifier.weight(1f))
                if (sel) Icon(Icons.Filled.Check, null, tint = Orangs, modifier = Modifier.size(18.dp))
            }
        }
    }
}


/**
 * Lyrics: from the song file, from a download, or found online (LRCLIB) when the user allows that. Timed lyrics follow
 * the song: the current line is orange and kept in view, and tapping a line jumps there. Share picks up to five lines
 * and turns them into a picture.
 */
@Composable
fun LyricsSheet(mediaId: Long, title: String, artist: String = "", durationMs: Long = 0L,
    /** Another player to follow (YouTube's), instead of the app's own. */
    position: (() -> Long)? = null, onSeek: ((Long) -> Unit)? = null, heightDp: Int = 620, onDismiss: () -> Unit) =
    BottomSheet(heightDp = heightDp, onDismiss = onDismiss) { LyricsBody(mediaId, title, artist, durationMs, position, onSeek) }

/** The lyrics themselves, for the sheet and for the player's lyrics face ([heading] off: only the words and the share button). */
@Composable
fun androidx.compose.foundation.layout.ColumnScope.LyricsBody(mediaId: Long, title: String, artist: String, durationMs: Long,
    position: (() -> Long)? = null, onSeek: ((Long) -> Unit)? = null, heading: Boolean = true) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var text by remember(mediaId) { mutableStateOf<String?>(null) }
    var loaded by remember(mediaId) { mutableStateOf(false) }
    var online by remember(mediaId) { mutableStateOf(com.abhi.musicapp.playback.SoundPrefs.onlineLyrics(ctx)) }
    var problem by remember(mediaId) { mutableStateOf<String?>(null) }
    var picking by remember(mediaId) { mutableStateOf(false) }
    var picked by remember(mediaId) { mutableStateOf(emptySet<Int>()) }
    androidx.compose.runtime.LaunchedEffect(mediaId, online, durationMs > 0) { // the length tells one recording from another
        if (durationMs <= 0) kotlinx.coroutines.delay(4_000)
        loaded = false; problem = null
        val w = com.abhi.musicapp.library.SongLyrics.load(ctx, mediaId, title, artist, durationMs, online)
        text = w.text; problem = w.problem
        loaded = true
    }
    val timed = remember(text) { text?.let { parseLrc(it) }.orEmpty() }
    val lines = remember(text) { if (timed.isNotEmpty()) timed.map { it.second } else text?.lines()?.map { it.trim() }.orEmpty() }
    val player by com.abhi.musicapp.playback.PlayerManager.state.collectAsState()
        if (heading || picking) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (picking) "Choose up to 5 lines" else "Lyrics", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                Text(title, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (lines.any { it.isNotBlank() }) com.abhi.musicapp.ui.components.RoundButton(
                if (picking) com.abhi.musicapp.R.drawable.hi_close else com.abhi.musicapp.R.drawable.hi_share, if (picking) "Stop choosing" else "Share lyrics", { picking = !picking; picked = emptySet() })
        }
        if (heading || picking) Spacer(Modifier.height(16.dp))
        when {
            !loaded -> Column(Modifier.fillMaxWidth().then(if (heading) Modifier.padding(vertical = 24.dp) else Modifier.weight(1f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { com.abhi.musicapp.ui.quiet.TickSpinner(44.dp); Spacer(Modifier.height(12.dp)); Text("Looking for lyrics\u2026", fontSize = 15.sp, color = GrayText) }
            text == null -> Column(Modifier.fillMaxWidth().then(if (heading) Modifier.padding(top = 24.dp) else Modifier.weight(1f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_lyrics), null, tint = GrayText, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(12.dp))
                Text("No lyrics found", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                Spacer(Modifier.height(6.dp))
                Text(problem ?: if (online) "Not in the lyrics library yet." else "Look online? Only title and artist are sent.",
                    fontSize = 14.sp, lineHeight = 20.sp, color = GrayText, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                if (!online) com.abhi.musicapp.ui.components.PageButton("Look online", { com.abhi.musicapp.playback.SoundPrefs.setOnlineLyrics(ctx, true); online = true }, primary = true)
                else com.abhi.musicapp.ui.components.PageButton("Search the web", {
                    val q = android.net.Uri.encode("$title $artist lyrics".replace("  ", " "))
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$q")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
            }
            else -> {
                val current = if (timed.isEmpty()) -1 else timed.indexOfLast { it.first <= (position?.invoke() ?: player.positionMs) }.coerceAtLeast(0)
                val list = androidx.compose.foundation.lazy.rememberLazyListState()
                // While lines are being chosen the list stays where the reader put it.
                if (timed.isNotEmpty()) androidx.compose.runtime.LaunchedEffect(current, picking) { if (!picking) list.animateScrollToItem((current - 2).coerceAtLeast(0)) }
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(if (timed.isEmpty()) 2.dp else 12.dp)) {
                    items(lines.size) { i ->
                        val on = !picking && i == current; val chosen = i in picked
                        val c by androidx.compose.animation.animateColorAsState(when { on -> Orangs; picking -> InkBlack; timed.isEmpty() -> InkBlack; else -> InkBlack.copy(alpha = if (i < current) 0.35f else 0.55f) }, label = "lyricLine")
                        Text(lines[i].ifBlank { if (timed.isEmpty()) " " else "\u2022 \u2022 \u2022" }, fontSize = if (timed.isEmpty()) 19.sp else 22.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = c, lineHeight = 30.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (chosen) com.abhi.musicapp.ui.theme.Raised else Color.Transparent)
                                .then(if (picking && lines[i].isNotBlank()) Modifier.clickable { picked = if (chosen) picked - i else if (picked.size < 5) picked + i else picked }
                                    else if (!picking && timed.isNotEmpty()) Modifier.clickable { (onSeek ?: { com.abhi.musicapp.playback.PlayerManager.seekTo(it) })(timed[i].first) } else Modifier)
                                .padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    if (!heading && !picking) item { Text("Share some lines", fontFamily = com.abhi.musicapp.ui.theme.GeistMono, fontSize = 13.sp, color = GrayText, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { picking = true }.padding(horizontal = 8.dp, vertical = 14.dp)) }
                    item { Spacer(Modifier.height(if (picking) 24.dp else 160.dp)) }
                }
                if (picking) com.abhi.musicapp.ui.components.PageButton("Share picture", {
                    scope.launch {
                        val cover = com.abhi.musicapp.ui.components.ArtworkCache.load(ctx, mediaId)?.image?.asAndroidBitmap()
                        val card = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.abhi.musicapp.ui.ShareCards.lyrics(picked.sorted().map { lines[it] }, title, artist, cover) }
                        com.abhi.musicapp.ui.ShareCards.share(ctx, card, "lyrics"); picking = false; picked = emptySet()
                    }
                }, Modifier.fillMaxWidth().padding(bottom = 16.dp), primary = true, enabled = picked.isNotEmpty(), icon = com.abhi.musicapp.R.drawable.hi_share)
            }
        }
}

/** Timed lyric lines from LRC text ("[01:02.50]words"); empty when the text has no timestamps. */
internal fun parseLrc(text: String): List<Pair<Long, String>> {
    val tag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    val out = ArrayList<Pair<Long, String>>()
    text.lineSequence().forEach { line ->
        val tags = tag.findAll(line).toList()
        if (tags.isEmpty()) return@forEach
        val words = line.substring(tags.last().range.last + 1).trim()
        tags.forEach { m ->
            val frac = m.groupValues[3]
            val ms = m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 +
                (if (frac.isEmpty()) 0 else frac.padEnd(3, '0').take(3).toLong())
            out.add(ms to words)
        }
    }
    return out.sortedBy { it.first }
}

