package com.abhi.musicapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.reader.ReadNowEngine
import com.abhi.musicapp.reader.ReaderApi
import com.abhi.musicapp.reader.ReaderApiClient
import com.abhi.musicapp.reader.ReaderApiException
import com.abhi.musicapp.reader.ReaderConfig
import com.abhi.musicapp.reader.ReaderKind
import com.abhi.musicapp.ui.theme.Contrast
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnContrast
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.PureWhite
import com.abhi.musicapp.ui.theme.Raised
import com.abhi.musicapp.ui.theme.Scrim
import com.abhi.musicapp.ui.theme.SheetFill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where to create a Gemini key (Google AI Studio). */
const val GEMINI_KEY_URL = "https://aistudio.google.com/apikey"

/** Figma reader field: 49dp, r10, hairline border, Geist Mono hint. */
@Composable
internal fun ReaderField(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false, url: Boolean = false, tag: String = hint) {
    var shown by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(49.dp).clip(RoundedCornerShape(10.dp)).background(Raised)
            .border(1.dp, Hairline, RoundedCornerShape(10.dp)).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, fontFamily = GeistMono, fontSize = 15.sp, color = GrayText, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(fontFamily = GeistMono, fontSize = 15.sp, color = InkBlack),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Orangs),
                visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = when { secret -> KeyboardType.Password; url -> KeyboardType.Uri; else -> KeyboardType.Text }, autoCorrect = false),
                modifier = Modifier.fillMaxWidth().testTag("field_$tag"))
        }
        if (secret && value.isNotEmpty()) Text(if (shown) "Hide" else "Show", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { shown = !shown }.padding(8.dp))
        // Keys and addresses are long: one tap puts the clipboard in (trimmed), instead of typing them out.
        if (secret || url) {
            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
            Text("Paste", fontFamily = GeistMono, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = com.abhi.musicapp.ui.theme.OnAccent,
                modifier = Modifier.padding(start = 2.dp).clip(RoundedCornerShape(6.dp)).background(Orangs)
                    .clickable { clip.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let(onChange) }
                    .padding(horizontal = 10.dp, vertical = 6.dp).testTag("paste_$tag"))
        }
    }
}

@Composable
internal fun GeminiKeyLink() {
    val ctx = LocalContext.current
    Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GEMINI_KEY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }.padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Create Google Gemini API key", fontFamily = GeistMono, fontSize = 12.sp, color = Orangs)
        Spacer(Modifier.width(4.dp))
        Icon(painterResource(R.drawable.hi_chevron_right), null, tint = Orangs, modifier = Modifier.size(14.dp))
    }
}

/** State of a setup form: what was typed, and whether the key is being checked. */
internal class ReaderFormState(kind: ReaderKind) {
    var kind by mutableStateOf(kind)
    var name by mutableStateOf("")
    var key by mutableStateOf("")
    var baseUrl by mutableStateOf("")
    var modelId by mutableStateOf("")
    var enabled by mutableStateOf(true)
    var checking by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val ready: Boolean get() = key.isNotBlank() && (kind == ReaderKind.GEMINI || (baseUrl.startsWith("http") && modelId.isNotBlank()))
    fun toApi() = ReaderApi(kind, name.ifBlank { if (kind == ReaderKind.GEMINI) "Gemini API" else "Custom API" }, key.trim(), baseUrl.trim(), modelId.trim(), enabled)
}

/** Check the key with the service, then save it. Calls [onSaved] only when the service accepted it. */
@Composable
internal fun rememberReaderSaver(form: ReaderFormState, onSaved: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    return {
        if (form.ready && !form.checking) {
            form.checking = true; form.error = null
            val api = form.toApi()
            scope.launch {
                val err = withContext(Dispatchers.IO) { runCatching { ReaderApiClient.verify(api) }.exceptionOrNull() }
                form.checking = false
                if (err == null) { ReaderConfig.save(ctx, api); onSaved() }
                else form.error = (err as? ReaderApiException)?.message ?: "The key could not be checked: ${err.message}"
            }
        }
    }
}

