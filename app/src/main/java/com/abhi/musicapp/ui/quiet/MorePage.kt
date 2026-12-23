package com.abhi.musicapp.ui.quiet

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.LibraryRepository
import com.abhi.musicapp.library.ListenLog
import com.abhi.musicapp.library.Mine
import com.abhi.musicapp.online.HomeServer
import com.abhi.musicapp.party.PartyGuest
import com.abhi.musicapp.party.PartyHost
import com.abhi.musicapp.playback.AudioOutput
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.playback.SleepState
import com.abhi.musicapp.playback.SleepTimer
import com.abhi.musicapp.playback.SoundMode
import com.abhi.musicapp.playback.SoundModes
import com.abhi.musicapp.ui.components.UpdatePill
import com.abhi.musicapp.ui.components.outputIcon
import com.abhi.musicapp.ui.components.soundModeIcon
import com.abhi.musicapp.ui.components.soundModeLabel
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.ThemeState
import com.abhi.musicapp.update.AppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Something the app can do besides playing. Found in More, and by typing its name (or what it is for) in Find. */
/** [group] is empty for one that has its place inside another page; typing its name still finds it. */
class Tool(val group: String, val name: String, val icon: Int, val state: String, private val also: String = "", val open: () -> Unit) {
    fun answers(q: String): Boolean { val w = q.lowercase(); return w.length > 1 && (name.lowercase().split(' ') + also.split(' ')).any { it.startsWith(w) } || w.length > 3 && name.lowercase().contains(w) }
}

/** Every tool with its state now. [go] opens a page of the app by its route; [sheet] one of the small sheets. */
@Composable
fun rememberTools(go: (String) -> Unit, sheet: (String) -> Unit): List<Tool> {
    val ctx = LocalContext.current; val v = Mine.version.intValue
    val host by PartyHost.state.collectAsState(); val guest by PartyGuest.state.collectAsState()
    val sleep by SleepTimer.state.collectAsState(); val now by SleepTimer.nowMs.collectAsState()
    val jobs by com.abhi.musicapp.download.DownloadCenter.jobs.collectAsState()
    val set by com.abhi.musicapp.playback.HeadphoneSound.now.collectAsState()
    val player by PlayerManager.state.collectAsState(); val mode by ThemeState.mode
    var week by remember { mutableStateOf("") }; var more by remember { mutableStateOf(listOf("", "", "", "")) }
    LaunchedEffect(v, Quiet.tab) {
        if (Quiet.tab != Mine.Tab.MORE) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val ms = ListenLog.stats(ListenLog.load(ctx), ListenLog.Range.WEEK).totalMs / 60_000
            week = if (ms == 0L) "" else if (ms >= 60) "${ms / 60} h ${ms % 60} m" else "$ms m"
            more = listOf("", if (HomeServer.login(ctx) != null) "connected" else "not set",
                com.abhi.musicapp.library.BinStore(ctx).entries().size.let { if (it == 0) "empty" else "$it" }, soundModeLabel(SoundModes.current(ctx)).lowercase())
        }
    }
    val party = if (host.live) "${host.listeners} ${if (host.listeners == 1) "phone" else "phones"}" else if (guest !is PartyGuest.State.Idle) "joined" else "off"
    val timer = (sleep as? SleepState.Counting)?.let { "${((it.endAtMs - now).coerceAtLeast(0) + 59_999) / 60_000} min" } ?: "off"
    return listOf(
        Tool("listen", "Party", R.drawable.hi_party, party, "group play together jam bluetooth friends") { go("groupplay") },
        Tool("listen", "Sleep timer", R.drawable.hi_sleep, timer, "stop timer night") { sheet("ends") },
        Tool("listen", "Sound", R.drawable.hi_equaliser, "", "equaliser equalizer bass treble eq volume silence normalise") { go("sound") },
        Tool("listen", "Headphones", R.drawable.hi_out_headphones, com.abhi.musicapp.playback.HeadphoneSound.word(set), "autoeq earbuds earphones airpods quality bass headset") { go("headphones") },
        Tool("listen", "Play on", outputIcon(AudioOutput.active(ctx)), "", "output speaker bluetooth device cast") { sheet("output") },
        Tool("listen", "Speed", R.drawable.hi_speed, if (player.speed == 1f) "normal" else "${player.speed}x", "tempo slow fast") { sheet("speed") },
        Tool("listen", "Read aloud", R.drawable.hi_read_doc, "", "read doc document pdf article voice book") { go("readdoc") },
        Tool("", "Reading voice", R.drawable.hi_sound, "", "api key gemini voice reader") { go("readnow") },
        Tool("keep", "Downloads", R.drawable.hi_download, com.abhi.musicapp.download.DownloadCenter.ring(jobs)?.let { "${it.left} to go" } ?: jobs.count { it.status == com.abhi.musicapp.download.DownloadJob.Status.DONE }.let { if (it == 0) "empty" else "$it done" }, "download spotify youtube offline save") { go(downloadsRoute()) },
        Tool("keep", "Bring your music", R.drawable.hi_folder_sync, "", "sync spotify youtube apple playlist liked import transfer library") { Quiet.bring = true },
        Tool("keep", "Backup", R.drawable.hi_backup, "", "restore export save") { go("backup") },
        Tool("keep", "Home server", R.drawable.hi_server, more[1], "navidrome subsonic own server") { go("server") },
        Tool("keep", "Bin", R.drawable.hi_delete, more[2], "removed deleted recycle trash") { go("recycle") },
        Tool("you", "Your listening", R.drawable.hi_chart, week, "stats recap history statistics") { go("listening") },
        Tool("you", "Make it yours", R.drawable.hi_edit, "", "theme accent colour color sources customise customize start grey quiet") { sheet("yours") },
        Tool("you", "Ring mode", R.drawable.hi_mode_ring, more[3], "silent vibrate disturb dnd") { sheet("ring") },
        Tool("you", "App settings", R.drawable.hi_settings, mode.name.lowercase(), "settings permissions updates about folders hide transitions crossfade automix") { go("settings") },
    )
}

