package com.abhi.musicapp.library

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import java.time.LocalDate
import java.time.ZoneId

/** What the user made of the app ("Make it yours"). Read anywhere; [version] moves on every change so screens follow at once. */
object Mine {
    enum class Tab(val label: String) { NOW("home"), FIND("find"), MINE("mine"), MORE("more") }
    enum class Face(val label: String) { AUTO("auto"), PICTURE("picture"), LYRICS("lyrics"), DIAL("dial") }
    enum class Source(val label: String, val detail: String) {
        YOUTUBE("YouTube", "Nearly every released song, and the charts"), AUDIUS("Audius", "Free songs from independent artists"),
        ARCHIVE("Internet Archive", "Free albums, all downloadable"), PODCASTS("Podcasts", "Shows and episodes")
    }

    val version = mutableIntStateOf(0)
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("mine", Context.MODE_PRIVATE)
    private fun changed() { version.intValue++ }

    fun start(c: Context): Tab = Tab.entries.firstOrNull { it.name == p(c).getString("start", null) } ?: Tab.NOW
    fun setStart(c: Context, t: Tab) { p(c).edit().putString("start", t.name).apply(); changed() }
    fun face(c: Context): Face = Face.entries.firstOrNull { it.name == p(c).getString("face", null) } ?: Face.AUTO
    fun setFace(c: Context, f: Face) { p(c).edit().putString("face", f.name).apply(); changed() }
    /** Covers in lists are grey until their song plays, so colour means "this is on". */
    fun grey(c: Context) = p(c).getBoolean("grey", true)
    fun setGrey(c: Context, on: Boolean) { p(c).edit().putBoolean("grey", on).apply(); changed() }
    /** Charts listed in Find. */
    fun charts(c: Context) = p(c).getBoolean("charts", true)
    fun setCharts(c: Context, on: Boolean) { p(c).edit().putBoolean("charts", on).apply(); changed() }
    /** Whether YouTube songs show their video; if not, the cover stands in its place. */
    fun video(c: Context) = p(c).getBoolean("video", true)
    fun setVideo(c: Context, on: Boolean) { p(c).edit().putBoolean("video", on).apply(); changed() }
    fun uses(c: Context, s: Source) = p(c).getBoolean("source_" + s.name, true)
    fun setUses(c: Context, s: Source, on: Boolean) { p(c).edit().putBoolean("source_" + s.name, on).apply(); changed() }

    /** Artists whose new releases are listed when asked for: Apple's artist number to name. */
    fun followed(c: Context): Map<String, String> = p(c).getStringSet("followed", emptySet())!!.mapNotNull { it.split('|', limit = 2).takeIf { x -> x.size == 2 }?.let { x -> x[0] to x[1] } }.toMap()
    fun follow(c: Context, id: String, name: String, on: Boolean) {
        val m = followed(c).toMutableMap(); if (on) m[id] = name else m.remove(id)
        p(c).edit().putStringSet("followed", m.map { "${it.key}|${it.value}" }.toSet()).apply(); changed()
    }
}

/**
 * Twenty songs for today, chosen on the phone from what the user plays: favourites that haven't been heard in the last two
 * days come first, some songs not played for long are mixed in, and no artist appears more than three times. The same day
 * always gives the same list, so there is nothing to refresh.
 */
object YourMix {
    const val SIZE = 20
    fun pick(songs: List<Song>, listens: List<ListenLog.Listen>, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault(), n: Int = SIZE): List<Song> {
        if (songs.size < 5) return emptyList()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli(); val day = 86_400_000L
        val byId = listens.filter { it.at < start }.groupBy { it.id } // only days before today: the list doesn't move while it is played
        val random = java.util.Random(today.toEpochDay())
        val scored = songs.distinctBy { it.id }.filter { it.durationMs == 0L || it.durationMs in 60_000L..900_000L }.map { s ->
            val l = byId[s.id].orEmpty(); val last = l.maxOfOrNull { it.at } ?: 0L
            val love = kotlin.math.ln(1.0 + l.count { it.at > start - 90 * day }); val fresh = if (last > start - 2 * day) 0.25 else 1.0
            s to (0.35 + love) * fresh * (0.5 + random.nextDouble())
        }.sortedByDescending { it.second }
        val used = HashMap<String, Int>(); val out = ArrayList<Song>()
        for ((s, _) in scored) { val a = s.artist.trim().lowercase(); if (a.isNotEmpty() && (used[a] ?: 0) >= 3) continue; used[a] = (used[a] ?: 0) + 1; out += s; if (out.size == n) break }
        return out.shuffled(random)
    }
}
