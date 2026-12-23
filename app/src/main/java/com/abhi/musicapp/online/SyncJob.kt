package com.abhi.musicapp.online

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Brings the synced playlists up to date a few times a day, also while the app is closed. Android picks the moment; it needs internet. */
class SyncJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); private var work: Job? = null
    override fun onStartJob(p: JobParameters): Boolean { work = scope.launch { SyncedPlaylists.refreshStale(applicationContext, SyncedPlaylists.CLOSED_MS); jobFinished(p, false) }; return true }
    override fun onStopJob(p: JobParameters): Boolean { work?.cancel(); return true }

    companion object {
        private const val ID = 4211
        /** Asked for while there is a playlist to keep in step, and taken back when the last one is gone. */
        fun plan(c: Context) {
            val s = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (SyncedPlaylists.load(c).none { SyncedPlaylists.live(it) }) { s.cancel(ID); return }
            if (s.getPendingJob(ID) == null) runCatching { s.schedule(JobInfo.Builder(ID, ComponentName(c, SyncJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(SyncedPlaylists.CLOSED_MS).build()) }
        }
    }
}
