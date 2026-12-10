package com.abhi.musicapp.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * Keeps the download queue running with the screen off or the app in the background, with one progress
 * notification ("Downloading 3 of 12"). Stops itself when the queue is empty or paused.
 */
class DownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        ServiceCompat.startForeground(this, NOTE_ID, note(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        DownloadCenter.runQueue(applicationContext,
            onChange = { getSystemService(NotificationManager::class.java).notify(NOTE_ID, note()) },
            onIdle = { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() })
        return START_NOT_STICKY
    }

    private fun note(): android.app.Notification {
        val jobs = DownloadCenter.jobs.value
        val total = jobs.size
        val done = jobs.count { it.status == DownloadJob.Status.DONE }
        val cur = jobs.firstOrNull { it.status == DownloadJob.Status.DOWNLOADING }
        val open = PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${(done + 1).coerceAtMost(total)} of $total")
            .setContentText(cur?.title ?: "Preparing")
            .setProgress(100, ((cur?.progress ?: 0f) * 100).toInt(), cur == null)
            .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTE_ID = 4207
        fun start(ctx: Context) {
            val i = Intent(ctx, DownloadService::class.java)
            runCatching { androidx.core.content.ContextCompat.startForegroundService(ctx, i) }
        }
    }
}
