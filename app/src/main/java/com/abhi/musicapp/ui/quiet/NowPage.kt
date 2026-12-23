package com.abhi.musicapp.ui.quiet

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.abhi.musicapp.ui.components.ArtBackdrop
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.Mine

import com.abhi.musicapp.library.Song
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.online.OnlineTracks
import com.abhi.musicapp.online.SavedOnline
import com.abhi.musicapp.online.VideoQueue
import com.abhi.musicapp.online.YouTube
import com.abhi.musicapp.playback.AudioLevels
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.playback.Session
import com.abhi.musicapp.playback.SleepState
import com.abhi.musicapp.playback.SleepTimer
import com.abhi.musicapp.ui.components.ArtworkCache
import com.abhi.musicapp.ui.components.CentreDisc
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.components.TickDial
import com.abhi.musicapp.ui.components.musicBlob
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.reducedMotion
import com.abhi.musicapp.ui.screens.LyricsBody
import com.abhi.musicapp.ui.screens.QueueSheet
import com.abhi.musicapp.ui.screens.VideoControl
import com.abhi.musicapp.ui.screens.YouTubePlayer
import com.abhi.musicapp.ui.screens.formatMs
import com.abhi.musicapp.ui.screens.openWeb
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette
import com.abhi.musicapp.ui.theme.themed
import kotlinx.coroutines.launch

/** What is on the stage. */
enum class Face(val label: String) { PICTURE("Picture"), LYRICS("Lyrics"), DIAL("Dial") }

/** For renders and tests: what to show, and how far the stage has folded (0 to 1). */
class NowFixture(val songs: List<Song>, val index: Int = 0, val folded: Float = 0f, val face: Face = Face.PICTURE, val video: Boolean = false, val done: Boolean = false, val nothing: Boolean = false, val loading: Boolean = false, val line: String = "", val wave: FloatArray? = null)

/** Sizes in dp, and where each part is at [p] (0: open, 1: folded into one small card over the queue). Plain numbers, so they can be tested. */
internal class StageMath(val width: Float, val height: Float, val video: Boolean) {
    val head = 50f; val gap = 8f; val controls = 238f; val peek = 56f; val pad = 10f
    val art = (height - head - 2 * gap - controls - peek).coerceIn(if (video) VIDEO + 12f else 180f, 560f)
    private val end = if (video) VIDEO else 72f
    val small = end + 2 * pad
    val open = head + art + gap + controls
    val shut = gap + small
    val range = open - shut
    val cardWidth = width - 2 * gap
    fun top(p: Float) = mix(head, gap, p)
    fun bottom(p: Float) = open - range * p
    fun controlsHeight(p: Float) = controls * (1f - p)
    fun artHeight(p: Float) = bottom(p) - top(p) - (gap + controls) * (1f - p)
    /** left, top, width, height of the picture inside the card. [split]: 1 when a video makes room for lyrics under it. */
    fun picture(p: Float, split: Float = 0f): FloatArray = floatArrayOf(mix(0f, pad, p), mix(0f, pad, p), mix(cardWidth, end, p), mix(mix(art, VIDEO, split), end, p))
    companion object { /** YouTube's smallest allowed player side. */ const val VIDEO = 200f }
}
private fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p

/** Gives a part its place and size while laying out, so scrolling never rebuilds the page. Values in dp: left, top, width, height. */
private fun Modifier.at(rect: () -> FloatArray) = layout { m, _ ->
    val r = rect(); val w = r[2].dp.roundToPx().coerceAtLeast(0); val h = r[3].dp.roundToPx().coerceAtLeast(0)
    val c = m.measure(Constraints.fixed(w, h)); layout(w, h) { c.place(r[0].dp.roundToPx(), r[1].dp.roundToPx()) }
}

/** When the music will stop, in words. */
@Composable
private fun endsText(repeat: Boolean): String {
    val s by Session.state.collectAsState(); val sleep by SleepTimer.state.collectAsState(); val now by SleepTimer.nowMs.collectAsState()
    return when (val z = sleep) {
        is SleepState.Counting -> "stops in ${((z.endAtMs - now).coerceAtLeast(0) + 59_999) / 60_000} min"
        is SleepState.FinishingSong -> "stops after this song"; is SleepState.Exiting -> "stopping"
        SleepState.Off -> if (s.lastSong) "stops after this song" else if (repeat) "repeats" else "ends with the list"
    }
}

/**
 * The player, for every kind of song. A stage with up to three faces (picture, lyrics, dial), the name, a time line made of
 * the dial's ticks, three buttons, and the queue looking out from below. Scrolling up folds the stage into one small card
 * over the queue. Before anything plays it asks what to hear; after the last song it says so and is quiet.
 *
 * [active]: this page is the one being looked at. YouTube's player pauses when it isn't.
 */
