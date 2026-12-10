package com.abhi.musicapp.playback

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings

/** The phone's own sound mode, as in the system quick settings. */
enum class SoundMode { RING, VIBRATE, SILENT, DND }

/**
 * Reads and switches the phone's ring / vibrate / silent / Do Not Disturb mode. Media playback is not affected by
 * any of them. Silent and Do Not Disturb need the user to grant this app "Do Not Disturb access" once; until then
 * [set] opens that system page and returns false.
 */
object SoundModes {
    fun current(ctx: Context): SoundMode {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return SoundMode.DND
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (am.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> SoundMode.VIBRATE
            AudioManager.RINGER_MODE_SILENT -> SoundMode.SILENT
            else -> SoundMode.RING
        }
    }

    fun hasAccess(ctx: Context): Boolean =
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted

    /** True if the mode was applied; false if access had to be requested first (the settings page is opened). */
    fun set(ctx: Context, mode: SoundMode): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val needsAccess = mode == SoundMode.SILENT || mode == SoundMode.DND ||
            current(ctx) == SoundMode.DND || am.ringerMode == AudioManager.RINGER_MODE_SILENT
        if (needsAccess && !nm.isNotificationPolicyAccessGranted) {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return false
        }
        return runCatching {
            if (mode == SoundMode.DND) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else {
                if (nm.isNotificationPolicyAccessGranted && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL)
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                am.ringerMode = when (mode) {
                    SoundMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
                    SoundMode.SILENT -> AudioManager.RINGER_MODE_SILENT
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
            }
            true
        }.getOrDefault(false)
    }
}
