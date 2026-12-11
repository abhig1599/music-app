package com.abhi.musicapp

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.library.PlaylistStore
import com.abhi.musicapp.ui.screens.AddToPlaylistSheet
import com.abhi.musicapp.ui.theme.MusicAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Robolectric UI test: the shipped Add-to-playlist sheet writes to PlaylistStore. Not a device test. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class PlaylistUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun createPlaylistFromSheetPersistsSong() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        java.io.File(ctx.filesDir, "playlists.json").delete()
        var done = false
        rule.setContent { MusicAppTheme { AddToPlaylistSheet(songId = 7L) { done = true } } }
        rule.onNodeWithText("New playlist").performClick()
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("Gym")
        rule.onNodeWithText("Create & add").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Added to Gym").assertExists() // then the sheet closes on its own
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertEquals(true, done)
        val p = PlaylistStore(ctx).load().single()
        assertEquals("Gym", p.name)
        assertEquals(listOf(7L), p.songIds)
        assertEquals(true, done)
    }

    /** The name field must take focus (that is what opens the keyboard) when the sheet switches to New playlist. */
    @Test fun newPlaylistFieldTakesFocus() {
        rule.setContent { MusicAppTheme { AddToPlaylistSheet(songId = 7L) {} } }
        rule.onNodeWithText("New playlist").performClick()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).assertIsFocused()
    }

    /** The keyboard's Done key creates the playlist (the keyboard can hide the Create button). */
    @Test fun keyboardDoneCreatesPlaylist() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        java.io.File(ctx.filesDir, "playlists.json").delete()
        rule.setContent { MusicAppTheme { AddToPlaylistSheet(songId = 9L) {} } }
        rule.onNodeWithText("New playlist").performClick()
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("Run")
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performImeAction()
        rule.waitForIdle()
        assertEquals(listOf(9L), PlaylistStore(ctx).load().single { it.name == "Run" }.songIds)
    }
}
