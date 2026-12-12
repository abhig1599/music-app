package com.abhi.musicapp.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.party.BluetoothShare.Kind as BtKind
import com.abhi.musicapp.party.PartyGuest
import com.abhi.musicapp.party.PartyHost
import com.abhi.musicapp.party.PartySync
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.theme.GeistMono
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.OnAccent
import com.abhi.musicapp.ui.theme.Orangs
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Raised
import kotlin.math.abs
import kotlin.math.roundToLong

/** Preview-only states for render tests (the shipped screen reads [PartyHost] and [PartyGuest]). */
enum class GroupPlayFixture { None, Nearby, Host, Guest, HostEmpty, BluetoothOne, BluetoothSharing }

/**
 * Group play: host a party or join one. Every phone in the party plays the same song at the same moment through its
 * own Bluetooth buds, speaker or wired headphones. Phones must share a Wi-Fi network (or join the host's hotspot).
 */
@Composable
fun GroupPlayScreen(onBack: () -> Unit, fixture: GroupPlayFixture = GroupPlayFixture.None, onChooseSong: () -> Unit = onBack) {
    val ctx = LocalContext.current
    val live = fixture == GroupPlayFixture.None
    val host by PartyHost.state.collectAsState()
    val guest by PartyGuest.state.collectAsState()
    val rooms by PartyGuest.rooms.collectAsState()
    val delay by PartyGuest.delayMs.collectAsState()

    // Looking for parties only while this screen is open and this phone is neither hosting nor in a party.
    val browsing = live && !host.live && guest is PartyGuest.State.Idle
    DisposableEffect(browsing) {
        if (browsing) PartyGuest.startDiscovery(ctx)
        onDispose { if (browsing) PartyGuest.stopDiscovery() }
    }
    // The screen stays on while it is open during a party (screen-off Wi-Fi sleep would break the stream).
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    if (live) androidx.compose.runtime.LaunchedEffect(Unit) { PartyGuest.loadDelay(ctx) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 41.dp, bottom = 32.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Raised).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.hi_back), "Back", tint = InkBlack, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Group play", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkBlack)
        Spacer(Modifier.height(6.dp))
        Text("One song, every phone, in sync. Each phone plays through its own buds, speaker or headphones.",
            fontSize = 14.sp, color = GrayText)
        Spacer(Modifier.height(20.dp))

        when {
            fixture == GroupPlayFixture.Host || fixture == GroupPlayFixture.HostEmpty || host.live -> HostCard(
                address = if (live) host.address else "192.168.1.5:41234",
                listeners = if (live) host.listeners else if (fixture == GroupPlayFixture.HostEmpty) 0 else 3,
                names = if (live) host.listenerNames else if (fixture == GroupPlayFixture.HostEmpty) emptyList() else listOf("Pixel 8", "SM-S911B", "moto g84"),
                nowPlaying = if (live) host.nowPlaying else if (fixture == GroupPlayFixture.HostEmpty) null else "VOGUE (feat. Tame Impala & FKA Twigs)",
                onChooseSong = onChooseSong,
                onEnd = { if (live) PartyHost.stop() },
            )
            fixture == GroupPlayFixture.Guest || guest !is PartyGuest.State.Idle -> GuestCard(
                state = if (live) guest else PartyGuest.State.Joined(PartyGuest.Room("Just Music · RMX3869", "", 0), "VOGUE", "Don Toliver", true, 6),
                output = if (live) remember(guest) { PartyGuest.outputLabel(ctx) } else "Bluetooth · JBL Go 3",
                delayMs = if (live) delay else 0L,
                onDelay = { if (live) PartyGuest.setDelay(ctx, it) },
                onLeave = { if (live) PartyGuest.leave() },
            )
            else -> {
                // Two ways to share: a Wi-Fi party (any number of phones) or this phone's own Bluetooth (its limit).
                var viaBluetooth by androidx.compose.runtime.saveable.rememberSaveable {
                    mutableStateOf(fixture == GroupPlayFixture.BluetoothOne || fixture == GroupPlayFixture.BluetoothSharing)
                }
                ModeSwitch(viaBluetooth) { viaBluetooth = it }
                Spacer(Modifier.height(16.dp))
                if (viaBluetooth) {
                    val info = when (fixture) {
                        GroupPlayFixture.BluetoothOne -> com.abhi.musicapp.party.BluetoothShare.Info(BtKind.ONE_DEVICE,
                            listOf(com.abhi.musicapp.party.BluetoothShare.Device("JBL Go 3", com.abhi.musicapp.party.BluetoothShare.DeviceKind.SPEAKER)),
                            maybeFeature = "Share audio", bluetoothLevel = "Bluetooth 5", phone = "Realme RMX3869")
                        GroupPlayFixture.BluetoothSharing -> com.abhi.musicapp.party.BluetoothShare.Info(BtKind.AUDIO_SHARING,
                            listOf(com.abhi.musicapp.party.BluetoothShare.Device("Galaxy Buds3", com.abhi.musicapp.party.BluetoothShare.DeviceKind.HEADPHONES)),
                            bluetoothLevel = "Bluetooth 5.2+ · LE Audio", phone = "Google Pixel 9")
                        else -> remember(viaBluetooth) { com.abhi.musicapp.party.BluetoothShare.check(ctx) }
                    }
                    BluetoothCard(info, onWifiParty = { viaBluetooth = false; if (live) PartyHost.start(ctx) },
                        onSettings = { if (live) com.abhi.musicapp.party.BluetoothShare.openBluetoothSettings(ctx) })
                } else StartCard(rooms = if (live) rooms else if (fixture == GroupPlayFixture.Nearby) listOf(PartyGuest.Room("Just Music · Pixel 8", "", 0)) else emptyList(), onHost = { PartyHost.start(ctx) }, onJoin = { PartyGuest.join(ctx, it) }, hostError = host.error)
            }
        }
    }
}

