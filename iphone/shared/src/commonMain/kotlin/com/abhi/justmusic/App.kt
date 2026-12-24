package com.abhi.justmusic

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.justmusic.res.Res
import com.abhi.justmusic.res.hi_pause
import com.abhi.justmusic.res.hi_play
import com.abhi.justmusic.res.hi_shuffle
import com.abhi.justmusic.res.hi_folder
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** What the phone gives the app. [songs] is asked again whenever [visit] changes, that is when the app comes to the front. */
class Phone(val session: Session, val still: Boolean = false, /** "thursday evening" */ val today: () -> String, val songs: suspend () -> List<Song>, val wave: suspend (Song) -> FloatArray? = { null })

@Composable
fun App(phone: Phone, visit: Int = 0, dark: Boolean? = null) {
    val body = @Composable {
        val now by phone.session.state.collectAsState(); var songs by remember { mutableStateOf<List<Song>>(emptyList()) }; var open by remember { mutableStateOf(false) }
        LaunchedEffect(visit) { songs = phone.songs() }
        val play = { list: List<Song>, at: Int -> phone.session.play(list, at); open = true }
        val up by animateFloatAsState(if (open && now.song != null) 1f else 0f, tween(if (LocalStill.current) 0 else 260, easing = FastOutSlowInEasing), label = "player")
        Box(Modifier.fillMaxSize().background(Palette.bg)) {
            Column(Modifier.fillMaxSize()) {
                Home(songs, now.song?.id, phone.today, play, Modifier.weight(1f))
                if (now.song != null) Strip(now, { open = true }) { phone.session.toggle() }
            }
            if (up > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.3f + 0.7f * up; translationY = (1f - up) * 56.dp.toPx() }.background(Palette.bg).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                Player(phone, now) { open = false }
            }
        }
    }
    if (dark == null) MusicTheme(still = phone.still, content = body) else MusicTheme(dark, phone.still, body)
}

@Composable
private fun Home(songs: List<Song>, current: Long?, today: () -> String, play: (List<Song>, Int) -> Unit, modifier: Modifier) {
    val own = songs.count { it.id >= 0 }
    LazyColumn(modifier.fillMaxWidth().testTag("home").windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Mono(remember(songs) { today() }, Modifier.padding(start = 22.dp, top = 26.dp, bottom = 10.dp)) }
        item { Text("What do you want to hear?", fontSize = 34.sp, lineHeight = 39.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.padding(start = 22.dp, end = 48.dp, bottom = 18.dp).semantics { heading() }) }
        if (songs.isNotEmpty()) {
            item { MixTile(songs) { play(songs, 0) } }
            item {
                Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("Shuffle all", count(songs.size), Res.drawable.hi_shuffle, Modifier.weight(1f)) { play(songs.shuffled(), 0) }
                    Tile("Your files", if (own == 0) "add in Files" else count(own), Res.drawable.hi_folder, Modifier.weight(1f), enabled = own > 0) { play(songs.filter { it.id >= 0 }, 0) }
                }
            }
            item { Over("Pick one") }
            item { LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { itemsIndexed(songs, key = { _, s -> s.id }) { i, s -> CoverCard(s) { play(songs, i) } } } }
            item { Over("All songs") }
            itemsIndexed(songs, key = { _, s -> s.id }) { i, s -> SongLine(s, s.id == current) { play(songs, i) } }
        }
    }
}

@Composable
private fun MixTile(songs: List<Song>, onPlay: () -> Unit) {
    Box(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(172.dp).pressScale(0.98f).clip(RoundedCornerShape(26.dp)).background(Palette.raised).clickable(onClickLabel = "Play", onClick = onPlay).testTag("mix")) {
        Backdrop(songs.first(), Palette.raised, Modifier.matchParentSize()); Box(Modifier.matchParentSize().background(Palette.raised.copy(alpha = 0.66f)))
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).size(132.dp, 120.dp)) {
            songs.take(3).reversed().forEachIndexed { k, s -> val i = minOf(songs.size, 3) - 1 - k
                Thumb(s, (92 - 8 * i).dp, 16.dp, Modifier.align(Alignment.CenterStart).offset(x = (i * 26).dp).rotate(-7f + 8f * i).border(2.dp, Palette.raised, RoundedCornerShape(16.dp))) }
        }
        Column(Modifier.matchParentSize().padding(18.dp)) {
            Text("Your mix", fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Mono(count(songs.size), Modifier.padding(top = 2.dp), color = InkBlack.copy(alpha = 0.7f), size = 12)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Orangs), contentAlignment = Alignment.Center) { Icon(painterResource(Res.drawable.hi_play), null, tint = OnAccent, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun Tile(name: String, fact: String, icon: DrawableResource, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(modifier.heightIn(min = 116.dp).pressScale(if (enabled) 0.94f else 1f).clip(RoundedCornerShape(20.dp)).background(Palette.panel).clickable(enabled, onClick = onClick).testTag("tile_$name").padding(14.dp)) {
        Icon(painterResource(icon), null, tint = InkBlack, modifier = Modifier.size(24.dp)); Spacer(Modifier.height(24.dp))
        Text(name, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = InkBlack); Mono(fact, size = 12)
    }
}

@Composable
private fun CoverCard(song: Song, onClick: () -> Unit) = Column(Modifier.width(116.dp).pressScale().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).testTag("card_${song.id}")) {
    Thumb(song, 116.dp, 16.dp)
    Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    Text(song.artist, fontSize = 12.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SongLine(song: Song, playing: Boolean, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("song_${song.id}").semantics { selected = playing }.heightIn(min = 64.dp).padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Thumb(song, 48.dp, 12.dp); Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
        Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (playing) AccentText else InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist.ifBlank { "Unknown artist" }, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** What is playing, under Home. */
@Composable
private fun Strip(now: Playing, onOpen: () -> Unit, onToggle: () -> Unit) {
    val song = now.song ?: return; val part = if (now.durationMs > 0) (now.positionMs.toFloat() / now.durationMs).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().background(Palette.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.hairline)); Box(Modifier.fillMaxWidth(part).height(2.dp).background(Orangs))
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open the player", onClick = onOpen).testTag("strip").navigationBarsPadding().height(66.dp).padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(song, 44.dp, 12.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist.ifBlank { "Unknown artist" }, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Mono(clock(now.positionMs), color = InkBlack, size = 14); Spacer(Modifier.width(4.dp))
            GlyphButton(if (now.on) Res.drawable.hi_pause else Res.drawable.hi_play, if (now.on) "Pause" else "Play", onClick = onToggle)
        }
    }
}

private fun count(n: Int) = if (n == 1) "1 song" else "$n songs"
