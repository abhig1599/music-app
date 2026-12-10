package com.abhi.musicapp.ui.screens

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

@Composable
private fun BottomSheet(heightDp: Int, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    // Slides up from the bottom (260 ms) while the scrim fades in; the same sheet for sleep, speed and lyrics.
    val enter = remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { enter.animateTo(0f, androidx.compose.animation.core.tween(com.abhi.musicapp.ui.MotionSpec.SHEET_IN_MS, easing = com.abhi.musicapp.ui.MotionSpec.EnterEasing)) }
    Box(Modifier.fillMaxSize().background(com.abhi.musicapp.ui.theme.Scrim.copy(alpha = com.abhi.musicapp.ui.theme.Scrim.alpha * (1f - enter.value))).clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onDismiss() }) {
        Column(
            Modifier.align(Alignment.BottomCenter).imePadding().fillMaxWidth().height(heightDp.dp)
                .graphicsLayer { translationY = enter.value * size.height }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(SheetFill)
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {}
                .padding(horizontal = 24.dp),
        ) {
            Box(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.Panel))
            Spacer(Modifier.height(16.dp))
            content()
        }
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
            @Composable fun box(v: String, unit: String, set: (String) -> Unit, modifier: Modifier) {
                Row(modifier.height(56.dp).clip(RoundedCornerShape(10.dp)).background(GrayLight.copy(alpha = 0.5f)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(v, { set(it.filter(Char::isDigit).take(2)) }, singleLine = true,
                        textStyle = TextStyle(fontFamily = GeistMono, fontSize = 24.sp, color = if (v.isEmpty()) GrayText else InkBlack),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), cursorBrush = SolidColor(Orangs),
                        decorationBox = { inner -> Box { if (v.isEmpty()) Text("00", fontFamily = GeistMono, fontSize = 24.sp, color = GrayText); inner() } },
                        modifier = Modifier.weight(1f))
                    Text(unit, fontFamily = GeistMono, fontSize = 13.sp, color = GrayText)
                }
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


/** Lyrics: shows lyrics embedded in the MP3 file when there are any; otherwise an honest empty state. No lyrics service, no downloads. */
@Composable
fun LyricsSheet(mediaId: Long, title: String, onDismiss: () -> Unit) {
    // Lark-style lyrics: large lines. Timed lyrics ([mm:ss.xx] lines) follow the song: the current line is orange and
    // kept in the middle, the rest dimmed, and tapping a line jumps there. Plain lyrics read as a calm column.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var text by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(mediaId) {
        text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (mediaId < 0) null else com.abhi.musicapp.library.EmbeddedLyrics.read(ctx, android.content.ContentUris.withAppendedId(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId))
                ?: com.abhi.musicapp.download.DownloadedLyrics.read(ctx, mediaId) // timed lyrics that came with a YouTube download
        }
        loaded = true
    }
    val timed = remember(text) { text?.let { parseLrc(it) }.orEmpty() }
    val player by com.abhi.musicapp.playback.PlayerManager.state.collectAsState()
    BottomSheet(heightDp = 620, onDismiss = onDismiss) {
        Text("Lyrics", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        Text(title, fontSize = 13.sp, color = com.abhi.musicapp.ui.theme.GrayText, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Spacer(Modifier.height(16.dp))
        when {
            !loaded -> Text("Looking for lyrics in the file\u2026", fontSize = 15.sp, color = com.abhi.musicapp.ui.theme.GrayText)
            text == null -> Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_lyrics), null, tint = com.abhi.musicapp.ui.theme.GrayText, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(12.dp))
                Text("No lyrics in this file", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                Spacer(Modifier.height(6.dp))
                Text("Lyrics show here when they are saved inside the song file, or came with a download. Timed lyrics follow the music.",
                    fontSize = 13.sp, color = com.abhi.musicapp.ui.theme.GrayText, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(com.abhi.musicapp.ui.theme.Raised).clickable {
                    val q = android.net.Uri.encode("$title lyrics")
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$q")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }.padding(horizontal = 16.dp, vertical = 12.dp)) { Text("Search the web", fontSize = 14.sp, color = InkBlack) }
            }
            timed.isNotEmpty() -> {
                val current = timed.indexOfLast { it.first <= player.positionMs }.coerceAtLeast(0)
                val list = androidx.compose.foundation.lazy.rememberLazyListState()
                androidx.compose.runtime.LaunchedEffect(current) { list.animateScrollToItem((current - 2).coerceAtLeast(0)) }
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                    items(timed.size) { i ->
                        val on = i == current
                        val c by androidx.compose.animation.animateColorAsState(if (on) com.abhi.musicapp.ui.theme.Orangs else InkBlack.copy(alpha = if (i < current) 0.35f else 0.55f), label = "lyricLine")
                        Text(timed[i].second.ifBlank { "\u2022 \u2022 \u2022" }, fontSize = if (on) 24.sp else 21.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = c, lineHeight = 30.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { com.abhi.musicapp.playback.PlayerManager.seekTo(timed[i].first) }.padding(vertical = 2.dp))
                    }
                    item { Spacer(Modifier.height(160.dp)) }
                }
            }
            else -> Column(Modifier.weight(1f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text(text!!, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = InkBlack, lineHeight = 32.sp)
                Spacer(Modifier.height(40.dp))
            }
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

