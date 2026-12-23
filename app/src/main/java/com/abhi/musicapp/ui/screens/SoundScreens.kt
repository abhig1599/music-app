package com.abhi.musicapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.online.HomeServer
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.playback.HeadphoneProfiles
import com.abhi.musicapp.playback.SoundPrefs
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.components.LinkRow
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.components.PageCard
import com.abhi.musicapp.ui.components.PageHeader
import com.abhi.musicapp.ui.components.SwitchRow
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Raised
import kotlinx.coroutines.launch

/** Settings > Sound: everything that changes how songs sound, in one place. */
@Composable
fun SoundScreen(onBack: () -> Unit, onHeadphones: () -> Unit, onEqualiser: () -> Unit) {
    val ctx = LocalContext.current
    var even by remember { mutableStateOf(SoundPrefs.evenVolume(ctx)) }
    var skip by remember { mutableStateOf(SoundPrefs.skipSilence(ctx)) }
    var lyrics by remember { mutableStateOf(SoundPrefs.onlineLyrics(ctx)) }
    val set by com.abhi.musicapp.playback.HeadphoneSound.now.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        PageHeader("Sound", onBack)
        PageCard {
            LinkRow("Headphones", if (set.key == null) "Tuned by itself" else set.name + ", " + com.abhi.musicapp.playback.HeadphoneSound.word(set), R.drawable.hi_out_headphones, onHeadphones)
            LinkRow("Equaliser", "Bass, treble and presets", R.drawable.hi_equaliser, onEqualiser)
        }
        Spacer(Modifier.height(12.dp))
        PageCard {
            SwitchRow("Even volume", "Same loudness for every song", even) { even = it; SoundPrefs.setEvenVolume(ctx, it) }
            SwitchRow("Skip silence", "Off during a party", skip) { skip = it; SoundPrefs.setSkipSilence(ctx, it) }
        }
        Spacer(Modifier.height(12.dp))
        PageCard {
            SwitchRow("Find lyrics online", "Only title and artist are sent", lyrics) { lyrics = it; SoundPrefs.setOnlineLyrics(ctx, it) }
        }
        Spacer(Modifier.height(14.dp))
        Text("Pauses when headphones are unplugged.", fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(24.dp))
    }
}

/** Connect a Navidrome / Subsonic music server; its songs then appear in Discover. */
@Composable
fun HomeServerScreen(onBack: () -> Unit, onOpenDiscover: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var login by remember { mutableStateOf(HomeServer.login(ctx)) }
    var url by remember { mutableStateOf("") }; var user by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        PageHeader("Home server", onBack)
        val l = login
        if (l != null) {
            PageCard { Text(l.url, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack, modifier = Modifier.padding(top = 8.dp)); Text("Connected as ${l.user}", fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(bottom = 8.dp)) }
            Spacer(Modifier.height(16.dp))
            PageButton("Open my songs", onOpenDiscover, Modifier.fillMaxWidth(), primary = true)
            Spacer(Modifier.height(10.dp))
            PageButton("Disconnect", { HomeServer.forget(ctx); login = null }, Modifier.fillMaxWidth())
        } else {
            Text("For Navidrome and Subsonic servers.", fontSize = 14.sp, lineHeight = 20.sp, color = GrayText)
            @Composable fun label(s: String) = Text(s, fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp, start = 2.dp))
            label("Address"); InputBox(url, { url = it; error = null }, "192.168.1.10:4533", enabled = !busy, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Uri))
            label("User name"); InputBox(user, { user = it; error = null }, "User name", enabled = !busy)
            label("Password"); InputBox(password, { password = it; error = null }, "Password", enabled = !busy, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password))
            error?.let { Text(it, fontSize = 14.sp, color = InkBlack, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(18.dp))
            PageButton(if (busy) "Connecting\u2026" else "Connect", {
                busy = true; error = null
                scope.launch { try { HomeServer.connect(ctx, url, user, password); password = ""; login = HomeServer.login(ctx) } catch (e: OnlineException) { error = e.message }; busy = false }
            }, Modifier.fillMaxWidth(), primary = true, enabled = !busy && url.isNotBlank() && user.isNotBlank() && password.isNotEmpty())
            Spacer(Modifier.height(12.dp))
            Text("Your password isn't stored. Away from home, use https://.", fontSize = 13.sp, lineHeight = 18.sp, color = GrayText)
        }
        Spacer(Modifier.height(24.dp))
    }
}