@Composable
private fun StartCard(rooms: List<PartyGuest.Room>, onHost: () -> Unit, onJoin: (PartyGuest.Room) -> Unit, hostError: String?) {
    // One primary action, chosen by what the person most likely came to do: a party is already nearby -> join it;
    // none -> host one. The other choice stays one tap away as a secondary button.
    val nearby = rooms.firstOrNull()
    if (nearby != null) {
        PrimaryWide("Join " + nearby.name.removePrefix("Just Music · "), { onJoin(nearby) }, "joinNearest")
        Spacer(Modifier.height(10.dp))
        WideSecondary("Host my own party", onHost, "hostParty")
    } else {
        PrimaryWide("Host a party", onHost, "hostParty")
    }
    hostError?.let { Text(it, fontFamily = GeistMono, fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFE5484D), modifier = Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(28.dp))
    Text("Parties nearby", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack)
    Spacer(Modifier.height(10.dp))
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape)) {
        if (rooms.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = GrayText, strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Looking on this Wi-Fi…", fontSize = 14.sp, color = GrayText)
            }
        }
        rooms.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(Hairline))
            Row(Modifier.fillMaxWidth().clickable { onJoin(r) }.padding(horizontal = 16.dp, vertical = 14.dp).testTag("room_${r.name}"),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.hi_group), null, tint = InkBlack, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(r.name, fontSize = 15.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                SecondaryChip("Join")
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    // Fallback when discovery is blocked (some routers): type the address shown on the host's phone.
    var manual by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    if (!manual) {
        Text("Don't see it? Join by address", fontFamily = GeistMono, fontSize = 12.sp, color = InkBlack,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { manual = true }.padding(vertical = 6.dp).testTag("joinByAddress"))
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val submit = { PartyGuest.parseAddress(address)?.let(onJoin) ?: run { bad = true } }
            InputBox(address, { address = it; bad = false }, "192.168.1.5:41234", modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }), fieldModifier = Modifier.testTag("partyAddress"))
            Box(Modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).background(Raised).border(1.dp, Hairline, RoundedCornerShape(12.dp))
                .clickable { submit() }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text("Join", fontFamily = GeistMono, fontSize = 14.sp, color = InkBlack)
            }
        }
        if (bad) Text("Type it exactly as the host's phone shows it, like 192.168.1.5:41234.", fontFamily = GeistMono, fontSize = 11.sp,
            color = androidx.compose.ui.graphics.Color(0xFFE5484D), modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(24.dp))
    Text("Every phone needs Just Music and the same Wi-Fi. No Wi-Fi? The host turns on their hotspot and friends connect to it.",
        fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
}

