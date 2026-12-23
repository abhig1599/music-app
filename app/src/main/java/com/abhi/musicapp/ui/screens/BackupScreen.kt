package com.abhi.musicapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.R
import com.abhi.musicapp.library.Backup
import com.abhi.musicapp.ui.components.PageButton
import com.abhi.musicapp.ui.components.PageCard
import com.abhi.musicapp.ui.components.PageHeader
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One file with playlists, saved songs, listening history and settings. The user picks where it goes: the phone, Drive or anywhere else. */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) { busy = true; scope.launch {
            note = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.create(ctx).toByteArray()) }; "Backup saved." }.getOrDefault("The backup couldn't be saved there. Try another place.") }
            busy = false
        } }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { busy = true; scope.launch {
            note = withContext(Dispatchers.IO) { try {
                val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                val r = Backup.restore(ctx, text)
                com.abhi.musicapp.playback.SoundProcessor.evenVolume = com.abhi.musicapp.playback.SoundPrefs.evenVolume(ctx)
                com.abhi.musicapp.playback.HeadphoneSound.reload(ctx)
                "Restored ${r.playlists} playlists with ${r.songsFound} songs." + (if (r.songsMissing > 0) " ${r.songsMissing} songs aren't on this phone. Copy them over, then restore again." else "") + " Theme changes show after the app restarts."
            } catch (e: IllegalArgumentException) { e.message ?: "This file can't be read." } catch (e: Exception) { "This file can't be read." } }
            busy = false
        } }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        PageHeader("Backup", onBack)
        PageCard {
            Spacer(Modifier.height(8.dp))
            Text("What's in it", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack)
            Text("Playlists, history and settings", fontSize = 14.sp, lineHeight = 20.sp, color = GrayText)
            Spacer(Modifier.height(12.dp))
            Text("What isn't", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkBlack)
            Text("Song files, passwords and keys", fontSize = 14.sp, lineHeight = 20.sp, color = GrayText)
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(18.dp))
        PageButton(if (busy) "Working\u2026" else "Save a backup", { save.launch("just-music-backup-${java.time.LocalDate.now()}.json") }, Modifier.fillMaxWidth(), primary = true, enabled = !busy, icon = R.drawable.hi_backup)
        Spacer(Modifier.height(10.dp))
        PageButton("Restore from a file", { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, Modifier.fillMaxWidth(), enabled = !busy)
        Spacer(Modifier.height(14.dp))
        Text(note ?: "Restoring never removes anything.", fontSize = 14.sp, lineHeight = 20.sp, color = if (note != null) InkBlack else GrayText)
        Spacer(Modifier.height(24.dp))
    }
}
