package com.abhi.justmusic

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.justmusic.res.Res
import com.abhi.justmusic.res.geist_mono
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource

/* The Android app's colours, type and small parts (ui/theme/Theme.kt, ui/quiet/Parts.kt), with the same names. */

class MusicPalette(val isDark: Boolean, val bg: Color, val panel: Color, val raised: Color, val hairline: Color, val dimTick: Color, val ink: Color, val inkMuted: Color)
val Light = MusicPalette(false, Color(0xFFFAF9F5), Color(0xFFF0EEE6), Color(0xFFFFFFFF), Color(0xFFE8E6DC), Color(0xFFDEDCD1), Color(0xFF141413), Color(0xFF66655F))
val Dark = MusicPalette(true, Color(0xFF262624), Color(0xFF30302E), Color(0xFF3A3A37), Color(0xFF3D3D3A), Color(0xFF4A4945), Color(0xFFFAF9F5), Color(0xFFA6A39A))

private val LocalPalette = staticCompositionLocalOf { Dark }
private val LocalMono = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }
/** True when the phone is set to show less movement. */
val LocalStill = staticCompositionLocalOf { false }
val Palette: MusicPalette @Composable get() = LocalPalette.current
val InkBlack: Color @Composable get() = Palette.ink
val GrayText: Color @Composable get() = Palette.inkMuted
val Orangs = Color(0xFFFF6603)
/** Text and glyphs on the orange accent. */
val OnAccent = Color(0xFF1E1E1E)
/** The accent as text: darkened on the light theme so it can be read. */
val AccentText: Color @Composable get() = if (Palette.isDark) Orangs else lerp(Orangs, Color.Black, 0.28f)

@Composable
fun MusicTheme(dark: Boolean = isSystemInDarkTheme(), still: Boolean = false, content: @Composable () -> Unit) {
    val p = if (dark) Dark else Light
    val colors = if (dark) darkColorScheme(primary = Orangs, background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink)
        else lightColorScheme(primary = Orangs, background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink)
    CompositionLocalProvider(LocalPalette provides p, LocalStill provides still, LocalMono provides FontFamily(Font(Res.font.geist_mono))) {
        MaterialTheme(colorScheme = colors) { ProvideTextStyle(TextStyle(letterSpacing = 0.sp, color = p.ink), content) }
    }
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier, color: Color = GrayText, size: Int = 13, lines: Int = 1) =
    Text(text, modifier, fontFamily = LocalMono.current, fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.Medium, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Over(text: String) = Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 28.dp, bottom = 6.dp).heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.Bold, color = InkBlack, modifier = Modifier.semantics { heading() })
}

@Composable
fun Hair() = Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(1.dp).background(Palette.hairline))

@Composable
fun GlyphButton(icon: DrawableResource, label: String, modifier: Modifier = Modifier, tint: Color = InkBlack, onClick: () -> Unit) =
    Box(modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(painterResource(icon), label, tint = tint, modifier = Modifier.size(22.dp)) }

/** Gives way a little under the finger. */
fun Modifier.pressScale(to: Float = 0.94f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }; val still = LocalStill.current
    val s by animateFloatAsState(if (pressed && !still) to else 1f, if (pressed) tween(90) else spring(0.9f, Spring.StiffnessMedium), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); pressed = true; waitForUpOrCancellation(); pressed = false } }
}
