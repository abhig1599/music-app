package com.abhi.musicapp.party

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/**
 * Debug builds only: `adb shell am broadcast -a com.abhi.musicapp.DEBUG_PARTY_SEEK --el toEndMs 10000` puts the playing
 * song that far from its end, to test Group play across song changes and crossfades without waiting for a whole song.
 * Never registered in release builds.
 */
object PartyProbe {
    const val ACTION = "com.abhi.musicapp.DEBUG_PARTY_SEEK"

    fun register(ctx: Context): BroadcastReceiver? {
        if (!com.abhi.musicapp.BuildConfig.DEBUG) return null
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val p = com.abhi.musicapp.playback.PlaybackService.exo ?: return
                val toEnd = i.getLongExtra("toEndMs", 10_000L)
                if (p.duration > 0) p.seekTo((p.duration - toEnd).coerceAtLeast(0L))
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, r, IntentFilter(ACTION), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        return r
    }
}
