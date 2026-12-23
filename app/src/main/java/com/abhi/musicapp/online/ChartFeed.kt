package com.abhi.musicapp.online

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The lists on the online Home. Charts are kept on the phone for [FRESH_MS], so Home opens with songs at once and shows the
 * last ones even without internet. Loading goes on when the page is left: a chart started from its first songs grows into
 * the full hundred while it plays.
 */
object ChartFeed {
    data class Feed(val tracks: List<OnlineTrack> = emptyList(), val collections: List<OnlineCollection> = emptyList(), val loading: Boolean = true, val error: String? = null) {
        val empty get() = tracks.isEmpty() && collections.isEmpty()
    }
    /** One chip on the online Home: a chart, or the first page of one kind of free music ([more] is its tab in Discover). */
    data class Topic(val label: String, val chart: Charts.Chart? = null, val more: String? = null)

    private const val FRESH_MS = 8 * 3600_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val feeds = HashMap<String, MutableStateFlow<Feed>>(); private val jobs = HashMap<String, Job>(); private val loadedAt = HashMap<String, Long>()

    fun topics(cc: String): List<Topic> = Charts.forCountry(cc).map { Topic(it.label, it) } + listOf(Topic("Free", more = "SONGS"), Topic("Albums", more = "ALBUMS"), Topic("Podcasts", more = "PODCASTS"))
    fun title(cc: String) = when (cc) { "in" -> "Top 100 India"; "us" -> "Top 100 USA"; else -> "Top 100" }

    /** Main thread. Starts loading when there is nothing fresh; [again] asks anew. */
    fun of(ctx: Context, t: Topic, cc: String, again: Boolean = false): StateFlow<Feed> {
        val c = ctx.applicationContext; val key = "$cc-${t.label}"
        val f = feeds.getOrPut(key) { MutableStateFlow(Feed()) }
        val fresh = System.currentTimeMillis() - (loadedAt[key] ?: 0L) < FRESH_MS && !f.value.empty && f.value.error == null
        if (jobs[key]?.isActive == true || fresh && !again) return f
        f.value = f.value.copy(loading = true, error = null)
        jobs[key] = scope.launch {
            val kept = if (t.chart != null && f.value.empty) withContext(Dispatchers.IO) { read(c, key) } else null
            if (kept != null) {
                OnlineTracks.remember(kept.second); f.value = Feed(kept.second)
                if (!again && System.currentTimeMillis() - kept.first < FRESH_MS) { loadedAt[key] = kept.first; f.value = Feed(kept.second, loading = false); return@launch }
            }
            try {
                val r = when {
                    t.chart != null -> Feed(Charts.songs(c, t.chart, cc) { first -> if (f.value.empty) { OnlineTracks.remember(first); f.value = Feed(first) } })
                    t.more == "SONGS" -> Feed(Audius.trending(null))
                    t.more == "ALBUMS" -> Feed(collections = InternetArchive.albums(""))
                    else -> Feed(collections = Podcasts.shows("Music"))
                }
                OnlineTracks.remember(r.tracks)
                // Only the quick first page came back (the full list couldn't be read): show it, but ask again next time.
                val whole = t.chart?.list == null || r.tracks.size > 15
                if (whole) { loadedAt[key] = System.currentTimeMillis(); if (t.chart != null) withContext(Dispatchers.IO) { write(c, key, r.tracks) } }
                f.value = if (!whole && f.value.tracks.size > r.tracks.size) f.value.copy(loading = false) else r.copy(loading = false)
                VideoQueue.grow(r.tracks)
            } catch (e: OnlineException) { f.value = f.value.copy(loading = false, error = e.message) }
        }
        return f
    }

    /** First covers of the charts kept on the phone, by chart name. Asks nobody. */
    suspend fun covers(c: Context, cc: String): Map<String, String> = withContext(Dispatchers.IO) { topics(cc).filter { it.chart != null }.mapNotNull { t -> read(c.applicationContext, "$cc-${t.label}")?.second?.firstNotNullOfOrNull { it.artUrl }?.let { t.label to it } }.toMap() }

    private fun file(c: Context, key: String) = File(File(c.cacheDir, "charts").apply { mkdirs() }, key.replace(Regex("[^A-Za-z0-9-]"), "_") + ".json")
    internal fun write(c: Context, key: String, l: List<OnlineTrack>) { runCatching { file(c, key).writeText(JSONObject().put("at", System.currentTimeMillis()).put("s", JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }).toString()) } }
    internal fun read(c: Context, key: String): Pair<Long, List<OnlineTrack>>? = runCatching {
        val o = JSONObject(file(c, key).readText()); val a = o.getJSONArray("s")
        o.getLong("at") to (0 until a.length()).mapNotNull { onlineTrackFrom(a.getJSONObject(it)) }
    }.getOrNull()?.takeIf { it.second.isNotEmpty() }
}