@Composable
private fun HostCard(address: String?, listeners: Int, names: List<String>, nowPlaying: String?, onChooseSong: () -> Unit, onEnd: () -> Unit) {
    val ctx = LocalContext.current
    val url = "http://" + (address ?: "")
    // The hero: a party pass the host turns around and shows. Scanning it opens the web player (no app needed).
    PartyPass(url = url, address = address ?: "…", hostName = android.os.Build.MODEL, listeners = listeners)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PassTile(R.drawable.hi_share, "Share link", Modifier.weight(1f), "shareLink") {
            runCatching {
                ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "Join my Just Music party (same Wi-Fi): $url"), "Share party link")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        val clip = androidx.compose.ui.platform.LocalClipboardManager.current
        var copied by remember { mutableStateOf(false) }
        PassTile(R.drawable.hi_link, if (copied) "Copied" else "Copy link", Modifier.weight(1f), "copyLink") {
            clip.setText(androidx.compose.ui.text.AnnotatedString(url)); copied = true
        }
    }
    Spacer(Modifier.height(14.dp))
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape).padding(16.dp).testTag("hostCard")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Orangs))
            Spacer(Modifier.width(8.dp))
            Text("Party is live", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack, modifier = Modifier.weight(1f))
            Text(if (listeners == 1) "1 phone" else "$listeners phones", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
        }
        // Who joined (social proof, and the host can see a friend is in before pressing play).
        if (names.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                names.take(3).forEach { SecondaryChip(it) }
                if (names.size > 3) SecondaryChip("+${names.size - 3}")
            }
        } else {
            Spacer(Modifier.height(4.dp))
            Text("Waiting for friends to join", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Spacer(Modifier.height(14.dp))
        // What everyone hears; with nothing playing, say what to do instead of showing silence.
        if (nowPlaying != null) {
            Text("Everyone hears", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
            Spacer(Modifier.height(2.dp))
            Text(nowPlaying, fontSize = 15.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("partyNowPlaying"))
            Spacer(Modifier.height(4.dp))
            Text("Play, pause and skip as usual; every phone follows.", fontSize = 13.sp, color = GrayText)
        } else {
            Text("Play a song to start the music for everyone.", fontSize = 15.sp, color = InkBlack)
            Spacer(Modifier.height(10.dp))
            PrimaryWide("Choose a song", onChooseSong, "chooseSong")
        }
        Spacer(Modifier.height(10.dp))
        Text("Friends with Just Music: Settings › Group play, and tap this party.", fontSize = 12.sp, color = GrayText)
    }
    Spacer(Modifier.height(14.dp))
    WideSecondary("End party", onEnd, "endParty")
}

/** Ticket-style pass in the accent orange: bold title, live badge, a large rounded QR with the app mark, host details. */
@Composable
private fun PartyPass(url: String, address: String, hostName: String, listeners: Int) {
    val ink = OnAccent // near-black on orange, the pass's only other colour
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Orangs).padding(horizontal = 22.dp, vertical = 22.dp).testTag("partyPass")) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("PARTY", fontSize = 44.sp, lineHeight = 44.sp, fontWeight = FontWeight.Black, color = ink, letterSpacing = (-1.5).sp)
                Text("JUST MUSIC · GROUP PLAY", fontFamily = GeistMono, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ink)
            }
            Row(Modifier.clip(RoundedCornerShape(50)).background(ink).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Orangs))
                Spacer(Modifier.width(6.dp))
                Text("LIVE · $listeners", fontFamily = GeistMono, fontSize = 11.sp, color = Orangs)
            }
        }
        Spacer(Modifier.height(22.dp))
        QrArt(url, ink, Modifier.fillMaxWidth(0.78f).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(22.dp))
        Text(hostName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$address · scan, no app needed", fontFamily = GeistMono, fontSize = 11.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("partyAddressShown"))
    }
}