@Composable
internal fun ReaderFormFields(form: ReaderFormState) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ReaderField(form.name, { form.name = it }, "API Name")
        if (form.kind == ReaderKind.CUSTOM) {
            ReaderField(form.baseUrl, { form.baseUrl = it }, "Base URL (https://…/v1)", url = true, tag = "Base URL")
            ReaderField(form.modelId, { form.modelId = it }, "Model ID (speech)", tag = "Model ID")
        }
        ReaderField(form.key, { form.key = it.trim() }, "API Key", secret = true)
        if (form.kind == ReaderKind.CUSTOM) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Enable Custom API", fontFamily = GeistMono, fontSize = 14.sp, color = InkBlack, modifier = Modifier.weight(1f))
            MiniSwitch(form.enabled) { form.enabled = !form.enabled }
        }
        form.error?.let { Text(it, fontSize = 12.sp, color = Color(0xFFE5484D), fontFamily = GeistMono) }
    }
}

@Composable
internal fun MiniSwitch(on: Boolean, onToggle: () -> Unit) {
    com.abhi.musicapp.ui.components.CubeSwitch(on = on, onToggle = onToggle)
}

@Composable
internal fun WideAction(label: String, primary: Boolean, enabled: Boolean = true, busy: Boolean = false, tag: String = label, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp))
            // Disabled primary is plain grey, never a dimmed orange (that reads as a muddy brown on Ink).
            .background(if (primary && enabled) Orangs else if (primary) Panel else Raised)
            // Secondary carries a hairline so it still reads as a button on a raised or sheet ground.
            .then(if (!primary) Modifier.border(1.dp, com.abhi.musicapp.ui.theme.Palette.hairline, RoundedCornerShape(10.dp)) else Modifier)
            .clickable(enabled = enabled && !busy, onClick = onClick).testTag("action_$tag"),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = if (primary) PureWhite else InkBlack, strokeWidth = 2.dp)
        else Text(label, fontFamily = GeistMono, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (primary && enabled) com.abhi.musicapp.ui.theme.OnAccent else if (primary) GrayText else InkBlack)
    }
}

/**
 * Onboarding step 3, "Enable Reader" (Figma Step3): a Gemini key turns on Read Now. Get Started checks and saves the
 * key, Skip leaves Read Now off (it can be set later in Settings > Read Now).
 */
@Composable
internal fun ReaderOnboardingStep(onDone: () -> Unit) {
    val form = remember { ReaderFormState(ReaderKind.GEMINI) }
    val save = rememberReaderSaver(form) { onDone() }
    Column(Modifier.fillMaxSize()) {
        // Content scrolls; the two actions stay pinned at the bottom, within thumb reach, whatever the keyboard does.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Enable Reader", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Spacer(Modifier.height(10.dp))
            Text("Read Doc turns PDFs, Word, Google Docs and text files into a track you can listen to. It already works with your phone's own voice.",
                fontFamily = GeistMono, fontSize = 12.sp, color = InkBlack, lineHeight = 16.sp)
            Spacer(Modifier.height(8.dp))
            Text("Optional: add a free Google Gemini key for a more natural voice and scanned PDFs.",
                fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, lineHeight = 16.sp)
            Spacer(Modifier.height(4.dp))
            GeminiKeyLink()
            Spacer(Modifier.height(10.dp))
            ReaderFormFields(form)
            Spacer(Modifier.height(10.dp))
            Text("Your key stays on this phone, encrypted, and is only sent to Google when you use Read Now.",
                fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, lineHeight = 14.sp)
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Secondary: leave without a key. Primary: continue, checking and saving the key first when one was typed.
            Box(Modifier.weight(1f)) { WideAction("Skip", primary = false, tag = "Skip & Get Started") { onDone() } }
            Box(Modifier.weight(1.6f)) {
                WideAction("Get started", primary = true, busy = form.checking, tag = "Get Started") { if (form.key.isBlank()) onDone() else save() }
            }
        }
    }
}

