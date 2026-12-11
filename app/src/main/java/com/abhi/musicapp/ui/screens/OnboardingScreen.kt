package com.abhi.musicapp.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.theme.Bg
import com.abhi.musicapp.ui.theme.GrayLight
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.PureWhite
import com.abhi.musicapp.ui.theme.SurfaceSoft

import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset

private val Mono = com.abhi.musicapp.ui.theme.GeistMono

/**
 * Onboarding rebuilt from his Figma frames Step 1 / Step 2 / Step3 (390x844):
 * a rounded bottom sheet on the grey Bg, bold title, monospaced body, full-width
 * orange button. Sheet top: 339dp (steps 1-2), 252dp (step 3), measured from
 * 68%-zoom captures (/0.678) - estimated, not Figma inspect values.
 *
 * Content deviations, all flagged in DECISIONS.md:
 *  - his list under "Choose your language..." shows placeholder sort labels; only
 *    real languages (English, Hindi) are kept.
 *  - his "Permission1/2 details in 1-2 lines" are placeholders; real permission
 *    names are used in his toggle-card layout.
 *  - Step 3 keeps his reader fields but disabled (reader behaviour undecided) and
 *    his consent sentence is replaced because no T&C documents exist.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, initialStep: Int = 1, figmaFixture: Boolean = false) {
    var step by remember { mutableIntStateOf(initialStep) }
    val sheetTop = if (step == 3) 252.dp else 339.dp
    // The steps sit on top of the splash: its hands and card stay as the backdrop, the card rising to sit above the
    // sheet. On a first launch the sheet waits for the splash to lift, then slides up while the card moves.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(com.abhi.musicapp.ui.theme.Palette.bg)) {
        val h = maxHeight
        val entered = remember { androidx.compose.animation.core.Animatable(if (figmaFixture) 1f else 0f) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            androidx.compose.runtime.snapshotFlow { com.abhi.musicapp.ui.screens.SplashGate.showing.value }.first { !it }
            entered.animateTo(1f, androidx.compose.animation.core.tween(560, easing = com.abhi.musicapp.ui.screens.SplashSpec.Settle))
        }
        // Card centre: between the top copy (ends ~91dp) and the sheet top.
        val restY = (91.dp + sheetTop) / 2
        val cardY by androidx.compose.animation.core.animateDpAsState(
            androidx.compose.ui.unit.lerp(splashCardY(h), restY, entered.value), androidx.compose.animation.core.spring(stiffness = 300f), label = "cardY")
        SplashFrame(travel = 1f, spinDeg = 0f, cardCenterY = cardY, showTagline = entered.value < 0.5f)
        Column(Modifier.fillMaxSize().offset { androidx.compose.ui.unit.IntOffset(0, ((1f - entered.value) * h.toPx()).toInt()) }) {
            Spacer(Modifier.height(sheetTop))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(SurfaceSoft)
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(21.dp))
                Box(Modifier.size(width = 40.dp, height = 4.dp).clip(CircleShape).background(GrayLight))
                Spacer(Modifier.height(if (step == 3) 29.dp else 30.dp))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when (step) {
                        1 -> LanguageStep()
                        2 -> PermissionsStep()
                        else -> if (figmaFixture) ReaderStep(onSkip = onDone, figmaFixture = true) else ReaderOnboardingStep(onDone)
                    }
                }
                if (step < 3) {
                    OrangeButton("Next") { step += 1 }
                    Spacer(Modifier.height(25.dp))
                } else if (figmaFixture) {
                    OrangeButton("Get Started", onClick = onDone)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "By tapping \"Get Started\" you continue into the app. Terms and privacy documents are not published yet.",
                        fontFamily = Mono, fontSize = 11.sp, color = GrayText,
                        textAlign = TextAlign.Center, lineHeight = 12.sp,
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun OrangeButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(47.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Orangs)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = Mono, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = com.abhi.musicapp.ui.theme.OnAccent)
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = InkBlack,
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun LanguageStep() {
    var selected by remember { mutableStateOf("English") }
    Column {
        SheetTitle("Choose your language...")
        Spacer(Modifier.height(24.dp))
        listOf("English", "Hindi").forEach { lang ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(39.dp)
                    .clickable(enabled = lang == "English") { selected = lang }
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(lang, fontFamily = Mono, fontSize = 14.sp,
                    color = if (selected == lang) Orangs else if (lang == "English") InkBlack else GrayText,
                    modifier = Modifier.weight(1f))
                if (selected == lang) Text("✓", color = Orangs, fontSize = 17.sp)
                if (lang != "English") Text("not available yet", fontFamily = Mono, fontSize = 11.sp, color = GrayText)
            }
        }
    }
}

@Composable
private fun PermissionsStep() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    fun has(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(ctx, p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    // Start from the real state, so a permission granted earlier already shows as on.
    var audioGranted by remember { mutableStateOf(has(audioPermission)) }
    var notifGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)) }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> audioGranted = granted }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> notifGranted = granted }

    Column {
        SheetTitle("Permissions")
        Spacer(Modifier.height(6.dp))
        Text("Turn on what you want. You can change these later in Settings.", fontFamily = Mono, fontSize = 12.sp, color = GrayText, lineHeight = 16.sp)
        Spacer(Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PermissionRow("Music and audio", "Find the songs already on your phone.", "Needed", audioGranted) {
                if (!audioGranted) audioLauncher.launch(audioPermission) else LibraryOpenSettings(ctx)
            }
            PermissionRow("Notifications", "Playback controls and download progress.", "Optional", notifGranted) {
                if (notifGranted) LibraryOpenSettings(ctx)
                else if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private fun LibraryOpenSettings(ctx: android.content.Context) = com.abhi.musicapp.library.LibraryRepository.openAppSettings(ctx)

/** One permission as its own card: name with a small Needed/Optional tag, one line of why, and the cube toggle. */
@Composable
private fun PermissionRow(title: String, detail: String, tag: String, on: Boolean, onToggle: () -> Unit) {
    val p = com.abhi.musicapp.ui.theme.Palette
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(p.raised).border(1.dp, if (on) Orangs.copy(alpha = 0.45f) else p.hairline, shape)
            .clickable(onClick = onToggle).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkBlack)
                Spacer(Modifier.size(8.dp))
                Text(tag.uppercase(), fontFamily = Mono, fontSize = 9.sp, fontWeight = FontWeight.Medium,
                    color = if (tag == "Needed") Orangs else GrayText,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (tag == "Needed") Orangs.copy(alpha = 0.12f) else p.panel).padding(horizontal = 5.dp, vertical = 2.dp))
            }
            Text(detail, fontFamily = Mono, fontSize = 11.sp, color = GrayText, lineHeight = 14.sp)
        }
        Spacer(Modifier.size(12.dp))
        com.abhi.musicapp.ui.components.CubeSwitch(on = on, onToggle = onToggle)
    }
}

