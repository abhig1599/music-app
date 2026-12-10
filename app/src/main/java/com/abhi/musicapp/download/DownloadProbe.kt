package com.abhi.musicapp.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug builds only: `adb shell am broadcast -a com.abhi.musicapp.DEBUG_DOWNLOAD --es url <link>` starts the engine,
 * reads the link and downloads its first song into the app cache, logs the result (tag DownloadProbe) and deletes the
 * file. Nothing is added to the library or playlists.
 */
object DownloadProbe {
    fun register(ctx: Context): BroadcastReceiver? {
        if (!com.abhi.musicapp.BuildConfig.DEBUG) return null
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val url = i.getStringExtra("url") ?: return
                CoroutineScope(Dispatchers.IO).launch {
                    val t0 = System.currentTimeMillis()
                    try {
                        val e = DownloadEngine.current
                        e.prepare(c); Log.i("DownloadProbe", "engine ready in ${System.currentTimeMillis() - t0} ms")
                        val pl = e.inspect(c, url); Log.i("DownloadProbe", "inspect: '${pl.title}' ${pl.tracks.size} tracks; first='${pl.tracks.first().title}' by '${pl.tracks.first().artist}'")
                        val dir = java.io.File(c.cacheDir, "probe")
                        var last = -10
                        val f = e.download(c, pl.tracks.first(), dir, true) { p -> val pct = (p * 100).toInt(); if (pct >= last + 25) { last = pct; Log.i("DownloadProbe", "progress $pct%") } }
                        Log.i("DownloadProbe", "downloaded ${f.audio.name} ${f.audio.length() / 1024} KB, lyrics=${f.lyricsLrc?.lines()?.size ?: 0} lines, total ${System.currentTimeMillis() - t0} ms")
                        dir.deleteRecursively()
                    } catch (e: Throwable) { Log.w("DownloadProbe", "failed: ${e.javaClass.simpleName}: ${e.message}") }
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, r, IntentFilter("com.abhi.musicapp.DEBUG_DOWNLOAD"), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        return r
    }
}
