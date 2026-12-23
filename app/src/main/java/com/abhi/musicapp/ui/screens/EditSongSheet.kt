package com.abhi.musicapp.ui.screens

import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.library.SongDetails
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.components.InputBox
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Panel
import com.abhi.musicapp.ui.theme.Scrim
import com.abhi.musicapp.ui.theme.SheetFill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Correct a song's title, artist and album. MP3 files are changed too (Android asks first); other files change in this app only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSongSheet(song: Song, onDone: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetFill, tonalElevation = 0.dp, scrimColor = Scrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Panel)) }) { EditSongForm(song, onDone) }
}

@Composable
internal fun EditSongForm(song: Song, onDone: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist) }
    var album by remember { mutableStateOf(song.album) }
    var busy by remember { mutableStateOf(false) }
    val mp3 = remember { runCatching { ctx.contentResolver.getType(song.uri) }.getOrNull() == "audio/mpeg" }
    fun fix() = SongDetails.Fix(title.trim(), artist.trim(), album.trim())
    fun finish(msg: String) { android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show(); onDone() }
    fun writeFile() { busy = true; scope.launch {
        val r = withContext(Dispatchers.IO) { SongDetails.writeToFile(ctx, song.uri, fix()) }
        finish(if (r == SongDetails.Written.FILE) "Saved in the song file" else "Saved in this app. The file wasn't changed.")
    } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) writeFile() else finish("Saved in this app. The file wasn't changed.")
    }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
        Text("Edit details", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = InkBlack)
        @Composable fun field(label: String, v: String, hint: String, set: (String) -> Unit) {
            Text(label, fontSize = 13.sp, color = GrayText, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 2.dp)); InputBox(v, set, hint, enabled = !busy)
        }
        field("Title", title, "Song title") { title = it }
        field("Artist", artist, "Artist") { artist = it }
        field("Album", album, "Album") { album = it }
        Spacer(Modifier.height(12.dp))
        Text(if (mp3) "Changes the file too" else "Changes in this app only", fontSize = 13.sp, lineHeight = 18.sp, color = GrayText)
        Spacer(Modifier.height(16.dp))
        PageButton(if (busy) "Saving\u2026" else "Save", {
            SongDetails.save(ctx, song.id, fix())
            when {
                !mp3 -> finish("Saved in this app")
                // Rewriting a file while it plays would make the sound skip.
                PlayerManager.state.value.mediaId == song.id -> finish("Saved in this app. The file wasn't changed because the song is playing.")
                Build.VERSION.SDK_INT >= 30 -> runCatching { ask.launch(IntentSenderRequest.Builder(MediaStore.createWriteRequest(ctx.contentResolver, listOf(song.uri)).intentSender).build()) }
                    .onFailure { finish("Saved in this app. The file wasn't changed.") }
                else -> writeFile()
            }
        }, Modifier.fillMaxWidth(), primary = true, enabled = title.isNotBlank() && !busy)
    }
}
