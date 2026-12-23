package com.abhi.musicapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.OnSelected
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.SelectedFill

/** Home has two sides: the music on this phone (offline) and music from the internet (online). The last one used opens next time. */
object HomeMode {
    private const val KEY = "home_online"; private const val HINT = "home_online_hint_done"
    private fun prefs(c: Context) = c.getSharedPreferences("music_app_prefs", Context.MODE_PRIVATE)
    private val state = mutableStateOf<Boolean?>(null)

    /** Without internet the app opens offline, whatever was used last. */
    fun online(c: Context): Boolean = state.value ?: (prefs(c).getBoolean(KEY, false) && connected(c)).also { state.value = it }
    fun set(c: Context, online: Boolean) { state.value = online; prefs(c).edit().putBoolean(KEY, online).putBoolean(HINT, true).apply() }
    /** Until the switch has been used once, a small note says what it does. */
    fun showHint(c: Context) = !prefs(c).getBoolean(HINT, false)
    internal fun forgetForTest() { state.value = null }

    fun connected(c: Context): Boolean = runCatching {
        val m = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(true)
}

/** How far the other side of Home has come in, 0 to 1. Read while drawing, so switching doesn't rebuild the page. */
val LocalModeIn = compositionLocalOf<() -> Float> { { 1f } }

/** Parts of Home arrive one after another when the side changes: each fades in and settles into its place. */
fun Modifier.modeIn(order: Int): Modifier = composed {
    val p = LocalModeIn.current
    graphicsLayer { val v = ((p() * 1.5f) - order * 0.1f).coerceIn(0f, 1f); alpha = v; val s = 0.965f + 0.035f * v; scaleX = s; scaleY = s }
}

/**
 * "on off line": the marked half joins the word outside it, so it reads online or offline. Orange when online, plain when
 * offline. [slide] runs from 0 (offline) to 1 (online) and is shared by both sides of Home, so the mark glides on through
 * the change of page.
 */
@Composable
fun OnOffLine(online: Boolean, slide: () -> Float, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val size = with(LocalDensity.current) { 14.dp.toSp() } // the halves have a fixed size, so their letters do too
    val s = slide()
    val touch = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }; val down by touch.collectIsPressedAsState()
    val press by androidx.compose.animation.core.animateFloatAsState(if (down) 0.95f else 1f, label = "press")
    Row(modifier.requiredHeight(48.dp).graphicsLayer { scaleX = press; scaleY = press }
        .toggleable(online, interactionSource = touch, indication = null, role = Role.Switch) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(it) }
        .semantics { contentDescription = "Online music"; stateDescription = if (online) "Online" else "Offline" }.testTag("onOffLine"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(78.dp, 34.dp).clip(RoundedCornerShape(9.dp)).background(Panel).clearAndSetSemantics {}) {
            Box(Modifier.padding(4.dp).offset(x = (36 * (1f - s)).dp).size(34.dp, 26.dp).clip(RoundedCornerShape(7.dp)).background(lerp(SelectedFill, Orangs, s.coerceIn(0f, 1f))))
            Row(Modifier.padding(4.dp).fillMaxHeight()) {
                @Composable fun half(t: String, c: androidx.compose.ui.graphics.Color) = Box(Modifier.size(34.dp, 26.dp), contentAlignment = Alignment.Center) { Text(t, color = c, fontSize = size, lineHeight = size, fontWeight = FontWeight.Medium, fontFamily = GeistMono, maxLines = 1, softWrap = false) }
                half("on", lerp(GrayText, OnAccent, s.coerceIn(0f, 1f))); Spacer(Modifier.width(2.dp)); half("off", lerp(OnSelected, GrayText, s.coerceIn(0f, 1f)))
            }
        }
        Text("line", color = InkBlack, fontSize = size, lineHeight = size, fontWeight = FontWeight.Medium, fontFamily = GeistMono, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 7.dp).clearAndSetSemantics {})
    }
}