/**
 * Settings > Read Now (Figma "Read Now", "Add Gemini API", "Add Custom API"): one API at a time. With an API: its
 * name, the key's last four characters and a delete button; Add API is unavailable. Without: Add API opens a sheet to
 * add a Gemini or a custom (OpenAI-compatible) API; the key is checked with the service before it is saved.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadNowScreen(onBack: () -> Unit, fixtureApiName: String? = null, designComparison: Boolean = false) {
    val ctx = LocalContext.current
    if (fixtureApiName == null) LaunchedEffect(Unit) { ReaderConfig.load(ctx) }
    val saved by ReaderConfig.current
    val api = if (fixtureApiName != null) ReaderApi(ReaderKind.GEMINI, fixtureApiName, "xxxxhello") else saved
    var adding by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    FigmaPage("Read Now", onBack, titleSize = 30.sp, chevronBack = true) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Raised).padding(14.dp).animateContentSize()) {
                Text("API Collection", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                Spacer(Modifier.height(12.dp))
                if (api != null) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(api.name, fontFamily = GeistMono, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                            Text((if (api.kind == ReaderKind.GEMINI) "Gemini" else "Custom · " + api.modelId) + "  " + api.keyHint + (if (!api.enabled) "  (off)" else ""),
                                fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = fixtureApiName == null) { confirmDelete = true }, contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.hi_delete), "Delete API", tint = GrayText, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (confirmDelete) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { WideAction("Cancel", primary = false) { confirmDelete = false } }
                        Box(Modifier.weight(1f)) { WideAction("Delete", primary = true) { ReaderConfig.delete(ctx); confirmDelete = false } }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(Panel), contentAlignment = Alignment.Center) {
                        Text("Add API", fontFamily = GeistMono, fontSize = 15.sp, color = GrayText)
                    }
                } else {
                    Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(painterResource(R.drawable.hi_read_doc), null, tint = GrayText, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("No API added yet", fontSize = 15.sp, color = InkBlack)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(Contrast).clickable(enabled = fixtureApiName == null) { adding = true }
                        .testTag("addApi"), contentAlignment = Alignment.Center) {
                        Text("Add API", fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = OnContrast)
                    }
                }
            }
            Text("You can keep one API at a time. If Read Now stops working, delete the API and add a new one.",
                fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
        }
    }
    if (adding) {
        val form = remember { ReaderFormState(ReaderKind.GEMINI) }
        val save = rememberReaderSaver(form) { adding = false }
        ModalBottomSheet(onDismissRequest = { adding = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetFill, tonalElevation = 0.dp, scrimColor = Scrim,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Panel)) }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
                Text("Add API Key", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = InkBlack)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Panel).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(ReaderKind.GEMINI to "Gemini", ReaderKind.CUSTOM to "Custom").forEach { (k, l) ->
                        val on = form.kind == k
                        Text(l, fontFamily = GeistMono, fontSize = 13.sp, color = if (on) com.abhi.musicapp.ui.theme.OnAccent else InkBlack,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Orangs else Color.Transparent)
                                .clickable { form.kind = k; form.error = null }.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (form.kind == ReaderKind.GEMINI) { GeminiKeyLink(); Spacer(Modifier.height(6.dp)) }
                else { Text("Any OpenAI-compatible service with a speech endpoint (/audio/speech). Custom APIs read Word, Google Docs, OpenDocument, RTF and text files; PDFs need Gemini.",
                    fontFamily = GeistMono, fontSize = 11.sp, color = GrayText); Spacer(Modifier.height(10.dp)) }
                ReaderFormFields(form)
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (form.ready) Contrast else Panel)
                    .clickable(enabled = form.ready && !form.checking) { save() }.testTag("saveApi"), contentAlignment = Alignment.Center) {
                    if (form.checking) CircularProgressIndicator(Modifier.size(20.dp), color = OnContrast, strokeWidth = 2.dp)
                    else Text("Save", fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (form.ready) OnContrast else GrayText)
                }
            }
        }
    }
}

/**
 * Read Doc (Figma "Upload Doc."): tracks made so far (each with days left and play), a dashed drop zone to pick a
 * PDF, Word, Google Docs, OpenDocument, RTF or text file (40 MB max; nothing else is accepted), Clear All and Read Now. Read Now shows progress in place and plays the track when done.
 */