/** The QR drawn by hand: rounded corner markers, soft square modules, the Just Music mark in a clear centre. */
@Composable
private fun QrArt(text: String, ink: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val m = remember(text) { runCatching { com.abhi.musicapp.party.PartyQr.matrix(text) }.getOrNull() } ?: return
    val n = m.width
    val glyph = painterResource(R.drawable.splash_card_glyph)
    androidx.compose.foundation.Canvas(modifier.aspectRatio(1f).semantics { contentDescription = "QR code for $text" }.testTag("partyQr")) {
        val cell = size.width / n
        val clear = (n * 0.22f).toInt().let { if (it % 2 != n % 2) it + 1 else it } // centre square kept free for the mark
        val c0 = (n - clear) / 2; val c1 = c0 + clear
        fun finder(x: Int, y: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
        for (y in 0 until n) for (x in 0 until n) {
            if (!m[x, y] || finder(x, y) || (x in c0 until c1 && y in c0 until c1)) continue
            val inset = cell * 0.08f
            drawRoundRect(ink, androidx.compose.ui.geometry.Offset(x * cell + inset, y * cell + inset),
                androidx.compose.ui.geometry.Size(cell - 2 * inset, cell - 2 * inset), androidx.compose.ui.geometry.CornerRadius(cell * 0.3f))
        }
        // Corner markers: rounded ring + rounded centre (the shapes scanners look for, softened).
        listOf(0 to 0, n - 7 to 0, 0 to n - 7).forEach { (fx, fy) ->
            val o = androidx.compose.ui.geometry.Offset(fx * cell, fy * cell)
            drawRoundRect(ink, o + androidx.compose.ui.geometry.Offset(cell * 0.5f, cell * 0.5f), androidx.compose.ui.geometry.Size(cell * 6, cell * 6),
                androidx.compose.ui.geometry.CornerRadius(cell * 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(cell))
            drawRoundRect(ink, o + androidx.compose.ui.geometry.Offset(cell * 2, cell * 2), androidx.compose.ui.geometry.Size(cell * 3, cell * 3),
                androidx.compose.ui.geometry.CornerRadius(cell * 1f))
        }
        val g = clear * cell * 1.0f
        translate((size.width - g) / 2, (size.height - g) / 2) {
            with(glyph) { draw(androidx.compose.ui.geometry.Size(g, g), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ink)) }
        }
    }
}

@Composable
private fun PassTile(icon: Int, label: String, modifier: Modifier, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.height(84.dp).clip(shape).background(Raised).border(1.dp, Hairline, shape).clickable(onClick = onClick).padding(14.dp).testTag(tag),
        verticalArrangement = Arrangement.SpaceBetween) {
        Icon(painterResource(icon), null, tint = InkBlack, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 14.sp, color = InkBlack)
    }
}

