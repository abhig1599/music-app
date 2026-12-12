package com.abhi.musicapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds

/** Design frame width (Figma) and the most the frame is enlarged on wide phones. */
internal const val DESIGN_WIDTH_DP = 390f
internal const val MAX_UP_SCALE = 1.3f

/** How much the 390dp frame is scaled on a screen [widthDp] wide: shrink to fit narrow phones, grow up to 1.3x on wide ones. */
internal fun designScale(widthDp: Int, heightDp: Int = 0): Float {
    if (widthDp <= 0) return 1f
    val byWidth = (widthDp / DESIGN_WIDTH_DP).coerceAtMost(MAX_UP_SCALE)
    if (byWidth <= 1f || heightDp <= 0) return byWidth
    // Growing must leave room for the tallest screen (720dp of design height); short, wide screens grow less.
    return byWidth.coerceAtMost((heightDp / MIN_DESIGN_HEIGHT_DP).coerceAtLeast(1f))
}

/** The least design height a screen needs, so enlarging never pushes buttons over content on short screens. */
internal const val MIN_DESIGN_HEIGHT_DP = 720f

/**
 * Responsive for every phone width. The screens follow the 390dp Figma frame, so the frame is scaled to the phone:
 * narrower phones shrink it, wider phones (Pixel 412, Galaxy 384/412, large 430-480) grow it, so every layout keeps
 * the design's proportions edge to edge instead of leaving gaps or a dead strip. Growth stops at 1.3x (507dp, wider than any phone); wider screens
 * (foldables opened, tablets) show the frame centred. Text stays at the phone's own text size: the font scale is
 * divided by the layout scale, so the user's text-size setting is respected on every phone.
 */
@Composable
fun FitDesignWidth(content: @Composable () -> Unit) {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val d = LocalDensity.current
    val scale = designScale(widthDp, LocalConfiguration.current.screenHeightDp)
    val scaled: @Composable () -> Unit = {
        if (scale == 1f) content()
        else CompositionLocalProvider(LocalDensity provides Density(d.density * scale, d.fontScale / scale)) { content() }
    }
    if (widthDp > DESIGN_WIDTH_DP * scale + 1) {
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.fillMaxSize().background(com.abhi.musicapp.ui.theme.Bg),
            contentAlignment = androidx.compose.ui.Alignment.TopCenter,
        ) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxHeight().widthIn(max = (DESIGN_WIDTH_DP * scale).dp).clipToBounds()) { scaled() }
        }
    } else scaled()
}
