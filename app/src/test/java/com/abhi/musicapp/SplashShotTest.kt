package com.abhi.musicapp

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.abhi.musicapp.ui.screens.SplashFrame
import com.abhi.musicapp.ui.theme.MusicAppTheme
import com.abhi.musicapp.ui.theme.ThemeState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(org.robolectric.RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h844dp-xxhdpi")
class SplashShotTest {
    @get:Rule val rule = createComposeRule()

    private fun shot(name: String, dark: Boolean, travel: Float, spin: Float) {
        ThemeState.mode.value = if (dark) ThemeState.Mode.DARK else ThemeState.Mode.LIGHT
        rule.setContent { MusicAppTheme { SplashFrame(travel, spin) } }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun lightFinal() = shot("splash_light_final", false, 1f, 0f)
    @Test fun lightMid() = shot("splash_light_mid", false, 0.55f, 120f)
    @Test fun darkFinal() = shot("splash_dark_final", true, 1f, 0f)
}

@RunWith(org.robolectric.RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h844dp-xxhdpi")
class OnboardingOverSplashShotTest {
    @get:Rule val rule = createComposeRule()
    private fun shot(name: String, dark: Boolean, step: Int) {
        ThemeState.mode.value = if (dark) ThemeState.Mode.DARK else ThemeState.Mode.LIGHT
        rule.setContent { MusicAppTheme { com.abhi.musicapp.ui.screens.OnboardingScreen(onDone = {}, initialStep = step) } }
        rule.mainClock.advanceTimeBy(2000)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }
    @Test fun permissionsLight() = shot("onboarding_permissions_light", false, 2)
    @Test fun permissionsDark() = shot("onboarding_permissions_dark", true, 2)
    @Test fun readerLight() = shot("onboarding_reader_light", false, 3)
    @Test fun languageDark() = shot("onboarding_language_dark", true, 1)
}