@Composable
private fun GuestCard(state: PartyGuest.State, output: String, delayMs: Long, onDelay: (Long) -> Unit, onLeave: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    if (state is PartyGuest.State.Lost) {
        Column(Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape).padding(16.dp).testTag("guestCard")) {
            Text("Party over", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack)
            Spacer(Modifier.height(4.dp))
            Text(state.message, fontSize = 14.sp, color = GrayText)
        }
        Spacer(Modifier.height(14.dp))
        PrimaryWide("Find parties", onLeave, "findParties")
        return
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape).padding(16.dp).testTag("guestCard")) {
        val room = when (state) { is PartyGuest.State.Joining -> state.room; is PartyGuest.State.Joined -> state.room; else -> null }
        Text(room?.name ?: "", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        when (state) {
            is PartyGuest.State.Joining -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = InkBlack, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Joining…", fontSize = 17.sp, color = InkBlack)
            }
            is PartyGuest.State.Joined -> {
                Text(state.title.ifBlank { "Waiting for the host to play" }, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = InkBlack, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (state.artist.isNotBlank()) Text(state.artist, fontSize = 13.sp, color = GrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                val off = state.offByMs
                val (dot, label) = when {
                    !state.playing -> GrayText to "Paused by the host"
                    off == null -> GrayText to "Syncing…"
                    abs(off) <= PartySync.IN_SYNC_MS -> Orangs to "In sync"
                    else -> GrayText to "Syncing · ${abs(off)} ms"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(8.dp))
                    Text(label, fontFamily = GeistMono, fontSize = 12.sp, color = InkBlack, modifier = Modifier.testTag("syncLabel"))
                }
            }
            else -> {}
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Spacer(Modifier.height(12.dp))
        // Reassurance: where this phone's sound is coming out (change it in the phone's Bluetooth settings).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Playing on", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, modifier = Modifier.weight(1f))
            Text(output, fontSize = 13.sp, color = InkBlack, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("outputLabel"))
        }
        // Most people never need this, so it stays folded until asked for.
        var tune by remember { mutableStateOf(delayMs != 0L) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { tune = !tune }.padding(vertical = 6.dp).testTag("fineTune"),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Fine-tune sync", fontSize = 14.sp, color = InkBlack, modifier = Modifier.weight(1f))
            Text(if (delayMs != 0L) (if (delayMs > 0) "+" else "") + "$delayMs ms" else if (tune) "Hide" else "Off", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText)
        }
        if (tune) {
            Text("If this phone sounds a little early or late next to the others, slide until the beats line up.", fontSize = 12.sp, color = GrayText)
            Slider(
                value = delayMs.toFloat(), onValueChange = { onDelay((it / 10f).roundToLong() * 10) }, valueRange = -300f..300f,
                colors = SliderDefaults.colors(thumbColor = InkBlack, activeTrackColor = InkBlack, inactiveTrackColor = Panel),
                modifier = Modifier.testTag("syncSlider"),
            )
            Row {
                Text("Earlier", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, modifier = Modifier.weight(1f))
                if (delayMs != 0L) Text("Reset", fontFamily = GeistMono, fontSize = 11.sp, color = InkBlack,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onDelay(0) }.padding(horizontal = 6.dp))
                Spacer(Modifier.weight(1f))
                Text("Later", fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    WideSecondary("Leave party", onLeave, "leaveParty")
}

@Composable
private fun ModeSwitch(bluetooth: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(false to "Wi-Fi party", true to "Bluetooth").forEach { (bt, label) ->
            val on = bt == bluetooth
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp)).background(if (on) com.abhi.musicapp.ui.theme.SelectedFill else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { onChange(bt) }.testTag(if (bt) "modeBluetooth" else "modeWifi"), contentAlignment = Alignment.Center) {
                Text(label, fontFamily = GeistMono, fontSize = 13.sp, color = if (on) com.abhi.musicapp.ui.theme.OnSelected else InkBlack)
            }
        }
    }
}

