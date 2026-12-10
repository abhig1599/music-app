package com.abhi.musicapp

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.abhi.musicapp.ui.screens.SettingsScreen
import com.abhi.musicapp.ui.theme.MusicAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Song Transitions is one choice, as in Apple Music: Off / Crossfade / AutoMix. Only Crossfade shows the
// duration slider. Fixture mode starts at Off and touches no persisted settings.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], instrumentedPackages = ["androidx.loader.content"], qualifiers = "w390dp-h844dp")
class TransitionSwitchesCoherenceTest {
    @get:Rule val rule = createComposeRule()

    private fun pick(label: String) = rule.onNodeWithTag("transition_$label").performScrollTo().performClick()

    @Test fun oneStyleAtATime() {
        rule.setContent { MusicAppTheme { SettingsScreen(onBack = {}, fixture = true, startExpanded = true) } }
        rule.waitForIdle()
        rule.onNode(hasText("Songs play one after another with no transition.")).assertExists()
        rule.onNode(hasText("Crossfade duration")).assertDoesNotExist()
        pick("Crossfade"); rule.waitForIdle()
        rule.onNode(hasText("The current song fades out while the next one fades in.")).assertExists()
        rule.onNode(hasText("Crossfade duration")).assertExists()
        pick("AutoMix"); rule.waitForIdle()
        rule.onNode(hasText("Albums played in order stay gapless", substring = true)).assertExists()
        rule.onNode(hasText("Crossfade duration")).assertDoesNotExist() // the slider belongs to Crossfade only
    }
}
