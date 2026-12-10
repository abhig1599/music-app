package com.abhi.musicapp.analysis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log

/**
 * Debug builds only: `adb shell am broadcast -a com.abhi.musicapp.DEBUG_BEATS [--el id <mediaId>]` decodes the head and
 * tail windows of a song (or the first five in the library) and logs what the beat analysis sees (tag BeatProbe).
 * Used to find why AutoMix falls back on a real phone. Never registered in release builds.
 */
object BeatProbe {
    const val ACTION = "com.abhi.musicapp.DEBUG_BEATS"

    fun register(ctx: Context): BroadcastReceiver? {
        if (!com.abhi.musicapp.BuildConfig.DEBUG) return null
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val id = i.getLongExtra("id", -1L)
                Thread {
                    val songs = com.abhi.musicapp.library.LibraryRepository.querySongs(c)
                    val pick = if (id >= 0) songs.filter { it.id == id } else songs.take(5)
                    for (s in pick) probe(c, s)
                    Log.i("BeatProbe", "done (${pick.size} songs)")
                }.start()
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, r, IntentFilter(ACTION), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        return r
    }

    private fun probe(c: Context, s: com.abhi.musicapp.library.Song) {
        for ((label, start) in listOf("head" to 0L, "tail" to (s.durationMs - TempoCache.MAX_SECONDS * 1000L).coerceAtLeast(0))) {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val w = TempoCache.decodeWindow(c, s.uri, start)
            if (w == null) { Log.i("BeatProbe", "${s.id} '${s.title.take(30)}' $label: no window"); continue }
            val tempo = TempoAnalyzer.analyze(w.samples, w.sampleRate)
            var reason = ""
            BeatGridAnalyzer.why = { reason = it }
            val grid = BeatGridAnalyzer.analyze(w.samples, w.sampleRate)
            BeatGridAnalyzer.why = null
            Log.i("BeatProbe", "${s.id} '${s.title.take(30)}' $label: ${w.samples.size / w.sampleRate}s @${w.sampleRate}Hz " +
                "tempo=${tempo.bpm}/${"%.2f".format(tempo.confidence)} grid beats=${grid.timesSeconds.size} conf=${"%.2f".format(grid.confidence)} bpm=${grid.bpm} " +
                "(${android.os.SystemClock.elapsedRealtime() - t0} ms) $reason")
        }
    }
}
