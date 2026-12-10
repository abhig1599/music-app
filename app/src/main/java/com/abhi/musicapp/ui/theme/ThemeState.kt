package com.abhi.musicapp.ui.theme

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * App-wide theme selection. Ink (dark) is the default since 2026-12-11; Light is the exact Figma palette.
 * The choice is kept across launches.
 */
object ThemeState {
    enum class Mode { LIGHT, DARK, SYSTEM }
    var mode = mutableStateOf(Mode.DARK)
    var accent = mutableStateOf(androidx.compose.ui.graphics.Color(0xFFFF6603))

    private const val PREFS = "music_app_prefs"
    private const val KEY_MODE = "theme_mode"

    /** Read the saved mode. Call once before the first frame. */
    fun load(ctx: Context) {
        val saved = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, null) ?: return
        Mode.entries.firstOrNull { it.name == saved }?.let { mode.value = it }
    }

    fun setMode(ctx: Context, m: Mode) {
        mode.value = m
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, m.name).apply()
    }
}
