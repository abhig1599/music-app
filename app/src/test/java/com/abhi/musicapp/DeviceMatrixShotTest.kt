package com.abhi.musicapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.abhi.musicapp.ui.FitDesignWidth
import com.abhi.musicapp.ui.theme.MusicAppTheme
import com.abhi.musicapp.ui.theme.ThemeState
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The main screens rendered on a spread of real phone shapes (screen size and density), with large text and in both
 * themes, to catch clipping, overlap and cramped layouts. Test renders with fixture data, not phone screenshots.
 * Output: build/outputs/roborazzi/device_<phone>_<screen>.png
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], instrumentedPackages = ["androidx.loader.content"])
class DeviceMatrixShotTest(private val phone: String, private val qualifiers: String, private val fontScale: Float, private val dark: Boolean) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun phones() = listOf(
            arrayOf("small_320", "w320dp-h640dp-hdpi", 1f, false),        // compact budget phone (Galaxy A0x, Moto E)
            arrayOf("android_360", "w360dp-h800dp-xhdpi", 1f, true),       // the most common Android width
            arrayOf("samsung_384", "w384dp-h832dp-xxhdpi", 1f, false),     // Galaxy S2x
            arrayOf("pixel_412", "w412dp-h915dp-xxhdpi", 1f, true),        // Pixel 7/8/9
            arrayOf("big_480", "w480dp-h1040dp-xxhdpi", 1f, false),        // large phone / foldable cover
            arrayOf("fold_673", "w673dp-h841dp-xxhdpi", 1f, true),         // foldable opened (app stays portrait)
            arrayOf("bigtext_360", "w360dp-h800dp-xhdpi", 1.3f, false),    // 360dp with large text
        )
    }

    @get:Rule val rule = createComposeRule()

    @After fun resetTheme() { ThemeState.mode.value = ThemeState.Mode.LIGHT }

    private val track = com.abhi.musicapp.playback.PlayerUiState(
        title = "Tera Naam Japdi Phiran - Full Song", isPlaying = true, positionMs = 61_000L, durationMs = 190_000L, hasTrack = true)

    private fun shot(screen: String, tallerBy: Int = 0, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (tallerBy == 0) qualifiers else qualifiers.replace(Regex("""-h(\d+)dp""")) { "-h${it.groupValues[1].toInt() + tallerBy}dp" })
        RuntimeEnvironment.setFontScale(fontScale)
        ThemeState.mode.value = if (dark) ThemeState.Mode.DARK else ThemeState.Mode.LIGHT
        rule.setContent {
            FitDesignWidth { MusicAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }
        }
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
        rule.captureShot("build/outputs/roborazzi/device_${phone}_$screen.png")
    }

    @Test fun home() = shot("home") { com.abhi.musicapp.ui.screens.HomeScreen({}, {}, {}, {}, {}, {}, fixture = track) }
    @Test fun player() = shot("player") { com.abhi.musicapp.ui.screens.PlayerScreen(onBack = {}, fixture = track) }
    @Test fun downloads() = shot("downloads") { com.abhi.musicapp.ui.screens.DownloadsScreen(onBack = {}, fixture = com.abhi.musicapp.ui.screens.DlFixture.Songs) }
    @Test fun search() = shot("search") { com.abhi.musicapp.ui.screens.SearchScreen(onBack = {}, fixture = com.abhi.musicapp.ui.screens.SearchFixture.Recommendations) }
    @Test fun settings() = shot("settings", tallerBy = 600) { com.abhi.musicapp.ui.screens.SettingsScreen(onBack = {}, fixture = true) }
    @Test fun onboarding() = shot("onboarding") { com.abhi.musicapp.ui.screens.OnboardingScreen(onDone = {}, initialStep = 2) }
}
