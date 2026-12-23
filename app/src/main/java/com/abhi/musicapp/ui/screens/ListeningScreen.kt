package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.ListenLog
import com.abhi.musicapp.ui.ShareCards
import com.abhi.musicapp.ui.components.ArtworkThumb
import com.abhi.musicapp.ui.components.FilterChip
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.components.PageCard
import com.abhi.musicapp.ui.components.PageHeader
import com.abhi.musicapp.ui.formatUsage
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs

/** Your listening: time, plays, top songs and artists for a week, month, year or all time, and a picture of it to share. */
@Composable
fun ListeningScreen(onBack: () -> Unit, fixture: List<ListenLog.Listen>? = null, fixtureToday: java.time.LocalDate? = null) {
    val ctx = LocalContext.current
    var all by remember { mutableStateOf(fixture) }
    if (fixture == null) LaunchedEffect(Unit) { all = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ListenLog.load(ctx) } }
    var range by remember { mutableStateOf(ListenLog.Range.WEEK) }
    val stats = remember(all, range) { all?.let { ListenLog.stats(it, range, fixtureToday ?: java.time.LocalDate.now()) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        PageHeader("Your listening", onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ListenLog.Range.entries.forEach { r -> FilterChip(r.label, null, range == r) { range = r } } }
        Spacer(Modifier.height(16.dp))
        val s = stats ?: return@Column
        if (s.plays == 0) {
            Text(if (all!!.isEmpty()) "Play some music first. It stays on this phone." else "Nothing played in this time.",
                fontSize = 15.sp, lineHeight = 21.sp, color = GrayText, modifier = Modifier.padding(top = 8.dp))
            return@Column
        }
        PageCard {
            Text(formatUsage(s.totalMs), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.padding(top = 8.dp))
            Text("${count(s.plays, "play")}, ${count(s.songs, "song")}, ${count(s.artists, "artist")}", fontSize = 14.sp, color = GrayText)
            Spacer(Modifier.height(18.dp))
            Bars(s.bars, range)
            Spacer(Modifier.height(8.dp))
        }
        Ranking("Top songs", s.topSongs, art = true)
        if (s.topArtists.isNotEmpty()) Ranking("Top artists", s.topArtists, art = false)
        Spacer(Modifier.height(18.dp))
        PageButton("Share as a picture", { ShareCards.share(ctx, ShareCards.recap(headingOf(range), s), "listening") }, Modifier.fillMaxWidth(), primary = true, icon = R.drawable.hi_share)
        Spacer(Modifier.height(14.dp))
        Text("Kept on this phone only.", fontSize = 13.sp, color = GrayText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(28.dp))
    }
}

private fun headingOf(r: ListenLog.Range) = when (r) { ListenLog.Range.WEEK -> "My week in music"; ListenLog.Range.MONTH -> "My month in music"; ListenLog.Range.YEAR -> "My year in music"; else -> "My music so far" }
private fun count(n: Int, what: String) = "$n $what${if (n == 1) "" else "s"}"

/** Listening per day (or month): one colour, no scale to read; tap a bar for its exact time. */
@Composable
private fun Bars(bars: List<Pair<String, Long>>, range: ListenLog.Range) {
    var picked by remember(range, bars) { mutableStateOf<Int?>(null) }
    val top = bars.maxOf { it.second }.coerceAtLeast(1L)
    val monthly = range == ListenLog.Range.YEAR || range == ListenLog.Range.ALL
    val hint = if (monthly) "Last 12 months" else "Tap a bar for its time"
    fun name(i: Int): String { val back = bars.size - 1 - i
        return if (monthly) (if (back == 0) "This month" else if (back == 1) "Last month" else "$back months ago") else if (back == 0) "Today" else if (back == 1) "Yesterday" else "$back days ago" }
    Text(picked?.let { "${name(it)}: ${formatUsage(bars[it].second)}" } ?: hint, fontFamily = GeistMono, fontSize = 12.sp, color = if (picked == null) GrayText else InkBlack)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().height(104.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        bars.forEachIndexed { i, b ->
            Box(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { picked = if (picked == i) null else i }
                .semantics { contentDescription = "${name(i)}: ${formatUsage(b.second)}" }, contentAlignment = Alignment.BottomCenter) {
                val h = (96 * b.second / top).toInt().coerceAtLeast(if (b.second > 0) 4 else 0)
                Box(Modifier.widthIn(max = 24.dp).fillMaxWidth().height(h.dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (picked == null || picked == i) Orangs else Orangs.copy(alpha = 0.4f)))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        bars.forEach { Text(it.first, fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, textAlign = TextAlign.Center, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.weight(1f)) }
    }
}

@Composable
private fun Ranking(title: String, rows: List<ListenLog.Top>, art: Boolean) {
    Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
    PageCard {
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", fontFamily = GeistMono, fontSize = 14.sp, color = GrayText, modifier = Modifier.width(24.dp))
                if (art) { ArtworkThumb(r.id, 42.dp, 9.dp); Spacer(Modifier.width(12.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(r.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.detail, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text(count(r.plays, "play"), fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
            }
        }
    }
}
