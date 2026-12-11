package com.abhi.musicapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette
import com.abhi.musicapp.ui.theme.themed

/**
 * The app's toggle: a squared track holding a small cube (a light top face over a darker side), echoing the notched
 * card of the logo instead of the stock round Android switch. The cube slides with a spring, sinks a little while
 * pressed, and gives a light tick of haptics. Off: neutral panel. On: orange track, ivory cube on a burnt-orange side.
 */
@Composable
fun CubeSwitch(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val p = Palette
    val haptics = LocalHapticFeedback.current
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val track by animateColorAsState(if (on) Orangs else p.panel, tween(160), label = "track")
    val face by animateColorAsState(if (on) Color(0xFFFAF9F5) else themed(Color.White, Color(0xFF6B6A65)), tween(160), label = "face")
    val side by animateColorAsState(if (on) Color(0xFFB84800) else themed(Color(0xFFCFCBBE), Color(0xFF4A4945)), tween(160), label = "side")
    val x by animateDpAsState(if (on) 24.dp else 0.dp, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium), label = "x")
    val sink by animateDpAsState(if (pressed) 2.dp else 0.dp, tween(80), label = "sink")
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .size(width = 54.dp, height = 32.dp)
            .clip(shape)
            .background(track)
            .border(1.dp, if (on) Color.Transparent else p.hairline, shape)
            .clickable(press, indication = null, enabled = enabled, role = Role.Switch) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle()
            }
            .semantics { stateDescription = if (on) "On" else "Off" }
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // The cube: side (3dp tall below), with the top face lifted over it; pressing lowers the face onto the side.
        Box(Modifier.offset(x = x).size(22.dp, 24.dp)) {
            Box(Modifier.align(Alignment.BottomCenter).size(22.dp).clip(RoundedCornerShape(6.dp)).background(side))
            Box(Modifier.offset(y = sink).size(22.dp, 21.dp).clip(RoundedCornerShape(6.dp)).background(face))
        }
    }
}
