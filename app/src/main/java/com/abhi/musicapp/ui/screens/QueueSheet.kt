package com.abhi.musicapp.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.MotionSpec
import com.abhi.musicapp.ui.components.ArtworkThumb
import com.abhi.musicapp.ui.components.NowPlayingGlyph
import com.abhi.musicapp.ui.components.ReorderColumn
import com.abhi.musicapp.ui.grain
import com.abhi.musicapp.ui.reducedMotion
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Raised
import com.abhi.musicapp.ui.theme.Scrim
import com.abhi.musicapp.ui.theme.SheetFill
import kotlinx.coroutines.launch

/** One queue entry: media id, title, artist. */
data class QueueEntry(val id: String, val title: String, val artist: String)

/** Figma Queue frame: the sheet's top edge sits at y 436 of the 844 frame, just under the dial. */
private const val SHEET_TOP_DP = 436f
/** Figma row: 72 tall with a 6 gap. */
private const val ROW_DP = 72f
private const val ROW_GAP_DP = 6f

/**
 * The player's Queue, opened in place over the player rather than as a new screen. Stays composed so it can
 * animate both ways; [visible] drives it.
 */
@Composable
fun QueueSheet(visible: Boolean, onClose: () -> Unit) {
    val snap by PlayerManager.queueState.collectAsState()
    val playing by PlayerManager.state.collectAsState()
    QueueSheetContent(
        items = snap.first.map { QueueEntry(it.first, it.second, it.third) }, current = snap.second,
        onMove = PlayerManager::moveQueueItem,
        onPlay = PlayerManager::playQueueIndex,
        onClose = onClose,
        visible = visible,
        isPlaying = playing.isPlaying,
        modes = PlayerManager.modes.collectAsState().value,
        onToggleShuffle = PlayerManager::toggleShuffle,
        onCycleRepeat = PlayerManager::cycleRepeat,
    )
}

/**
 * Figma "Queue" (36:11945): a rounded sheet with a grabber, a 26sp title and bordered 72dp rows. Each row reads
 * handle | divider | artwork | title | state, where state is a check for songs already played, the orange
 * playing mark for the current one and a chevron for what comes next.
 *
 * Motion: the sheet leads (260 ms in, 220 ms out); the first rows follow 20 ms apart once it is under way.
 * Dragging the header down follows the finger and closes past a quarter of the height or on a quick flick.
 */