/** This phone's own Bluetooth: what it can do, what is connected, and the honest next step for its kind. */
@Composable
private fun BluetoothCard(info: com.abhi.musicapp.party.BluetoothShare.Info, onWifiParty: () -> Unit, onSettings: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Raised).border(1.dp, Hairline, shape).padding(16.dp).testTag("bluetoothCard")) {
        Text(listOf(info.phone, info.bluetoothLevel).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "This phone" },
            fontFamily = GeistMono, fontSize = 11.sp, color = GrayText, modifier = Modifier.testTag("btPhone"))
        Spacer(Modifier.height(2.dp))
        Text(info.limitLabel, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkBlack, modifier = Modifier.testTag("btLimit"))
        if (info.kind != BtKind.BLUETOOTH_OFF) {
            Spacer(Modifier.height(12.dp))
            // One slot per device that can play at once: connected ones show what they are; a dashed slot is a second
            // device that only some models of this brand allow.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val shown = info.connected.take(info.capacity)
                repeat(info.capacity) { i -> DeviceSlot(shown.getOrNull(i), dashed = false, Modifier.weight(1f)) }
                if (info.maybeFeature != null) DeviceSlot(null, dashed = true, Modifier.weight(1f), maybe = info.maybeFeature)
            }
            if (info.connected.size > info.capacity) {
                Spacer(Modifier.height(6.dp))
                Text("${info.connected.size} connected, but only ${info.capacity} can play at once on this phone.", fontSize = 12.sp, color = GrayText)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(when (info.kind) {
            BtKind.AUDIO_SHARING -> "Your phone supports Bluetooth audio sharing. Everyone with LE Audio buds or speakers hears the same song at the same moment."
            BtKind.SAMSUNG_DUAL -> "Samsung phones can play to two Bluetooth devices together with Dual Audio."
            BtKind.ONE_DEVICE -> "Android sends music to one Bluetooth device at a time on this phone, and apps can't change that. For more devices, start a Wi-Fi party: each friend's phone plays to its own buds or speaker."
            BtKind.BLUETOOTH_OFF -> "Turn on Bluetooth to see what this phone can do."
        }, fontSize = 13.sp, color = GrayText)
        if (info.kind == BtKind.AUDIO_SHARING || info.kind == BtKind.SAMSUNG_DUAL) {
            Spacer(Modifier.height(12.dp))
            val steps = if (info.kind == BtKind.AUDIO_SHARING)
                listOf("Open Bluetooth settings.", "Tap Audio sharing (or LE Audio broadcast).", "Add each pair of buds or speaker, then play here.")
            else listOf("Connect both devices in Bluetooth settings.", "Swipe down › Media output.", "Tick both devices, then play here.")
            steps.forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text("${i + 1}.", fontFamily = GeistMono, fontSize = 12.sp, color = GrayText, modifier = Modifier.width(22.dp))
                    Text(step, fontSize = 13.sp, color = InkBlack)
                }
            }
        }
        if (info.maybeFeature != null) {
            Spacer(Modifier.height(8.dp))
            Text("Some ${info.phone.substringBefore(' ')} models can add a second device: look for “${info.maybeFeature}” in Bluetooth settings.", fontSize = 12.sp, color = GrayText)
        }
    }
    Spacer(Modifier.height(14.dp))
    // One primary per case: the setting that unlocks more devices, or the Wi-Fi party when this phone can't.
    if (info.kind == BtKind.ONE_DEVICE) {
        PrimaryWide("Start a Wi-Fi party", onWifiParty, "btWifiParty")
        Spacer(Modifier.height(10.dp))
        WideSecondary("Bluetooth settings", onSettings, "btSettings")
    } else {
        PrimaryWide(if (info.kind == BtKind.BLUETOOTH_OFF) "Turn on Bluetooth" else "Open Bluetooth settings", onSettings, "btSettings")
    }
    Spacer(Modifier.height(18.dp))
    Text("Wi-Fi party: any number of phones, each with its own Bluetooth. Bluetooth here: limited by this phone.",
        fontFamily = GeistMono, fontSize = 11.sp, color = GrayText)
}

/** One Bluetooth slot: the connected device's icon and name, a free slot, or a dashed "maybe" slot. */
@Composable
private fun DeviceSlot(device: com.abhi.musicapp.party.BluetoothShare.Device?, dashed: Boolean, modifier: Modifier, maybe: String? = null) {
    val shape = RoundedCornerShape(12.dp)
    val base = modifier.height(78.dp).clip(shape)
    val box = when {
        device != null -> base.background(Panel)
        dashed -> base.drawBehind {
            drawRoundRect(GrayTextColor, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
        }
        else -> base.border(1.dp, Hairline, shape)
    }
    Column(box.padding(10.dp).testTag(if (device != null) "slotFull" else if (dashed) "slotMaybe" else "slotFree"), verticalArrangement = Arrangement.SpaceBetween) {
        val icon = when (device?.kind) {
            com.abhi.musicapp.party.BluetoothShare.DeviceKind.HEADPHONES -> R.drawable.hi_out_headphones
            com.abhi.musicapp.party.BluetoothShare.DeviceKind.SPEAKER -> R.drawable.hi_out_speaker
            null -> R.drawable.hi_out_bluetooth
            else -> R.drawable.hi_out_bluetooth
        }
        Icon(painterResource(icon), null, tint = if (device != null) InkBlack else GrayText, modifier = Modifier.size(20.dp))
        Text(device?.name ?: if (dashed) "Maybe · $maybe" else "Free", fontSize = 12.sp, color = if (device != null) InkBlack else GrayText,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private val GrayTextColor = androidx.compose.ui.graphics.Color(0xFF8A8A86)

@Composable
private fun PrimaryWide(label: String, onClick: () -> Unit, tag: String) {
    Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(Orangs).clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center) {
        Text(label, fontFamily = GeistMono, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = OnAccent, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun SecondaryChip(label: String) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Panel).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(label, fontFamily = GeistMono, fontSize = 12.sp, color = InkBlack)
    }
}

@Composable
private fun WideSecondary(label: String, onClick: () -> Unit, tag: String) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Raised).border(1.dp, Hairline, shape).clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center) {
        Text(label, fontFamily = GeistMono, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkBlack)
    }
}
