package com.abhi.musicapp.ui.components

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Raised

/** The top of every inner page: back, then the name on its own line, in the same place as on the four main pages. Put in a column with [PageEdge] at its sides. */
@Composable
fun PageHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(48.dp).offset(x = (-14).dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.hi_back), "Back", tint = InkBlack, modifier = Modifier.size(22.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp).heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.9).sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
            end()
        }
    }
}
/** The left and right margin of every page. */
val PageEdge = 22.dp

@Composable
fun RoundButton(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(44.dp).clip(CircleShape).background(Raised).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), label, tint = InkBlack, modifier = Modifier.size(20.dp))
    }
}

/** The one orange button of a page ([primary]) or a neutral one beside it. */
@Composable
fun PageButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, icon: Int? = null) {
    val shape = RoundedCornerShape(12.dp)
    // Orange is kept for the one thing to do next; a button that can't be used yet is plain.
    Row(modifier.heightIn(min = 50.dp).clip(shape).background(if (!enabled) com.abhi.musicapp.ui.theme.Panel else if (primary) Orangs else Raised)
        .then(if (primary || !enabled) Modifier else Modifier.border(1.dp, Hairline, shape)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        val ink = if (!enabled) GrayText else if (primary) OnAccent else InkBlack
        if (icon != null) { Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A card holding a few settings rows. */
@Composable
fun PageCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape).padding(horizontal = 16.dp, vertical = 8.dp), content = content)
}

@Composable
fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack)
            Text(detail, fontSize = 13.sp, lineHeight = 18.sp, color = GrayText)
        }
        Spacer(Modifier.width(14.dp))
        CubeSwitch(on, { onChange(!on) })
    }
}

@Composable
fun LinkRow(title: String, detail: String, icon: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = InkBlack, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack)
            Text(detail, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(painterResource(R.drawable.hi_chevron_right), null, tint = GrayText)
    }
}

/** The mini player for pages that play music in place. */
@Composable
fun MiniPlayer(onOpenPlayer: () -> Unit, modifier: Modifier = Modifier) {
    val st by PlayerManager.state.collectAsState()
    if (!st.hasTrack) return
    Box(modifier) {
        NowPlayingBar(st.title, st.artist.ifBlank { "Unknown artist" }, com.abhi.musicapp.ui.screens.formatMs(st.positionMs).padStart(5, '0'), st.isPlaying,
            if (st.durationMs > 0) st.positionMs.toFloat() / st.durationMs else 0f, onOpenPlayer, { PlayerManager.togglePlayPause() }, onCancel = { PlayerManager.cancel() })
    }
}