@Composable
fun NowPage(active: Boolean, onMenu: (Song) -> Unit, onEnds: () -> Unit, onArtist: (String) -> Unit, onParty: () -> Unit, fixture: NowFixture? = null, /** Only the video, filling whatever room there is; a tap calls this. */ mini: (() -> Unit)? = null, hint: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current; val live = fixture == null
    val control = remember { VideoControl() }
    val ss by Session.state.collectAsState(); val vq by VideoQueue.state.collectAsState()
    val ps by PlayerManager.state.collectAsState(); val pq by PlayerManager.queueState.collectAsState(); val modes by PlayerManager.modes.collectAsState()
    val video = fixture?.video ?: ss.video
    val middle = remember(video, vq, pq) { if (video) vq.tracks.map { it.toSong() } else PlayerManager.songsInOrder().ifEmpty { pq.first.mapNotNull { (id, t, a) -> id.toLongOrNull()?.let { Song(it, t, a, 0L, android.net.Uri.EMPTY) } } } }
    val songs = fixture?.songs ?: remember(ss.before, middle, ss.after) { ss.before + middle + ss.after }
    val index = fixture?.index ?: (ss.before.size + if (video) vq.index else pq.second.coerceAtLeast(0))
    val song = songs.getOrNull(index)
    val playing = fixture != null || if (video) control.playing else ps.isPlaying
    val position = if (fixture != null) 78_000L else if (video) control.position else ps.positionMs
    val duration = if (fixture != null) 259_000L else if (video) control.duration.takeIf { it > 0 } ?: song?.durationMs ?: 0L else ps.durationMs
    val repeat = if (video) vq.repeat.ordinal else when (modes.repeat) { androidx.media3.common.Player.REPEAT_MODE_ALL -> 1; androidx.media3.common.Player.REPEAT_MODE_ONE -> 2; else -> 0 }
    val seek: (Long) -> Unit = { if (live) { if (video) control.seek(it) else PlayerManager.seekTo(it) } }

    if (live) {
        DisposableEffect(Unit) {
            Session.control = control
            onDispose { if (Session.state.value.video) VideoQueue.state.value.now?.let { Session.videoAt = it.id to control.position }; if (Session.control === control) Session.control = null }
        }
        LaunchedEffect(active) { if (!active) control.pause() }
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1_000); Session.videoTick(ctx, android.os.SystemClock.elapsedRealtime()) } }
    }
    if (fixture?.done ?: (ss.done && song != null)) { TheEndPage(fixture?.let { 42 * 60_000L } ?: ss.heardMs, songs.lastOrNull()); return }
    if (song == null || fixture?.nothing == true) { hint(); return }

    // YouTube: find the video, and look up the next one while this plays so it starts without a wait.
    var file by remember { mutableStateOf<String?>(null) }
    var begin by remember { mutableStateOf(0L to true) }
    var problem by remember { mutableStateOf<String?>(null) }
    var again by remember { mutableIntStateOf(0) }
    if (live && video) LaunchedEffect(vq.now?.id, again) {
        val t = vq.now ?: return@LaunchedEffect
        val left = Session.videoAt?.takeIf { it.first == t.id }?.second; Session.videoAt = null
        problem = null; file = null; control.position = left ?: 0L; control.duration = 0L
        begin = (left ?: 0L) to (left == null)
        try { file = YouTube.find(ctx, t) } catch (e: OnlineException) { problem = e.message; return@LaunchedEffect }
        vq.tracks.getOrNull(vq.index + 1)?.let { n -> runCatching { YouTube.find(ctx, n) } }
    }

    // From the tap to the first sound: the cover waits, with the ticks running round, until the picture is really there.
    var begun by remember(song.id) { mutableStateOf(false) }
    if (video && control.filled && file != null) LaunchedEffect(song.id) { begun = true }
    val loading = fixture?.loading ?: (video && !begun && problem == null && !control.bare && !control.waiting)
    val showVideo = Mine.video(ctx)
    // Lyrics come by themselves, and the line being sung stands on the picture.
    val lyricsOn = remember { com.abhi.musicapp.playback.SoundPrefs.onlineLyrics(ctx) }
    val length = if (video) control.duration else duration
    val words by produceState<com.abhi.musicapp.library.SongLyrics.Words?>(null, song.id, song.title, length > 0) {
        value = null; if (!live) return@produceState
        if (length <= 0) kotlinx.coroutines.delay(6_000) // the length tells one recording from another
        value = com.abhi.musicapp.library.SongLyrics.load(ctx, song.id, song.title, song.artist, length, lyricsOn)
    }
    val measured by produceState(com.abhi.musicapp.playback.Waveforms.peek(song.id), song.id) { value = com.abhi.musicapp.playback.Waveforms.peek(song.id); if (live && !video && value == null) value = com.abhi.musicapp.playback.Waveforms.load(ctx, song.id) }
    val wave = fixture?.wave ?: if (song.id < 0) remember(song.id) { com.abhi.musicapp.playback.Waveforms.drawn(song.id) } else measured

    val preview = LocalInspectionMode.current
    val hasArt by produceState(OnlineTracks.isOnline(song.id) || ArtworkCache.peek(song.id) != null, song.id) { if (!preview && live && !value) value = ArtworkCache.load(ctx, song.id) != null }
    Mine.version.intValue
    var chosen by remember { mutableStateOf<Face?>(null) } // what the user swiped to stays until the app closes
    val wanted = chosen ?: fixture?.face ?: when (Mine.face(ctx)) { Mine.Face.PICTURE -> Face.PICTURE; Mine.Face.LYRICS -> Face.LYRICS; Mine.Face.DIAL -> Face.DIAL; Mine.Face.AUTO -> if (hasArt) Face.PICTURE else Face.DIAL }
    val faces = if (video) listOf(Face.PICTURE, Face.LYRICS) else Face.entries
    val face = if (wanted in faces) wanted else Face.PICTURE
    fun turn(by: Int) { chosen = faces[(faces.indexOf(face) + by + faces.size) % faces.size] }
    var saved by remember(song.id, Mine.version.intValue) { mutableStateOf(live && SavedOnline.load(ctx).any { it.id == song.id }) }
    var order by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.bg)) {
        val m = remember(maxWidth, maxHeight, video) { StageMath(maxWidth.value, maxHeight.value, video) }
        val range = with(LocalDensity.current) { m.range.dp.toPx() }
        val list = rememberLazyListState(initialFirstVisibleItemScrollOffset = ((fixture?.folded ?: 0f) * range).toInt())
        val scope = rememberCoroutineScope()
        val p = remember(m, range) { { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / range).coerceIn(0f, 1f) } }
        val folded by remember(m, range) { derivedStateOf { p() > 0.5f } }
        // Never rests half way.
        LaunchedEffect(list.isScrollInProgress) {
            if (mini == null && !list.isScrollInProgress && list.firstVisibleItemIndex == 0 && (fixture == null || fixture.folded == 0f)) { val o = list.firstVisibleItemScrollOffset; if (o > 0 && o < range - 1) list.animateScrollBy(if (o > range * 0.4f) range - o else -o.toFloat(), spring(0.9f, 300f)) }
        }
        fun fold() = scope.launch { if (folded) list.animateScrollToItem(0) else list.animateScrollBy(range, spring(0.9f, 220f)) }

        if (mini == null) LazyColumn(Modifier.fillMaxSize().testTag("queue"), state = list, contentPadding = PaddingValues(bottom = (m.height - m.shut - 110 - songs.size * 64f).coerceAtLeast(8f).dp)) {
            item(key = "top") { Spacer(Modifier.height((m.open + m.gap).dp)) }
            item(key = "head") {
                Column {
                    Hair()
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = if (folded) "Show the player" else "Show the queue") { fold() }.padding(start = 22.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Queue", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkBlack); Spacer(Modifier.width(10.dp)); if (LocalDensity.current.fontScale < 1.2f) Mono("${index + 1}/${songs.size}", lines = 1); Spacer(Modifier.weight(1f))
                        if (fixture != null || Session.oneKind()) {
                            @Composable fun word(t: String, on: Boolean, state: String, f: () -> Unit) = Mono(t, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = f).semantics { stateDescription = state }.padding(horizontal = 9.dp, vertical = 14.dp), if (on) AccentText else GrayText, lines = 1)
                            val shuffled = if (video) vq.shuffled else modes.shuffle
                            word("shuffle", shuffled, if (shuffled) "On" else "Off") { if (video) VideoQueue.toggleShuffle() else PlayerManager.toggleShuffle() }
                            word(if (repeat == 2) "repeat 1" else "repeat", repeat > 0, listOf("Off", "The list", "This song")[repeat]) { if (video) VideoQueue.cycleRepeat() else PlayerManager.cycleRepeat() }
                            if (!video && !shuffled && songs.size > 1) word("order", false, "") { order = true }
                        }
                    }
                }
            }
            items(songs.size) { i -> SongLine(songs[i], i == index, tag = "queue_$i", onMore = { onMenu(songs[i]) }) { if (live) Session.go(i) } }
            item(key = "end") { TheEnd(if (repeat > 0) "then again from the top" else "the music stops here") }
        }
        // Behind the player: a breath of the cover's own colours, gone by the time the name begins.
        if (mini == null) Box(Modifier.at { floatArrayOf(0f, 0f, m.width, m.bottom(p())) }.background(Palette.bg)) {
            ArtBackdrop(song.id, Palette.bg, Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f * (1f - p()) })
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Palette.bg.copy(alpha = 0.35f), 1f to Palette.bg)))
        }
        val drag = Modifier.scrollable(list, Orientation.Vertical, reverseDirection = true)

        if (!folded && mini == null) Row(Modifier.fillMaxWidth().height(m.head.dp).graphicsLayer { alpha = (1f - p() * 4f).coerceIn(0f, 1f) }.padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(R.drawable.hi_back, "Back") { Quiet.back() }; Spacer(Modifier.width(2.dp))
            val party by com.abhi.musicapp.party.PartyHost.state.collectAsState()
            if (party.live) Mono("party, ${party.listeners} ${if (party.listeners == 1) "phone" else "phones"}", Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onParty).padding(vertical = 12.dp), AccentText)
            else if (LocalDensity.current.fontScale < 1.2f) Mono("from ${sourceWord(song.id)}")
            Spacer(Modifier.weight(1f))
            if (live) DownloadButton(onlyBusy = true, onClick = LocalOpenDownloads.current)
            Mono(if (fixture != null) "ends with the list" else endsText(repeat > 0), Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Choose when to stop", onClick = onEnds).testTag("ends").heightIn(min = 44.dp).wrapContentHeight().padding(horizontal = 10.dp), lines = 1)
        }

        // The stage.
        var slid by remember { mutableFloatStateOf(0f) }
        val swipe = Modifier.pointerInput(faces, face) { detectHorizontalDragGestures(onDragStart = { slid = 0f }, onDragEnd = { if (kotlin.math.abs(slid) > 48.dp.toPx()) turn(if (slid < 0) 1 else -1) }) { c, d -> c.consume(); slid += d } }
        Box((if (mini != null) Modifier.fillMaxSize() else Modifier.at { floatArrayOf(m.gap, m.top(p()), m.cardWidth, m.artHeight(p())) }.clip(RoundedCornerShape(30.dp))).background(Palette.panel)
            .then(if (mini != null) Modifier else drag).then(if (mini != null) Modifier else if (folded) Modifier.clickable(onClickLabel = "Show the player") { fold() } else swipe).testTag("stage")) {
            val picture = if (mini != null) Modifier.fillMaxSize() else Modifier.at { m.picture(p()) }.graphicsLayer { shape = RoundedCornerShape(mix(30f, 20f, p()).dp); clip = true }
            if (video) VideoStage(song, file, begin, problem, showVideo || mini != null, loading, mini != null, control, live, picture.testTag("youtubePlayer"), onTap = { if (mini != null) mini() else if (folded) fold() else control.toggle() }, tapModifier = if (mini != null) Modifier else drag.then(if (folded) Modifier else swipe),
                onProblem = { problem = it }, onRetry = { again++ })
            else {
                BigArt(song.id, picture.graphicsLayer { alpha = if (face == Face.PICTURE) 1f else (p() * 3f).coerceIn(0f, 1f) })
                if (face == Face.DIAL) Box(Modifier.at { floatArrayOf(0f, 0f, m.cardWidth, m.art) }.graphicsLayer { alpha = (1f - p() * 3f).coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
                    DialFace(playing, live, minOf(m.art, m.cardWidth) * 0.86f)
                }
            }
            if (face == Face.LYRICS && !folded && mini == null) Box(Modifier.at { floatArrayOf(0f, 0f, m.cardWidth, m.art) }.graphicsLayer { alpha = (1f - p() * 3f).coerceIn(0f, 1f) }) {
                // The words stand over the whole picture: a video goes on, dimmed, behind them; a cover becomes its own soft colours.
                if (!video) ArtBackdrop(song.id, Color(0xFF30302E), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (video) 0.72f else 0.5f)))
                androidx.compose.runtime.CompositionLocalProvider(com.abhi.musicapp.ui.theme.LocalPalette provides com.abhi.musicapp.ui.theme.InkDark) { Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 22.dp)) {
                if (live) LyricsBody(song.id, song.title, song.artist, length, position = { position }, onSeek = seek, heading = false)
                else listOf("The line before", "The line being sung is bright", "The next one waits").forEachIndexed { i, l -> Text(l, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, color = if (i == 1) AccentText else InkBlack.copy(alpha = 0.5f), modifier = Modifier.padding(8.dp)) }
                } }
            }
            if (face == Face.PICTURE && !folded && mini == null) {
                val sung = fixture?.line ?: com.abhi.musicapp.library.SongLyrics.line(words, position)
                if (!loading && !control.bare) SungLine(sung, Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = (1f - p() * 4f).coerceIn(0f, 1f) }) { chosen = Face.LYRICS }
            }
            // The small card's words and buttons, in the space the picture has left.
            if (folded && mini == null) Box(Modifier.at { val l = if (video) 222f else 94f; floatArrayOf(l, m.pad, m.cardWidth - l - m.pad, m.small - 2 * m.pad) }.graphicsLayer { alpha = ((p() - 0.6f) * 2.5f).coerceIn(0f, 1f) }, contentAlignment = Alignment.CenterStart) {
                @Composable fun words() { Text(neat(song.title), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = if (video) 3 else 1, overflow = TextOverflow.Ellipsis); Text(song.artist, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                @Composable fun buttons() { PlayButton(playing, 46) { if (live) Session.toggle() }; GlyphButton(R.drawable.hi_next, "Next") { if (live) Session.next() } }
                if (video) Column(Modifier.fillMaxSize().padding(vertical = 4.dp)) { words(); Spacer(Modifier.weight(1f)); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { buttons() } }
                else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Column(Modifier.weight(1f)) { words() }; buttons() }
            }
        }

        // Name, time and buttons.
        if (!folded && mini == null) Box(Modifier.at { val q = p(); floatArrayOf(0f, m.top(q) + m.artHeight(q) + m.gap * (1f - q), m.width, m.controlsHeight(q)) }.graphicsLayer { clip = true }.then(drag).testTag("controls"), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.requiredHeight(m.controls.dp).fillMaxWidth().graphicsLayer { alpha = (1f - p() * 2.4f).coerceIn(0f, 1f) }) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(neat(song.title), fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist.ifBlank { "Unknown artist" }, fontSize = 15.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = song.artist.isNotBlank(), onClickLabel = "Open the artist") { onArtist(song.artist) })
                    }
                    val beat by animateFloatAsState(if (saved) 1f else 0.92f, spring(0.35f, 500f), label = "heart")
                    if (OnlineTracks.isOnline(song.id)) GlyphButton(if (saved) R.drawable.hi_heart_filled else R.drawable.hi_heart, if (saved) "Liked" else "Like", Modifier.testTag("like").graphicsLayer { scaleX = beat; scaleY = beat }, tint = if (saved) Orangs else InkBlack) { OnlineTracks.get(song.id)?.let { saved = SavedOnline.toggle(ctx, it) } }
                    OnlineTracks.get(song.id)?.let { KeepButton(it, live) }
                    GlyphButton(R.drawable.hi_more, "More") { onMenu(song) }
                }
                Spacer(Modifier.weight(1f))
                WaveLine(position, duration, wave, loading, seek, Modifier.padding(horizontal = 22.dp))
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().padding(bottom = 13.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    val reading = face == Face.LYRICS
                    GlyphButton(R.drawable.hi_lyrics, "Lyrics", Modifier.semantics { stateDescription = if (reading) "Shown" else "Hidden" }.testTag("lyricsButton"), tint = if (reading) AccentText else InkBlack) { chosen = if (reading) (if (video || hasArt) Face.PICTURE else Face.DIAL) else Face.LYRICS }
                    GlyphButton(R.drawable.hi_previous, "Previous", Modifier.size(56.dp)) { if (live) Session.previous() }
                    PlayButton(playing, 66, loading) { if (live) Session.toggle() }
                    GlyphButton(R.drawable.hi_next, "Next", Modifier.size(56.dp)) { if (live) Session.next() }
                    if (video) GlyphButton(if (showVideo) R.drawable.hi_video else R.drawable.hi_video_off, "Video", Modifier.semantics { stateDescription = if (showVideo) "On" else "Off" }.testTag("videoSwitch")) { chosen = Face.PICTURE; Mine.setVideo(ctx, !showVideo); Quiet.note = if (showVideo) "Video off" else "Video on" }
                    else { val dial = face == Face.DIAL; GlyphButton(R.drawable.hi_sound, "Beats", Modifier.semantics { stateDescription = if (dial) "Shown" else "Hidden" }.testTag("beatsButton"), tint = if (dial) AccentText else InkBlack) { chosen = if (dial) Face.PICTURE else Face.DIAL } }
                }
            }
        }
        if (order) QueueSheet(true) { order = false }
    }
}

