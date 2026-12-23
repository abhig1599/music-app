package com.abhi.musicapp.library

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What was listened to and for how long, for the "Your listening" page. Kept only on this phone. A song counts once
 * 30 seconds of it were really heard: pauses and seeking add nothing.
 */
object ListenLog {
    data class Listen(val at: Long, val id: Long, val title: String, val artist: String, val ms: Long)
    private const val MIN_MS = 30_000L
    private fun file(c: Context) = File(c.applicationContext.filesDir, "listens.jsonl")
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

    private var id = -1L; private var title = ""; private var artist = ""; private var heard = 0L; private var last = 0L

    /** Called about once a second by the player with what it is doing. [now] is a clock that never jumps. */
    fun tick(c: Context, now: Long, playing: Boolean, songId: Long, songTitle: String, songArtist: String) {
        if (songId != id) { flush(c); id = songId; title = songTitle; artist = songArtist; last = 0L }
        if (playing && last > 0L) heard += (now - last).coerceIn(0L, 3_000L)
        last = if (playing) now else 0L
    }

    /** Writes the song being heard (at a song change, or when the player closes). */
    fun flush(c: Context) {
        val l = Listen(System.currentTimeMillis(), id, title, artist, heard); heard = 0L
        if (l.ms < MIN_MS || l.title.isBlank()) return
        io.execute { runCatching { file(c).appendText(line(l) + "\n") } }
    }

    internal fun line(l: Listen) = JSONObject().put("at", l.at).put("id", l.id).put("t", l.title).put("a", l.artist).put("ms", l.ms).toString()

    fun load(c: Context): List<Listen> = runCatching { parse(file(c).readLines()) }.getOrDefault(emptyList())
    fun raw(c: Context): String = runCatching { file(c).readText() }.getOrDefault("")
    fun restore(c: Context, text: String) { file(c).writeText(text) }

    internal fun parse(lines: List<String>): List<Listen> = lines.mapNotNull { s ->
        runCatching { val o = JSONObject(s); Listen(o.getLong("at"), o.getLong("id"), o.getString("t"), o.optString("a"), o.getLong("ms")) }.getOrNull()
    }

    enum class Range(val label: String, val days: Int) { WEEK("Week", 7), MONTH("Month", 30), YEAR("Year", 365), ALL("All time", 0) }
    data class Top(val id: Long, val name: String, val detail: String, val plays: Int, val ms: Long)
    data class Stats(val totalMs: Long, val plays: Int, val songs: Int, val artists: Int, val topSongs: List<Top>, val topArtists: List<Top>,
        /** Listening per bar, oldest first: the last 7 days, 30 days, or 12 months. */
        val bars: List<Pair<String, Long>>)

    fun stats(all: List<Listen>, range: Range, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Stats {
        fun day(l: Listen) = Instant.ofEpochMilli(l.at).atZone(zone).toLocalDate()
        val from = if (range.days == 0) LocalDate.MIN else today.minusDays(range.days - 1L)
        val list = all.filter { val d = day(it); !d.isBefore(from) && !d.isAfter(today) }
        fun top(groups: Map<String, List<Listen>>, name: (Listen) -> String, detail: (List<Listen>) -> String) = groups.values
            .map { g -> Top(g.last().id, name(g.last()), detail(g), g.size, g.sumOf { it.ms }) }.sortedWith(compareByDescending<Top> { it.plays }.thenByDescending { it.ms }).take(5)
        val named = list.filter { it.artist.isNotBlank() }
        val bars = if (range == Range.WEEK || range == Range.MONTH) (range.days - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            (if (range == Range.WEEK) d.dayOfWeek.name.take(1) else if (back % 7 == 0) d.dayOfMonth.toString() else "") to list.filter { day(it) == d }.sumOf { it.ms }
        } else (11 downTo 0).map { back ->
            val m = java.time.YearMonth.from(today).minusMonths(back.toLong())
            m.month.name.take(1) to list.filter { java.time.YearMonth.from(day(it)) == m }.sumOf { it.ms }
        }
        return Stats(list.sumOf { it.ms }, list.size, list.map { key(it) }.distinct().size, named.map { it.artist.lowercase() }.distinct().size,
            top(list.groupBy { key(it) }, { it.title }, { g -> g.last().artist.ifBlank { "Unknown artist" } }),
            top(named.groupBy { it.artist.lowercase() }, { it.artist }, { g -> g.map { key(it) }.distinct().size.let { n -> if (n == 1) "1 song" else "$n songs" } }), bars)
    }

    private fun key(l: Listen) = l.title.lowercase() + "|" + l.artist.lowercase()
}
