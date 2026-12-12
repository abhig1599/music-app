package com.abhi.musicapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

/**
 * Every surface role the screens paint, in one place, so Light and Ink repaint the whole app instead of
 * leaving hard-coded Figma greys behind.
 *
 * Light = the exact Figma "Music App" (qZQCBqzvSKC9gJ46TzEkz2) styles: Bg EAEAE8, Bg 2 E3E3E1, White F0F0F0,
 * Gray-light D9D9D9, Black 1E1E1E, secondary text 6B6B6B (read from the Queue frame, 2026-12-11).
 *
 * Ink = the default since 2026-12-11: ink-black ground, charcoal panels, warm off-white type. Orange is the
 * only saturated colour and marks what is active (playing row, played ticks, the play button while playing).
 */
@Immutable
data class MusicPalette(
    val isDark: Boolean,
    /** Screen ground. */
    val bg: Color,
    /** Large panels and the 72dp rings behind the transport (Figma "Bg 2"). */
    val panel: Color,
    /** Buttons and cards that sit on a panel (Figma "White" F0F0F0). */
    val raised: Color,
    /** Bottom sheets and popups. */
    val sheet: Color,
    /** 1dp borders and dividers. */
    val hairline: Color,
    /** Unplayed dial ticks (Figma "Gray-light"). */
    val dimTick: Color,
    val ink: Color,
    /** Labels that support the main text: source, counts, chevrons. */
    val inkMuted: Color,
    /** Solid high-contrast fills: the mini player, the paused play button, toasts. */
    val contrast: Color,
    val onContrast: Color,
    val scrim: Color,
    /** Strength of the matte grain on the dial and sheets. */
    val grain: Float,
)

val FigmaLight = MusicPalette(
    // Claude's light colours (2026-12-11, user): ivory ground, white cards, warm grey panels, near-black type.
    isDark = false,
    bg = Color(0xFFFAF9F5),
    panel = Color(0xFFF0EEE6),
    raised = Color(0xFFFFFFFF),
    sheet = Color(0xFFFFFFFF),
    hairline = Color(0xFFE8E6DC),
    dimTick = Color(0xFFDEDCD1),
    ink = Color(0xFF141413),
    inkMuted = Color(0xFF73726C),
    contrast = Color(0xFF262624),
    onContrast = Color(0xFFFAF9F5),
    scrim = Color(0x59000000),
    grain = 0.03f,
)

val InkDark = MusicPalette(
    // Claude's dark colours (2026-12-11, user): warm charcoal ground, slightly lighter cards, ivory type.
    isDark = true,
    bg = Color(0xFF262624),
    panel = Color(0xFF30302E),
    raised = Color(0xFF3A3A37),
    sheet = Color(0xFF30302E),
    hairline = Color(0xFF3D3D3A),
    dimTick = Color(0xFF4A4945),
    ink = Color(0xFFFAF9F5),
    inkMuted = Color(0xFFA6A39A),
    contrast = Color(0xFF3D3D3A),
    onContrast = Color(0xFFFAF9F5),
    scrim = Color(0x99000000),
    grain = 0.05f,
)


val LocalPalette = staticCompositionLocalOf { InkDark }

val Palette: MusicPalette @Composable get() = LocalPalette.current

/** Literal white: text and glyphs on the orange accent only. Not a surface colour. */
val PureWhite = Color(0xFFFFFFFF)

// Role getters kept under their Figma names so existing screens follow the active palette.
val Bg: Color @Composable get() = Palette.bg
val SurfaceSoft: Color @Composable get() = Palette.panel
val InkBlack: Color @Composable get() = Palette.ink
val Orangs: Color @Composable get() = MaterialTheme.colorScheme.primary
/** Figma "White" (F0F0F0) in Light; raised charcoal in Ink. */
val FigmaWhite: Color @Composable get() = Palette.raised
/** Figma "Gray-light" (D9D9D9) in Light; dim charcoal in Ink. */
val GrayLight: Color @Composable get() = Palette.dimTick
val GrayText: Color @Composable get() = Palette.inkMuted
val Panel: Color @Composable get() = Palette.panel
val Raised: Color @Composable get() = Palette.raised
val SheetFill: Color @Composable get() = Palette.sheet
val Hairline: Color @Composable get() = Palette.hairline
val Contrast: Color @Composable get() = Palette.contrast
val OnContrast: Color @Composable get() = Palette.onContrast

/*
 * Button hierarchy (golden-ratio balance: ~62% ground, ~38% neutral surfaces, orange only as the small accent):
 * - Primary: one per screen, orange fill (Orangs + OnAccent). The action the screen exists for.
 * - Selected: chips, tabs and segmented pickers use the inverse neutral below, never orange.
 * - Secondary: Raised fill, 1dp Hairline border, InkBlack text.
 */
val SelectedFill: Color @Composable get() = Palette.ink
val OnSelected: Color @Composable get() = Palette.bg
val Scrim: Color @Composable get() = Palette.scrim

internal val AccentDefault = Color(0xFFFF6603) // "Orangs" (Figma), the accent in both modes (user, 2026-12-11)
/** Text and glyphs on the orange accent: Figma uses Black 1E1E1E on every orange button, chip and pill. */
val OnAccent = Color(0xFF1E1E1E)

private fun schemeFor(p: MusicPalette) = if (p.isDark) darkColorScheme(
    primary = AccentDefault, onPrimary = PureWhite,
    background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink,
    surfaceVariant = p.panel, onSurfaceVariant = p.ink, secondary = p.raised, onSecondary = p.ink,
) else lightColorScheme(
    primary = AccentDefault, onPrimary = PureWhite,
    background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink,
    surfaceVariant = p.panel, onSurfaceVariant = p.ink, secondary = p.dimTick, onSecondary = p.ink,
)

@Composable
fun MusicAppTheme(content: @Composable () -> Unit) {
    val dark = when (ThemeState.mode.value) {
        ThemeState.Mode.LIGHT -> false
        ThemeState.Mode.DARK -> true
        ThemeState.Mode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (dark) InkDark else FigmaLight
    // Material tints raised surfaces (sheets, menus, dialogs) with the accent; that is the dark orange cast on sheets.
    // Every surface role is set to the palette instead, and the tint is the plain surface, so nothing turns orange.
    val colors = schemeFor(palette).copy(
        primary = ThemeState.accent.value,
        surfaceTint = palette.sheet,
        surfaceContainerLowest = palette.bg, surfaceContainerLow = palette.sheet, surfaceContainer = palette.sheet,
        surfaceContainerHigh = palette.raised, surfaceContainerHighest = palette.raised,
        surfaceBright = palette.raised, surfaceDim = palette.bg,
        outline = palette.hairline, outlineVariant = palette.hairline, scrim = Color.Black,
        inverseSurface = palette.contrast, inverseOnSurface = palette.onContrast,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = colors) {
            // M3 text styles carry letterSpacing (e.g. bodyLarge 0.5sp); the Figma frames use 0.
            androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(letterSpacing = 0.sp), content)
        }
    }
}

/** Geist Mono (SIL OFL 1.1, see licenses/GeistMono-OFL.txt) - the mono face used in the Figma. */
val GeistMono = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.abhi.musicapp.R.font.geist_mono),
)

/** Keep a Light value exactly as measured in Figma while giving Ink its own: themed(light = Figma, dark = Ink). */
@Composable
fun themed(light: Color, dark: Color): Color = if (Palette.isDark) dark else light
