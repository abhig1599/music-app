package com.abhi.musicapp.ui.quiet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.online.BringMusic
import com.abhi.musicapp.online.OnlineException
import com.abhi.musicapp.online.SyncedPlaylists
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.screens.openWeb
import com.abhi.musicapp.ui.theme.GrayText
import kotlinx.coroutines.launch

/** Playlists by link (kept in step) and liked songs by file. [onDone]: something came over; with the list, when it was only one. */
@Composable
fun BringSheet(onDismiss: () -> Unit, onDone: (com.abhi.musicapp.online.SyncedPlaylist?) -> Unit) = Sheet("Bring your music", "Spotify, YouTube Music, Apple Music", onDismiss) { BringBody(onDone) }

@Composable
internal fun BringBody(onDone: (com.abhi.musicapp.online.SyncedPlaylist?) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }; var step by remember { mutableStateOf<String?>(null) }; var problem by remember { mutableStateOf<String?>(null) }; var how by remember { mutableStateOf("") }
    fun came(l: List<com.abhi.musicapp.online.SyncedPlaylist>) { if (l.size > 1) Quiet.note = "${l.size} lists, ${l.sumOf { it.tracks.size }} songs"; onDone(l.singleOrNull()) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { u ->
        if (u.isNotEmpty() && step == null) { problem = null; step = "Reading the file\u2026"; scope.launch { try { came(BringMusic.files(ctx, u) { step = it }) } catch (e: OnlineException) { problem = e.message }; step = null } }
    }
    val links = remember(text) { BringMusic.links(text) }
    Column(Modifier.fillMaxWidth()) {
        Over("Playlists")
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text("New songs you add there arrive here by themselves.", fontSize = 14.sp, lineHeight = 20.sp, color = GrayText)
            Spacer(Modifier.height(14.dp))
            InputBox(text, { text = it; problem = null }, "Playlist links", fieldModifier = Modifier.testTag("bringField"))
            if (text.isNotBlank() && links.isEmpty()) Mono("no playlist link in that yet", Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(12.dp))
            PageButton(step ?: if (links.size > 1) "Bring ${links.size} playlists" else "Bring it here", { if (step == null) { problem = null; scope.launch {
                val got = ArrayList<com.abhi.musicapp.online.SyncedPlaylist>(); val bad = ArrayList<String>(); links.forEachIndexed { i, l -> step = if (links.size == 1) "Reading it\u2026" else "Reading ${i + 1} of ${links.size}\u2026"; try { got += SyncedPlaylists.sync(ctx, l) } catch (e: OnlineException) { bad += e.message.orEmpty() } }
                step = null; if (got.isNotEmpty()) came(got) else problem = bad.first() } } }, Modifier.fillMaxWidth().testTag("bringLinks"), primary = true, enabled = links.isNotEmpty() && step == null)
            problem?.let { Mono(it, Modifier.padding(top = 10.dp).testTag("bringProblem"), AccentText, lines = 4) }
        }
        Over("Liked songs")
        Text("These are private, so they come from a file.", fontSize = 14.sp, lineHeight = 20.sp, color = GrayText, modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 6.dp))
        Line("Choose the file", "", R.drawable.hi_folder) { pick.launch(arrayOf("*/*")) }
        Line("Get it from Spotify", if (how == "s") "" else "how?", R.drawable.hi_spotify, if (how == "s") "Ask for \u201CAccount data\u201D. Tap to open." else null, detailLines = 5) { if (how == "s") openWeb(ctx, "https://www.spotify.com/account/privacy/") else how = "s" }
        Line("Get it from YouTube Music", if (how == "y") "" else "how?", R.drawable.hi_youtube, if (how == "y") "Pick only \u201CYouTube Music\u201D. Tap to open." else null, detailLines = 5) { if (how == "y") openWeb(ctx, "https://takeout.google.com/") else how = "y" }
        Line("Get it from Apple Music", if (how == "a") "" else "how?", R.drawable.hi_apple, if (how == "a") "Ask for \u201CApple Media Services\u201D. Tap to open." else null, detailLines = 5) { if (how == "a") openWeb(ctx, "https://privacy.apple.com/") else how = "a" }
    }
}
