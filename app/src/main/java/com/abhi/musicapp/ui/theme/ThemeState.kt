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
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("accent", 0).takeIf { it != 0 }?.let { accent.value = androidx.compose.ui.graphics.Color(it) }
        val saved = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, null) ?: return
        Mode.entries.firstOrNull { it.name == saved }?.let { mode.value = it }
    }

    fun setMode(ctx: Context, m: Mode) {
        mode.value = m
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, m.name).apply()
    }

    fun setAccent(ctx: Context, c: androidx.compose.ui.graphics.Color) {
        accent.value = c
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("accent", android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())).apply()
    }
}
