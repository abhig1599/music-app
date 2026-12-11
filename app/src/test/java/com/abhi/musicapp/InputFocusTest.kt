package com.abhi.musicapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.ui.theme.MusicAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Text inputs must take focus (that is what opens the keyboard) and must accept a tap anywhere on their box,
 * not only on the thin line of text. Robolectric checks of focus; the keyboard itself is checked on the phone.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp")
class InputFocusTest {
    @get:Rule val rule = createComposeRule()

    private fun field() = rule.onNode(hasSetTextAction())

    /** Tap near the top edge of the field's box, where the old one-line field did not reach. */
    private fun tapTopEdge() = field().performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, 4f)) }

    @Test fun newPlaylistFieldFillsItsBoxAndTakesFocusFromAnEdgeTap() {
        rule.setContent { MusicAppTheme { com.abhi.musicapp.ui.screens.AddToPlaylistSheet(songId = 7L) {} } }
        rule.onNodeWithText("New playlist").performClick()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue(field().getUnclippedBoundsInRoot().height >= 44.dp)
        tapTopEdge(); rule.waitForIdle()
        field().assertIsFocused()
    }

    @Test fun readerFieldFillsItsBoxAndTakesFocus() {
        rule.setContent { MusicAppTheme { var v by remember { mutableStateOf("") }; com.abhi.musicapp.ui.screens.ReaderField(v, { v = it }, "API key") } }
        assertTrue(field().getUnclippedBoundsInRoot().height >= 44.dp)
        tapTopEdge(); rule.waitForIdle()
        field().assertIsFocused()
    }

    @Test fun customSleepFieldsFillTheirBoxesAndTakeFocus() {
        rule.setContent { MusicAppTheme { com.abhi.musicapp.ui.screens.CustomSleepSheet(onDismiss = {}, onBack = {}) } }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        val hours = rule.onAllNodes(hasSetTextAction())[0]
        assertTrue(hours.getUnclippedBoundsInRoot().height >= 50.dp)
        hours.performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, 4f)) }; rule.waitForIdle()
        hours.assertIsFocused()
    }

    @Test fun appIsLockedToPortrait() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = ctx.packageManager.getActivityInfo(android.content.ComponentName(ctx, MainActivity::class.java), 0)
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
    }
}
