package com.abhi.musicapp.ui.quiet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.playback.HeadphoneProfiles
import com.abhi.musicapp.playback.HeadphoneSound
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import kotlinx.coroutines.launch

/** The headset in use and how its sound is tuned. It works by itself; this page is for taste and for a wrong guess. */
@Composable
fun HeadphonesPage(onBack: () -> Unit, fixture: HeadphoneSound.Now? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val real by HeadphoneSound.now.collectAsState(); val n = fixture ?: real
    var all by remember { mutableStateOf<List<HeadphoneProfiles.Entry>?>(null) }; var typed by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }; var again by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf("") }
    if (fixture == null) LaunchedEffect(Unit) { HeadphoneSound.refresh(ctx) }
    LaunchedEffect(typed.isNotBlank(), again) { if (typed.isNotBlank() && all == null) { problem = null; try { all = HeadphoneProfiles.index(ctx) } catch (e: OnlineException) { problem = e.message } } }
    val found = remember(all, typed) { if (typed.isBlank()) emptyList() else all?.let { HeadphoneProfiles.search(it, typed).take(40) }.orEmpty() }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.padding(start = 8.dp, top = 6.dp)) { GlyphButton(R.drawable.hi_back, "Back", onClick = onBack) }
        LazyColumn(Modifier.weight(1f).testTag("headphones"), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(if (n.key == null) "Headphones" else n.name, fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.7).sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 2, modifier = Modifier.padding(horizontal = 22.dp))
                Mono(when { n.key == null -> "none connected"; n.looking -> "looking for its measurements\u2026"; !n.on -> "sound left as it is"; n.model != null -> "corrected as ${n.model}"; else -> "general tuning" }, Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 14.dp))
            }
            if (n.key == null) item { Empty("Connect a headset", "It gets tuned by itself.") }
            else {
                item { Hair(); SwitchLine("Better sound", "Tuned for your headset", n.on) { HeadphoneSound.setOn(ctx, it) } }
                if (n.on) {
                    item { Over("character"); Pick(HeadphoneSound.Style.entries.map { it to it.label }, n.style) { HeadphoneSound.setStyle(ctx, it) }; Mono(n.style.detail, Modifier.padding(horizontal = 22.dp, vertical = 10.dp)) }
                    item { Hair(); SwitchLine("Like speakers", "Softer left and right", n.wide) { HeadphoneSound.setWide(ctx, it) } }
                    item { Over("wrong model?"); InputBox(typed, { typed = it }, "Brand or model", Modifier.padding(horizontal = 22.dp), fieldModifier = Modifier.testTag("headphoneField"), leading = { Icon(painterResource(R.drawable.hi_search), null, tint = GrayText, modifier = Modifier.size(20.dp)) }); Spacer(Modifier.height(8.dp)) }
                    val p = problem
                    when {
                        p != null -> item { Empty(p, null, "Try again") { again++ } }
                        typed.isNotBlank() && all == null -> item { Mono("reading the list\u2026", Modifier.padding(22.dp)) }
                        typed.isNotBlank() && found.isEmpty() -> item { Mono("no such model. Try only the number.", Modifier.padding(22.dp)) }
                        typed.isBlank() && n.model != null -> item { Doings("use no correction" to { HeadphoneSound.noModel(ctx) }) }
                        else -> items(found.size) { i -> val e = found[i]; Line(e.name, if (busy == e.name) "\u2026" else if (e.name == n.model) "chosen" else "", tag = "model") { if (busy.isEmpty()) { busy = e.name; scope.launch { try { HeadphoneSound.choose(ctx, e); typed = "" } catch (x: OnlineException) { problem = x.message }; busy = "" } } } }
                    }
                }
                item { Mono("Not for YouTube songs", Modifier.padding(horizontal = 22.dp, vertical = 22.dp), lines = 4) }
            }
        }
    }
}
