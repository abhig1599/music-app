package com.abhi.musicapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.abhi.musicapp.ui.theme.ThemeState.load(this)
        // Sleep timer: after the 10 s exit countdown, close the app task (playback was already paused).
        val seen = com.abhi.musicapp.playback.SleepTimer.exitRequests.value
        lifecycleScope.launch {
            com.abhi.musicapp.playback.SleepTimer.exitRequests.collect { if (it != seen) finishAndRemoveTask() }
        }
        setContent {
            MusicAppTheme {
                SystemBars()
                com.abhi.musicapp.ui.FitDesignWidth { AppNav() }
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
