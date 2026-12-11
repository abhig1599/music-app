package com.abhi.musicapp.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Palette
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * Splash from the Figma frame "splash screeen" (node 358:942) and the reference video: one hand rises from the
 * bottom-left and one reaches down from the top-right while the card spins between them like a card twirled between
 * two fingertips (about the diagonal joining the two touch corners). When the fingertips reach the corners the card
 * settles face-on and holds, then the app takes over. Colours follow the theme.
 */
/** Whether the splash overlay is still on screen; onboarding waits for it before sliding its sheet in. */
object SplashGate { val showing = androidx.compose.runtime.mutableStateOf(false) }

/** Where the card sits in the full splash: centred, 44% down. */
fun splashCardY(screenHeight: androidx.compose.ui.unit.Dp) = screenHeight * 0.44f

object SplashSpec {
    const val MEET_MS = 1300      // hands travel in and the card spins
    const val HOLD_MS = 450       // the held final pose
    const val SPIN_DEG = 540f     // one and a half turns, ending face-on
    val Settle = CubicBezierEasing(0.16f, 1f, 0.3f, 1f) // fast start, long soft landing
}

@Composable
fun SplashScreen(onMeet: () -> Unit = {}, onDone: () -> Unit) {
    val travel = remember { Animatable(0f) } // 0 = hands away, 1 = touching the corners
    val spin = remember { Animatable(SplashSpec.SPIN_DEG) }
    LaunchedEffect(Unit) {
        // Start only once frames are flowing, so a busy first frame can't swallow the opening of the motion.
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        coroutineScope {
            val a = async { travel.animateTo(1f, tween(SplashSpec.MEET_MS, easing = SplashSpec.Settle)) }
            val b = async { spin.animateTo(0f, tween(SplashSpec.MEET_MS, easing = SplashSpec.Settle)) }
            a.await(); b.await()
        }
        onMeet() // the app is built underneath during the held pose
        delay(SplashSpec.HOLD_MS.toLong())
        onDone()
    }
    SplashFrame(travel.value, spin.value)
}

/** One frame of the splash: [travel] 0..1 for the hands, [spinDeg] the card's turn (0 = face-on, the final pose). */
@Composable
fun SplashFrame(travel: Float, spinDeg: Float, cardCenterY: androidx.compose.ui.unit.Dp? = null, showTagline: Boolean = true) {
    val p = Palette
    // Light: the Figma greys (#222 at 40%) and the dark card. Dark: pale hands and an ivory card on the dark ground.
    val hand = if (p.isDark) p.ink.copy(alpha = 0.55f) else Color(0xFF222222)
    val cardBody = if (p.isDark) p.ink else Color(0xFF222222)
    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg)) {
        // Card centre sits where the Figma frame puts it: centred, 44% down (372 of 844).
        val cx = maxWidth / 2
        val cy = cardCenterY ?: (maxHeight * 0.44f)
        val away = 1f - travel
        // Hands, positioned from the Figma frame relative to the card centre, and slid in from off-screen.
        Image(
            painterResource(R.drawable.splash_hand_bottom), null,
            colorFilter = ColorFilter.tint(hand),
            modifier = Modifier
                .offset(x = cx - 377.dp - 90.dp * away, y = cy + 20.dp + 260.dp * away)
                .requiredSize(504.dp, 452.dp)
                .graphicsLayer { alpha = (travel * 3f).coerceIn(0f, 1f) },
        )
        Image(
            painterResource(R.drawable.splash_hand_top), null,
            colorFilter = ColorFilter.tint(hand),
            modifier = Modifier
                .offset(x = cx + 43.dp + 150.dp * away, y = cy - 405.dp - 200.dp * away)
                .requiredSize(307.dp, 418.dp)
                .graphicsLayer { alpha = (travel * 3f).coerceIn(0f, 1f) },
        )
        // The card, turning about its bottom-left/top-right diagonal (the two fingertips).
        Box(
            Modifier
                .offset(x = cx - 43.5.dp, y = cy - 43.5.dp)
                .size(87.dp)
                .graphicsLayer { rotationZ = 45f }
                .graphicsLayer { rotationY = spinDeg; cameraDistance = 14f * density }
                .graphicsLayer { rotationZ = -45f },
        ) {
            Image(painterResource(R.drawable.splash_card_body), null, colorFilter = ColorFilter.tint(cardBody), modifier = Modifier.fillMaxSize())
            Image(painterResource(R.drawable.splash_card_glyph), null, colorFilter = ColorFilter.tint(Orangs), modifier = Modifier.fillMaxSize())
        }
        // Copy, as in the frame.
        Row(Modifier.statusBarsPadding().padding(start = 29.dp, top = 47.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("100%", fontFamily = GeistMono, fontWeight = FontWeight.Medium, fontSize = 34.sp, color = Orangs)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("ads Free", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = p.ink)
                Text("interruption Free", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = p.ink)
            }
        }
        if (showTagline) Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = p.ink)) { append("Just ") }
                withStyle(SpanStyle(color = p.ink.copy(alpha = 0.2f))) { append("Enjoy") }
                withStyle(SpanStyle(color = p.ink)) { append(" Music") }
                withStyle(SpanStyle(color = Orangs)) { append(".") }
            },
            fontSize = 16.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 59.dp).wrapContentSize(),
        )
    }
}
