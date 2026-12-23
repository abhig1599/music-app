package com.abhi.musicapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.abhi.musicapp.ui.AppNav
import com.abhi.musicapp.ui.theme.MusicAppTheme

class MainActivity : ComponentActivity() {
    override fun onStop() {
        com.abhi.musicapp.ui.UsageTime.onBackground(this)
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        com.abhi.musicapp.ui.UsageTime.onForeground()
        // A newer GitHub build shows as "Update available" on Home without the user asking (first launch, then hourly).
        com.abhi.musicapp.update.AppUpdater.check(this)
    }

    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); setIntent(intent); shared(intent) }

    /** "Share" in another app: a link (or some words) to look up. */
    private fun shared(i: android.content.Intent?) {
        if (i?.action != android.content.Intent.ACTION_SEND) return
        val t = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty().take(500); if (t.isEmpty()) return
        com.abhi.musicapp.ui.quiet.Quiet.incoming = Regex("""https?://\S+""").find(t)?.value ?: t.lines().first()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.abhi.musicapp.ui.theme.ThemeState.load(this)
        // Sleep timer: after the 10 s exit countdown, close the app task (playback was already paused).
        val seen = com.abhi.musicapp.playback.SleepTimer.exitRequests.value
        lifecycleScope.launch {
            com.abhi.musicapp.playback.SleepTimer.exitRequests.collect { if (it != seen) finishAndRemoveTask() }
        }
        // The animated splash plays on a fresh launch only (not on rotation or when the app is restored).
        val firstLaunch = savedInstanceState == null
        if (firstLaunch) shared(intent)
        setContent {
            MusicAppTheme {
                SystemBars()
                com.abhi.musicapp.ui.FitDesignWidth {
                    var splash by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(firstLaunch) }
                    com.abhi.musicapp.ui.screens.SplashGate.showing.value = splash
                    // On a fresh launch the app is composed during the splash's held pose, not under the moving part.
                    var appReady by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(!firstLaunch) }
                    androidx.compose.foundation.layout.Box {
                        if (appReady) AppNav()
                        androidx.compose.animation.AnimatedVisibility(
                            visible = splash,
                            enter = androidx.compose.animation.EnterTransition.None,
                            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(240)),
                        ) { com.abhi.musicapp.ui.screens.SplashScreen(onMeet = { appReady = true }, onDone = { appReady = true; splash = false }) }
                    }
                }
            }
        }
    }
}

/** Paint the status and navigation bars with the palette ground and pick icon colours that stay readable on it. */
@androidx.compose.runtime.Composable
private fun SystemBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    val p = com.abhi.musicapp.ui.theme.Palette
    if (view.isInEditMode) return
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val argb = android.graphics.Color.argb((p.bg.alpha * 255).toInt(), (p.bg.red * 255).toInt(), (p.bg.green * 255).toInt(), (p.bg.blue * 255).toInt())
        @Suppress("DEPRECATION") run { window.statusBarColor = argb; window.navigationBarColor = argb }
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(argb))
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !p.isDark
            isAppearanceLightNavigationBars = !p.isDark
        }
    }
}