@Composable
private fun ReaderStep(onSkip: () -> Unit, figmaFixture: Boolean) {
    if (!figmaFixture) { ReaderStepShipped(onSkip); return }
    Column {
        SheetTitle("Enable Reader")
        Spacer(Modifier.height(14.dp))
        Text(
            "Enter your Google Gemini API key to enable the \"Read Now\" feature.\nYou can create an API key in Google AI Studio. Pricing and limits are set by Google and not verified here.",
            fontFamily = Mono, fontSize = 11.sp, color = InkBlack, lineHeight = 13.sp,
        )
        Spacer(Modifier.height(14.dp))
        Text("Create Google Gemini API", fontFamily = Mono, fontSize = 11.sp,
            color = com.abhi.musicapp.ui.theme.Orangs, modifier = Modifier.padding(start = 4.dp))
        Spacer(Modifier.height(14.dp))
        DisabledField("API Name")
        Spacer(Modifier.height(10.dp))
        DisabledField("API Key (....hmwg)")
        Spacer(Modifier.height(8.dp))
        Text("Reader setup is not connected yet; fields are disabled until its behaviour is decided.",
            fontSize = 11.sp, color = GrayText, fontFamily = Mono)
        Spacer(Modifier.weight(1f, fill = false).height(40.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth().height(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(com.abhi.musicapp.ui.theme.Palette.panel)
                .clickable(onClick = onSkip),
            contentAlignment = Alignment.Center,
        ) { Text("Skip & Get Started", fontFamily = Mono, fontSize = 14.sp, color = InkBlack) }
        Spacer(Modifier.height(14.dp))
    }
}

/** Shipped state: Reader has no decided behaviour, so nothing is offered or promised. */
@Composable
private fun ReaderStepShipped(onSkip: () -> Unit) {
    Column {
        SheetTitle("Reader (unavailable)")
        Spacer(Modifier.height(14.dp))
        Text(
            "Reader is not available in this version. There is nothing to set up yet.",
            fontFamily = Mono, fontSize = 11.sp, color = InkBlack, lineHeight = 13.sp,
        )
        Spacer(Modifier.height(14.dp))
        DisabledField("API Name")
        Spacer(Modifier.height(10.dp))
        DisabledField("API Key")
        Spacer(Modifier.height(8.dp))
        Text("These fields are disabled.", fontSize = 11.sp, color = GrayText, fontFamily = Mono)
        Spacer(Modifier.weight(1f, fill = false).height(40.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth().height(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(com.abhi.musicapp.ui.theme.Palette.panel)
                .clickable(onClick = onSkip),
            contentAlignment = Alignment.Center,
        ) { Text("Skip & Get Started", fontFamily = Mono, fontSize = 14.sp, color = InkBlack) }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun DisabledField(hint: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth().height(49.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, GrayLight, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(hint, fontFamily = Mono, fontSize = 14.sp, color = GrayText) }
}