@Composable
fun QueueSheetContent(
    items: List<QueueEntry>,
    current: Int,
    onMove: (Int, Int) -> Unit,
    onPlay: (Int) -> Unit,
    onClose: () -> Unit,
    visible: Boolean = true,
    isPlaying: Boolean = false,
    modes: PlayerManager.Modes = PlayerManager.Modes(),
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
) {
    val reduced = reducedMotion()
    val sheetT = remember { Animatable(if (visible && reduced) 1f else 0f) }
    val reveal = remember { List(MotionSpec.STAGGERED_ROWS) { Animatable(0f) } }
    var drag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible, reduced) {
        if (visible) {
            drag = 0f
            if (reduced) { sheetT.snapTo(1f); reveal.forEach { it.snapTo(1f) }; return@LaunchedEffect }
            reveal.forEach { it.snapTo(0f) }
            // Rows follow the sheet at once, 20 ms apart: the sheet leads, nothing waits.
            reveal.forEachIndexed { i, a ->
                launch {
                    kotlinx.coroutines.delay(i * MotionSpec.ROW_STAGGER_MS.toLong())
                    a.animateTo(1f, tween(180, easing = MotionSpec.EnterEasing))
                }
            }
            sheetT.animateTo(1f, tween(MotionSpec.SHEET_IN_MS, easing = MotionSpec.EnterEasing))
        } else {
            if (reduced) sheetT.snapTo(0f) else sheetT.animateTo(0f, tween(MotionSpec.SHEET_OUT_MS, easing = MotionSpec.ExitEasing))
        }
    }
    // Stays composed while hidden (parked below the screen), so opening never waits on building the list.
    val hidden = !visible && sheetT.value == 0f

    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = if (hidden) 0f else 1f }) {
        val density = LocalDensity.current
        val sheetHeight = (maxHeight - SHEET_TOP_DP.dp).coerceIn(300.dp, (maxHeight - 64.dp).coerceAtLeast(300.dp))
        val sheetPx = with(density) { sheetHeight.toPx() }
        val shown = sheetT.value
        val dragFrac = (drag / sheetPx).coerceIn(0f, 1f)
        // Scrim: fades with the sheet and lightens as it is dragged away.
        // No backdrop at all while closed, so the parked sheet never takes touches meant for the player.
        if (!hidden) Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = shown * (1f - dragFrac) }.background(Scrim)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = visible) { onClose() },
        )
        // Rows grow with the user's font size (up to 1.6x) so larger text is not clipped.
        val fs = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
        val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheetHeight)
                .graphicsLayer { translationY = (1f - shown) * sheetPx + drag }
                .clip(shape).background(SheetFill).grain(shape).border(1.dp, Hairline, shape)
                .clickable(enabled = false) {}
                .padding(horizontal = 16.dp)
                .testTag("queueSheet"),
        ) {
            // Header: grabber and title. The whole header is the drag-to-close handle.
            Column(
                Modifier.fillMaxWidth().draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { dy -> drag = (drag + dy).coerceAtLeast(0f) },
                    onDragStopped = { velocity ->
                        if (drag > sheetPx * 0.25f || velocity > 1400f) onClose()
                        else scope.launch { Animatable(drag).animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 500f)) { drag = value } }
                    },
                ),
            ) {
                Box(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.themed(com.abhi.musicapp.ui.theme.Palette.panel, com.abhi.musicapp.ui.theme.Palette.dimTick))
                    .semantics { contentDescription = "Drag down to close the queue" })
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Queue", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                    Spacer(Modifier.width(8.dp))
                    if (items.isNotEmpty()) Text("${items.size} songs", fontSize = 13.sp, color = GrayText, modifier = Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                    // Apple Music keeps shuffle and repeat in Up Next; here they sit in the Queue header.
                    ModeButton(com.abhi.musicapp.R.drawable.hi_shuffle, "Shuffle", modes.shuffle, onToggleShuffle)
                    Spacer(Modifier.width(8.dp))
                    ModeButton(if (modes.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) com.abhi.musicapp.R.drawable.hi_repeat_one else com.abhi.musicapp.R.drawable.hi_repeat,
                        when (modes.repeat) { androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat all"; androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat one"; else -> "Repeat off" },
                        modes.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF, onCycleRepeat)
                }
                Spacer(Modifier.height(14.dp))
            }
            if (items.isEmpty()) Text("Nothing is queued. Play a song or open a playlist first.", fontSize = 14.sp, color = GrayText)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                // Rows are only built for an open sheet: none while it is parked (that cost 2-3 s when a song opened the
                // player with a long queue), the first dozen during the slide-up, all of them once it has landed.
                val landed = sheetT.value >= 1f && visible
                val rows = when { hidden -> emptyList(); landed -> items; else -> items.take(12) }
                ReorderColumn(rows, rowHeight = ((ROW_DP + ROW_GAP_DP) * fs).dp, onMove = onMove) { e, i, handle, dragging ->
                    val r = reveal[i.coerceAtMost(reveal.size - 1)].value
                    QueueRow(e, i, current, isPlaying, if (modes.shuffle) null else handle, dragging, fs, onPlay,
                        Modifier.graphicsLayer { alpha = r; translationY = (1f - r) * 16.dp.toPx() })
                }
                Spacer(Modifier.height(12.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun QueueRow(
    e: QueueEntry, i: Int, current: Int, isPlaying: Boolean, handle: Modifier?, dragging: Boolean, fs: Float,
    onPlay: (Int) -> Unit, modifier: Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.fillMaxWidth().padding(bottom = ROW_GAP_DP.dp).height((ROW_DP * fs).dp)
            .graphicsLayer { if (dragging) { scaleX = 1.02f; scaleY = 1.02f; shadowElevation = 12.dp.toPx(); this.shape = shape; clip = true } }
            .clip(shape).background(Raised)
            .border(1.dp, if (dragging) Orangs else Hairline, shape)
            .clickable { onPlay(i) }
            .semantics(mergeDescendants = true) { contentDescription = e.title + (if (e.artist.isNotBlank()) ", " + e.artist else "") }
            .padding(start = 14.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // State first (played / playing / up next), then art and title; the drag handle sits at the right edge,
        // where a thumb reaches it when holding the phone in one hand.
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when {
                i == current -> NowPlayingGlyph(playing = isPlaying)
                i < current -> Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_check_circle), contentDescription = "Played", tint = GrayText, modifier = Modifier.size(22.dp))
                else -> Text("${i - current.coerceAtLeast(-1)}", fontSize = 12.sp, color = GrayText, fontFamily = com.abhi.musicapp.ui.theme.GeistMono)
            }
        }
        Spacer(Modifier.width(12.dp))
        ArtworkThumb(e.id.toLongOrNull(), size = 48.dp, corner = 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (i == current) Orangs else InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.artist.isNotBlank()) Text(e.artist, fontSize = 12.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        // In shuffle the rows are the shuffled play order, so there is nothing to drag (as in Apple Music's Up Next).
        if (handle != null) {
            Box(Modifier.width(1.dp).height(36.dp).background(Hairline))
            Box(Modifier.size(width = 48.dp, height = 56.dp).then(handle).testTag("qhandle_$i"), contentAlignment = Alignment.Center) {
                Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_drag), contentDescription = "Drag to reorder ${e.title}", tint = if (dragging) Orangs else GrayText, modifier = Modifier.size(22.dp))
            }
        } else Spacer(Modifier.width(14.dp))
    }
}

@Composable
private fun ModeButton(@androidx.annotation.DrawableRes icon: Int, label: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(if (on) com.abhi.musicapp.ui.theme.SelectedFill else com.abhi.musicapp.ui.theme.Raised).clickable(onClickLabel = label, onClick = onClick)
        .semantics { contentDescription = label }.testTag("mode_$label"), contentAlignment = Alignment.Center) {
        Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null, tint = if (on) com.abhi.musicapp.ui.theme.OnSelected else InkBlack, modifier = Modifier.size(20.dp))
    }
}