@Composable
private fun PlayButton(playing: Boolean, size: Int, loading: Boolean = false, onClick: () -> Unit) = Box(Modifier.requiredSize(size.dp), contentAlignment = Alignment.Center) {
    if (loading) TickSpinner((size + 22).dp, Modifier.requiredSize((size + 22).dp), ticks = 48, length = 0.1f)
    Box(Modifier.requiredSize(size.dp).pressScale().clip(CircleShape).background(Orangs).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(painterResource(if (playing) R.drawable.hi_pause else R.drawable.hi_play), if (playing) "Pause" else "Play", tint = OnAccent, modifier = Modifier.size((size * 0.38f).dp)) }
}

/**
 * YouTube's player filling its place, and the song's cover in front of it until the picture is ready: while the video is found
 * and loaded, for the seconds YouTube shows its own title and buttons, while it is paused, and all along when the user turned
 * the video off. Ads and YouTube's messages are never covered.
 */
@Composable
private fun VideoStage(song: Song, file: String?, begin: Pair<Long, Boolean>, problem: String?, show: Boolean, loading: Boolean, small: Boolean, control: VideoControl, live: Boolean, modifier: Modifier, tapModifier: Modifier, onTap: () -> Unit, onProblem: (String) -> Unit, onRetry: () -> Unit) {
    val ctx = LocalContext.current; val still = reducedMotion()
    Box(modifier, contentAlignment = Alignment.Center) {
        if (live) YouTubePlayer(file, begin.first, begin.second, control, onEnded = { Session.videoEnded() }, onError = { code -> onProblem(if (code == 101 || code == 150) "This one only plays in YouTube." else "YouTube couldn't play this here.") }, modifier = Modifier.fillMaxSize())
        var clean by remember(song.id) { mutableStateOf(false) }
        LaunchedEffect(song.id, control.filled, control.playing) { clean = false; if (control.filled && control.playing) { kotlinx.coroutines.delay(3_200); clean = true } }
        val covered = !live || problem != null || !control.bare && !(show && clean && !loading)
        val cover by animateFloatAsState(if (covered) 1f else 0f, tween(if (still) 0 else if (covered) 200 else 800, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "cover")
        val near by animateFloatAsState(if (loading && !still) 1.08f else if (covered) 1f else 1.05f, tween(if (loading) 6_000 else 800), label = "near")
        if (cover > 0.01f) BigArt(song.id, Modifier.fillMaxSize().graphicsLayer { alpha = cover; scaleX = near; scaleY = near })
        val wait by animateFloatAsState(if (loading) 1f else 0f, tween(300), label = "wait")
        if (wait > 0.01f) Column(Modifier.fillMaxSize().graphicsLayer { alpha = wait }.background(Color.Black.copy(alpha = 0.45f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            TickSpinner(if (small) 34.dp else 72.dp, dim = Color(0x55FAF9F5), ticks = if (small) 18 else 32)
            if (!small) Spacer(Modifier.height(16.dp))
            if (!small) Mono(if (live && file == null) "finding the song\u2026" else if (show) "loading the video\u2026" else "loading the song\u2026", Modifier.testTag("loadingWord"), Color(0xFFFAF9F5))
        }
        // Touches are the app's, except while YouTube shows something of its own.
        if (problem == null && !control.bare) Box(Modifier.fillMaxSize().then(tapModifier).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Pause or play", onClick = onTap))
        if (problem != null && !small) Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(problem, color = Color(0xFFFAF9F5), fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center); Spacer(Modifier.height(12.dp))
            PageButton(if (file != null) "Open YouTube" else "Try again", { if (file != null) openWeb(ctx, YouTube.watch(file)) else onRetry() })
        }
    }
}

/** Download, for a song whose artist or licence allows keeping it ([OnlineTrack.downloadUrl]); then how far it is, then a tick. */
@Composable
private fun KeepButton(t: com.abhi.musicapp.online.OnlineTrack, live: Boolean) {
    val ctx = LocalContext.current; val id = remember(t.id) { com.abhi.musicapp.download.DirectEngine.entry(t)?.id } ?: return
    val jobs by com.abhi.musicapp.download.DownloadCenter.jobs.collectAsState(); val job = jobs.firstOrNull { it.trackId == id }
    var from by remember { mutableStateOf<Offset?>(null) }; val songs by Library.songs.collectAsState(); val here = remember(id, songs, job?.status) { com.abhi.musicapp.download.DirectEngine.entry(t)?.let { Library.onPhone(it) } != null }; val busy = job != null && (job.status.name == "PENDING" || job.status.name == "DOWNLOADING"); val done = !busy && here
    val part by animateFloatAsState(if (busy) job!!.progress.coerceAtLeast(0.04f) else 0f, label = "keep"); val lit = Orangs; val dim = Palette.dimTick
    Box(Modifier.onGloballyPositioned { from = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }, contentAlignment = Alignment.Center) {
        if (busy) Canvas(Modifier.size(34.dp)) { val w = 2.5f.dp.toPx(); val b = androidx.compose.ui.geometry.Size(size.width - w, size.height - w); val o = Offset(w / 2, w / 2); val line = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = StrokeCap.Round)
            drawArc(dim, 0f, 360f, false, o, b, style = line); drawArc(lit, -90f, 360f * part, false, o, b, style = line) }
        GlyphButton(if (done) R.drawable.hi_tick else R.drawable.hi_download, if (done) "On this phone" else if (busy) "Downloading" else "Download", Modifier.testTag("keep"), tint = if (done) Orangs else InkBlack) {
            if (live && !busy && !done && com.abhi.musicapp.download.DownloadCenter.saveOnline(ctx, t)) Flight.throwIn(t.artUrl, t.title, from) }
    }
}

/** The line being sung, low on the picture. A tap opens all the words. */
@Composable
private fun SungLine(text: String, modifier: Modifier, onOpen: () -> Unit) {
    val there by animateFloatAsState(if (text.isBlank()) 0f else 1f, tween(260), label = "sung")
    if (there < 0.01f) return
    Box(modifier.fillMaxWidth().graphicsLayer { alpha = there }.background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)))).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Show the lyrics", onClick = onOpen)
        .testTag("sung").padding(start = 20.dp, end = 20.dp, top = 44.dp, bottom = 18.dp)) {
        androidx.compose.animation.Crossfade(text, animationSpec = tween(220), label = "line") { t -> Text(t, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFAF9F5), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** The cover, filling its space: a quick small one first, then the sharp one. The app's own mark when there is none. */
@Composable
internal fun BigArt(id: Long, modifier: Modifier) {
    val ctx = LocalContext.current; val preview = LocalInspectionMode.current
    val art by produceState(ArtworkCache.peekLarge(id) ?: ArtworkCache.peek(id)?.image, id) {
        if (preview) return@produceState
        value = ArtworkCache.peekLarge(id) ?: ArtworkCache.load(ctx, id)?.image
        ArtworkCache.loadLarge(ctx, id)?.let { value = it }
    }
    Box(modifier.background(themed(Palette.dimTick, Palette.raised)), contentAlignment = Alignment.Center) {
        val a = art
        if (a != null) Image(a, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(painterResource(musicBlob(id)), null, tint = GrayText, modifier = Modifier.fillMaxSize(0.62f))
    }
}

/** The app's first player, now only to look at: a ring of ticks that rise and light up with the music, and the clay in its middle that moves on the beat. */
@Composable
private fun DialFace(playing: Boolean, live: Boolean, size: Float) {
    val still = reducedMotion(); val react = live && playing && !still
    val frame = remember { mutableLongStateOf(0L) }; val levels = remember { FloatArray(com.abhi.musicapp.playback.LEVEL_BANDS) }; val beat = remember { FloatArray(1) }
    DisposableEffect(react) { AudioLevels.setEnabled(react); onDispose { AudioLevels.setEnabled(false) } }
    LaunchedEffect(react) {
        if (!react) { if (live) repeat(90) { withFrameNanos { }; for (i in levels.indices) levels[i] *= 0.86f; beat[0] *= 0.86f; frame.longValue++ }; return@LaunchedEffect }
        while (true) { withFrameNanos { }; val t = AudioLevels.bands
            for (i in levels.indices) levels[i] = if (t[i] > levels[i]) levels[i] + (t[i] - levels[i]) * 0.6f else levels[i] * 0.88f
            beat[0] = if (AudioLevels.beat > beat[0]) AudioLevels.beat else beat[0] * 0.85f; frame.longValue++ }
    }
    val lit = Orangs; val dim = Palette.dimTick
    Box(Modifier.size(size.dp).testTag("dial").semantics { contentDescription = "Moves with the music" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue
            val r = this.size.minDimension / 2; val n = 96; val swell = 1f + 0.03f * beat[0]
            for (i in 0 until n) { // low notes at the top, high ones at the bottom, the same on both sides
                val pos = 1f - kotlin.math.abs(2f * i / n - 1f); val x = pos * (levels.size - 1); val k = x.toInt().coerceAtMost(levels.size - 2)
                val v = if (live) (levels[k] + (levels[k + 1] - levels[k]) * (x - k)).coerceIn(0f, 1f) else 0.5f + 0.5f * kotlin.math.sin(i * 0.7f) * pos
                val a = Math.toRadians(360.0 * i / n - 90); val d = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat()); val from = r * 0.74f * swell
                drawLine(androidx.compose.ui.graphics.lerp(dim, lit, (v * 1.5f).coerceAtMost(1f)), center + d * from, center + d * (from + r * (0.05f + 0.2f * v)), 2.4f.dp.toPx(), StrokeCap.Round)
            }
        }
        val lv: (() -> FloatArray?)? = if (live && !still) ({ frame.longValue; levels }) else null; val k = size / 301f
        CentreDisc(true, {}, {}, "", "", GeistMono, lv, if (live && !still) frame else null, { beat[0] }, still, playing, Modifier.size(164.dp).graphicsLayer { scaleX = k; scaleY = k }, touch = false)
    }
}

/** Time as the song's own shape: tall where it is loud. Touch it anywhere or slide along it; the song moves when the finger lifts. */
@Composable
private fun WaveLine(position: Long, duration: Long, wave: FloatArray?, waiting: Boolean, onSeek: (Long) -> Unit, modifier: Modifier) {
    var held by remember { mutableFloatStateOf(-1f) }
    val seek by rememberUpdatedState(onSeek); val length by rememberUpdatedState(duration)
    val at = if (held >= 0f) held else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = if (held >= 0f) (held * duration).toLong() else position
    val lit = Orangs; val dim = GrayText.copy(alpha = 0.5f)
    val grown by animateFloatAsState(if (wave == null || waiting) 0f else 1f, if (reducedMotion()) tween(0) else spring(0.72f, 160f), label = "wave")
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(44.dp).testTag("timeLine")
            .semantics { contentDescription = "Song position"; stateDescription = formatMs(shown); progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f); setProgress { v -> seek((v * length).toLong()); true } }
            // Only taps and sideways drags are its own: an upward swipe that starts here still folds the stage.
            .pointerInput(Unit) { detectTapGestures { if (length > 0) seek(((it.x / size.width).coerceIn(0f, 1f) * length).toLong()) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragStart = { if (length > 0) held = (it.x / size.width).coerceIn(0f, 1f) }, onDragCancel = { held = -1f },
                    onDragEnd = { if (held >= 0f) seek((held * length).toLong()); held = -1f }) { c, _ -> c.consume(); if (length > 0) held = (c.position.x / size.width).coerceIn(0f, 1f) }
            }) {
            val w = 1.7f.dp.toPx(); val step = 3.dp.toPx(); val n = (size.width / step).toInt().coerceAtLeast(1); val head = at * n; val mid = size.height / 2
            for (i in 0 until n) {
                var v = 0f; if (wave != null) { val a = i * wave.size / n; val b = maxOf(a + 1, (i + 1) * wave.size / n); for (k in a until minOf(b, wave.size)) v = maxOf(v, wave[k]) }
                val h = w + (size.height - w) * v * grown; val x = (i + 0.5f) * step
                drawLine(androidx.compose.ui.graphics.lerp(dim, lit, (head - i).coerceIn(0f, 1f)), Offset(x, mid - h / 2 + w / 2), Offset(x, mid + h / 2 - w / 2), w, StrokeCap.Round)
            }
            // While a finger slides along it, a line shows where the song will go on.
            if (held >= 0f) drawLine(lit, Offset(held * size.width, 0f), Offset(held * size.width, size.height), 2.5f.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Mono(formatMs(shown), color = InkBlack); Mono(if (duration > 0) formatMs(duration) else "--:--") }
    }
}