@Composable
fun MorePage(tools: List<Tool>) {
    val ctx = LocalContext.current; val update by AppUpdater.state.collectAsState()
    LaunchedEffect(Unit) { AppUpdater.check(ctx) }
    LazyColumn(Modifier.fillMaxSize().testTag("more"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Title("More") }
        if (update !is AppUpdater.State.None) item { UpdateCard(Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp)) }
        val top = listOf("Party", "Headphones", "Sleep timer", "Downloads").mapNotNull { n -> tools.firstOrNull { it.name == n } }
        item { Spacer(Modifier.height(14.dp)); Pair2(*top.map { t -> @Composable { m: Modifier -> Tile(t.name, t.state, m, t.icon, tag = "tool_${t.name}", onClick = t.open) } }.toTypedArray()) }
        (tools - top.toSet()).filter { it.group.isNotEmpty() }.groupBy { it.group }.forEach { (g, l) -> item { Over(g) }; items(l.size) { i -> Line(l[i].name, l[i].state, l[i].icon, tag = "tool_${l[i].name}", onClick = l[i].open) } }
    }
}

/** Colours the accent can take. All light enough for the dark signs that stand on them. */
val Accents = listOf("Orange" to 0xFFFF6603, "Yellow" to 0xFFE9B824, "Green" to 0xFF6FBF73, "Blue" to 0xFF5AA9E6, "Violet" to 0xFFA79BFF, "Pink" to 0xFFFF7FA5)

