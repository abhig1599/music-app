package com.abhi.musicapp.ui

import android.content.Context
import android.os.SystemClock

/** Time the app has been open on screen, summed across sessions (Settings > Play Time). Stored on the phone only. */
object UsageTime {
    private const val PREFS = "music_app_prefs"
    private const val KEY = "usage_ms"
    private var since = 0L

    fun onForeground() { since = SystemClock.elapsedRealtime() }

    fun onBackground(ctx: Context) {
        if (since == 0L) return
        val add = SystemClock.elapsedRealtime() - since
        since = 0L
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putLong(KEY, p.getLong(KEY, 0L) + add.coerceAtLeast(0L)).apply()
    }

    /** Total so far, including the session in progress. */
    fun totalMs(ctx: Context): Long =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY, 0L) + if (since == 0L) 0L else SystemClock.elapsedRealtime() - since
}

/** "07H 27M" as in the Figma Play Time card. */
internal fun formatUsage(ms: Long): String {
    val m = ms / 60_000
    return "%02dH %02dM".format(m / 60, m % 60)
}