/** The list is over. The app says so, and offers nothing it wasn't asked for. */
@Composable
private fun TheEndPage(heardMs: Long, last: Song?) {
    val ctx = LocalContext.current
    val minutes = heardMs / 60_000
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).testTag("theEnd")) {
        Spacer(Modifier.height(96.dp))
        Text("That's the end of your list.", fontSize = 32.sp, lineHeight = 37.sp, letterSpacing = (-0.8).sp, fontWeight = FontWeight.Bold, color = InkBlack)
        if (minutes > 0) { Spacer(Modifier.height(14.dp)); Text("You listened for ${if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else if (minutes == 1L) "a minute" else "$minutes minutes"}.", fontSize = 17.sp, color = GrayText) }
        Spacer(Modifier.height(30.dp))
        PageButton("Play it again", { Session.again() }, Modifier.fillMaxWidth(), primary = true)
        Spacer(Modifier.height(10.dp))
        PageButton("Find something else", { Quiet.go(Mine.Tab.FIND) }, Modifier.fillMaxWidth())
        if (last != null && com.abhi.musicapp.ui.HomeMode.online(ctx) && Mine.uses(ctx, Mine.Source.YOUTUBE)) { Spacer(Modifier.height(10.dp)); PageButton("25 like the last song", { Quiet.open(Place.Like(last)) }, Modifier.fillMaxWidth()) }
    }
}