/** How the app looks, where it opens, and which services it uses. */
@Composable
fun YoursSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current; Mine.version.intValue; val accent by ThemeState.accent; val mode by ThemeState.mode
    Sheet("Make it yours", null, onDismiss) {
        Over("theme"); Pick(ThemeState.Mode.entries.map { it to it.name.lowercase() }, mode) { ThemeState.setMode(ctx, it) }
        Over("the one colour")
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Accents.forEach { (name, argb) -> val c = Color(argb); val on = accent == c
                Box(Modifier.size(48.dp).clip(CircleShape).clickable { ThemeState.setAccent(ctx, c) }.semantics { contentDescription = name; selected = on }.padding(6.dp).border(2.dp, if (on) InkBlack else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(c)) }
        }
        Over("opens on"); Pick(Mine.Tab.entries.map { it to it.label }, Mine.start(ctx)) { Mine.setStart(ctx, it) }
        Over("the player shows"); Pick(Mine.Face.entries.map { it to it.label }, Mine.face(ctx)) { Mine.setFace(ctx, it) }
        Over("quiet"); SwitchLine("Grey covers", "Colour only on the song that is playing", Mine.grey(ctx)) { Mine.setGrey(ctx, it) }
        SwitchLine("Charts in Find", "Off: nothing is suggested, you search", Mine.charts(ctx)) { Mine.setCharts(ctx, it) }
        Over("where Find looks"); Mine.Source.entries.forEach { s -> SwitchLine(s.label, s.detail, Mine.uses(ctx, s)) { Mine.setUses(ctx, s, it) } }
    }
}

/** When the music should stop. */
@Composable
fun EndsSheet(onDismiss: () -> Unit, onOther: () -> Unit) {
    val s by com.abhi.musicapp.playback.Session.state.collectAsState(); val sleep by SleepTimer.state.collectAsState(); val now by SleepTimer.nowMs.collectAsState()
    val left = (sleep as? SleepState.Counting)?.let { it.endAtMs - now }
    fun choose(song: Boolean, minutes: Int?) { com.abhi.musicapp.playback.Session.stopAfterSong(song); if (minutes == null) SleepTimer.cancel() else SleepTimer.start(minutes * 60_000L); onDismiss() }
    Sheet("When should it stop?", "The app never adds songs by itself.", onDismiss) {
        Line("When the list ends", if (left == null && !s.lastSong) "chosen" else "") { choose(false, null) }
        Line("After this song", if (s.lastSong) "chosen" else "") { choose(true, null) }
        listOf(15, 30, 60).forEach { m -> Line("In $m minutes", (sleep as? SleepState.Counting)?.takeIf { it.totalMs == m * 60_000L }?.let { "${(left!! + 59_999) / 60_000} left" } ?: "") { choose(false, m) } }
        Line("Another time", if (left != null && (sleep as SleepState.Counting).totalMs !in listOf(15, 30, 60).map { it * 60_000L }) "${(left + 59_999) / 60_000} left" else "", onClick = onOther)
    }
}

/** The devices the sound can go to. */
@Composable
fun OutputSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current; var tick by remember { mutableIntStateOf(0) }
    val options = remember(tick) { AudioOutput.options(ctx) }; val active = remember(tick) { AudioOutput.active(ctx, options) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2_000); tick++ } }
    Sheet("Play on", if (options.isEmpty()) "Play a song first." else null, onDismiss) {
        options.forEach { o -> Line(o.label, if ((AudioOutput.selectedId ?: options.firstOrNull { it.kind == active }?.id) == o.id) "playing here" else "", outputIcon(o.kind)) { AudioOutput.select(o); tick++ } }
        Line("Connect another device", "", R.drawable.hi_out_bluetooth) { AudioOutput.openPicker(ctx); onDismiss() }
    }
}

@Composable
fun RingSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val now = remember { SoundModes.current(ctx) }
    Sheet("Ring mode", "For the whole phone", onDismiss) {
        SoundMode.entries.forEach { m -> Line(soundModeLabel(m), if (m == now) "chosen" else "", soundModeIcon(m)) { if (!SoundModes.set(ctx, m)) Quiet.note = "Allow Do Not Disturb access, then try again"; onDismiss() } }
    }
}
