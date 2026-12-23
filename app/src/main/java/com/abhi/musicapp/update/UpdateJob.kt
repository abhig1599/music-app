package com.abhi.musicapp.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.abhi.musicapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Looks for a new version twice a day while the app is closed, and says so once per version. */
class UpdateJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); private var work: Job? = null
    override fun onStartJob(p: JobParameters): Boolean { work = scope.launch { AppUpdater.newer()?.let { tell(applicationContext, it) }; jobFinished(p, false) }; return true }
    override fun onStopJob(p: JobParameters): Boolean { work?.cancel(); return true }

    companion object {
        private const val ID = 4212; private const val CHANNEL = "updates"; private const val TOLD = "update_told"
        fun plan(c: Context) {
            val s = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (s.getPendingJob(ID) == null) runCatching { s.schedule(JobInfo.Builder(ID, ComponentName(c, UpdateJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(12 * 3600_000L).build()) }
        }
        /** False when this version was announced before. A tap opens the app, where the update waits on Home. */
        internal fun tell(c: Context, a: AppUpdater.State.Available): Boolean {
            val p = c.getSharedPreferences("music_app_prefs", Context.MODE_PRIVATE); if (p.getString(TOLD, null) == a.version) return false
            val m = c.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) m.createNotificationChannel(NotificationChannel(CHANNEL, "New versions", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(c, 1, c.packageManager.getLaunchIntentForPackage(c.packageName), PendingIntent.FLAG_IMMUTABLE)
            m.notify(ID, NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.hi_update).setContentTitle("Just Music ${a.version} is here").setContentText(a.notes.firstOrNull() ?: "Tap to update").setAutoCancel(true).setContentIntent(open).build())
            p.edit().putString(TOLD, a.version).apply(); return true
        }
    }
}