@Composable
fun ReadDocScreen(onBack: () -> Unit, onOpenPlayer: () -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { ReaderConfig.load(ctx); ReadNowEngine.refresh(ctx) }
    val items by ReadNowEngine.items.collectAsState()
    val state by ReadNowEngine.state.collectAsState()
    val api by ReaderConfig.current
    var picked by remember { mutableStateOf<Uri?>(null) }
    var pickError by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // Limiter: only accepted document kinds get through, checked by the real type and the extension.
            val name = ReadNowEngine.describe(ctx, uri).first
            if (com.abhi.musicapp.reader.DocumentFiles.kindOf(name, ctx.contentResolver.getType(uri)) == null) {
                picked = null; pickError = "\u201C$name\u201D isn't a document. Pick a PDF, Word, Google Docs, OpenDocument, RTF or text file."
            } else { picked = uri; pickError = null; ReadNowEngine.dismiss() }
        }
    }
    val play: (com.abhi.musicapp.reader.ReadItem) -> Unit = { it ->
        val song = com.abhi.musicapp.library.Song(it.mediaId, it.title, "Read Now", it.durationMs, Uri.parse(it.uri))
        com.abhi.musicapp.playback.PlayerManager.playAll(listOf(song), 0); onOpenPlayer()
    }
    FigmaPage("Read Doc...", onBack, titleSize = 30.sp, chevronBack = true) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEach { item ->
                Row(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp)).background(Raised).border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable { play(item) }.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.abhi.musicapp.ui.components.ArtworkThumb(item.mediaId, 50.dp, 10.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontSize = 16.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val d = ReadNowEngine.daysLeft(item)
                        Text("$d day${if (d == 1) "" else "s"} left", fontFamily = GeistMono, fontSize = 13.sp, color = GrayText)
                    }
                    Icon(painterResource(R.drawable.hi_next), "Play ${item.title}", tint = InkBlack, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            // Drop zone: dashed outline, as in the design.
            val ink = GrayText
            Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp).height(176.dp).clip(RoundedCornerShape(24.dp))
                .drawBehind {
                    drawRoundRect(ink, cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()),
                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
                }
                .clickable(enabled = state !is ReadNowEngine.State.Working) { pick.launch(com.abhi.musicapp.reader.DocumentFiles.PICKER_TYPES) }
                .testTag("uploadDoc"), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                    Icon(painterResource(R.drawable.hi_read_doc), null, tint = GrayText, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    val doc = picked?.let { ReadNowEngine.describe(ctx, it) }
                    Text(doc?.first ?: "Upload Your Document", fontSize = 17.sp, color = InkBlack, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                    Text(doc?.let { if (it.second > 0) "%.1f MB · tap to change".format(it.second / 1048576f) else "Tap to change" } ?: "PDF, Word, Google Docs or text · 40 MB max",
                        fontFamily = GeistMono, fontSize = 13.sp, color = GrayText)
                }
            }
            Spacer(Modifier.height(8.dp))
            pickError?.let { Text(it, fontFamily = GeistMono, fontSize = 12.sp, color = Color(0xFFE5484D)) }
            when (val s = state) {
                is ReadNowEngine.State.Working -> {
                    Column(Modifier.fillMaxWidth()) {
                        Text("${s.title}: ${s.step}", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Panel)) {
                            Box(Modifier.fillMaxWidth(s.fraction.coerceIn(0.03f, 1f)).height(4.dp).clip(CircleShape).background(Orangs))
                        }
                    }
                }
                is ReadNowEngine.State.Failed -> Text(s.message, fontFamily = GeistMono, fontSize = 12.sp, color = Color(0xFFE5484D))
                is ReadNowEngine.State.Done -> Text("“${s.item.title}” is ready.", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
                else -> {}
            }
            WideAction("Clear All", primary = false, enabled = items.isNotEmpty() && state !is ReadNowEngine.State.Working) { ReadNowEngine.clearAll(ctx) }
            if (api == null && state !is ReadNowEngine.State.Working) Text("Reads on the phone with its own voice, no internet needed. For a more natural voice (and scanned PDFs), add a Gemini key in Settings > Read Now.",
                fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, modifier = Modifier.clickable { onOpenSettings() })
            if (state is ReadNowEngine.State.Working) WideAction("Cancel", primary = true) { ReadNowEngine.cancel() }
            else WideAction("Read Now", primary = true, enabled = picked != null) { picked?.let { ReadNowEngine.start(ctx, it) } }
        }
    }
    // Play the new track as soon as it is ready (once).
    val done = state as? ReadNowEngine.State.Done
    LaunchedEffect(done) { if (done != null) { picked = null; play(done.item); ReadNowEngine.dismiss() } }
}
