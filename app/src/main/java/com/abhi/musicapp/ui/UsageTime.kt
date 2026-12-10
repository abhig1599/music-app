package com.abhi.musicapp.ui

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Time the app has been open on screen (Settings > Play Time). Kept per calendar day so it can be shown for today,
 * this week, this month or all time. A session that crosses midnight is split between the two days. Phone only.
 */
object UsageTime {
    enum class Range(val label: String) { TODAY("Today"), WEEK("This week"), MONTH("This month"), ALL("All time") }

    private const val PREFS = "music_app_prefs"
    private const val KEY_TOTAL = "usage_ms"        // all time (kept from before per-day records existed)
    private const val KEY_DAYS = "usage_days"       // {"2026-12-11": ms, ...}
    private var sinceElapsed = 0L
    private var sinceWall = 0L

    fun onForeground() { sinceElapsed = SystemClock.elapsedRealtime(); sinceWall = System.currentTimeMillis() }

    fun onBackground(ctx: Context) {
        if (sinceElapsed == 0L) return
        val ms = (SystemClock.elapsedRealtime() - sinceElapsed).coerceAtLeast(0L)
        val startWall = sinceWall
        sinceElapsed = 0L
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val days = runCatching { JSONObject(p.getString(KEY_DAYS, "{}")!!) }.getOrDefault(JSONObject())
        splitByDay(startWall, ms, ZoneId.systemDefault()).forEach { (day, part) -> days.put(day.toString(), days.optLong(day.toString()) + part) }
        // Keep about 13 months of days.
        val cutoff = LocalDate.now().minusDays(400).toString()
        days.keys().asSequence().toList().filter { it < cutoff }.forEach { days.remove(it) }
        p.edit().putLong(KEY_TOTAL, p.getLong(KEY_TOTAL, 0L) + ms).putString(KEY_DAYS, days.toString()).apply()
    }

    /** Total for [range], including the session in progress. */
    fun totalMs(ctx: Context, range: Range = Range.ALL): Long {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val zone = ZoneId.systemDefault()
        val live = if (sinceElapsed == 0L) emptyMap() else splitByDay(sinceWall, SystemClock.elapsedRealtime() - sinceElapsed, zone)
        if (range == Range.ALL) return p.getLong(KEY_TOTAL, 0L) + live.values.sum()
        val today = LocalDate.now(zone)
        val from = when (range) {
            Range.TODAY -> today
            Range.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            else -> today.withDayOfMonth(1)
        }
        val days = runCatching { JSONObject(p.getString(KEY_DAYS, "{}")!!) }.getOrDefault(JSONObject())
        var sum = 0L
        days.keys().forEach { k -> runCatching { LocalDate.parse(k) }.getOrNull()?.let { if (!it.isBefore(from) && !it.isAfter(today)) sum += days.optLong(k) } }
        live.forEach { (d, ms) -> if (!d.isBefore(from) && !d.isAfter(today)) sum += ms }
        return sum
    }
}

/** Splits a session starting at wall time [startMs] lasting [durationMs] into per-day parts. */
internal fun splitByDay(startMs: Long, durationMs: Long, zone: ZoneId): Map<LocalDate, Long> {
    val out = LinkedHashMap<LocalDate, Long>()
    var t = startMs; var left = durationMs.coerceAtLeast(0L)
    while (left > 0) {
        val day = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val nextMidnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val part = minOf(left, nextMidnight - t)
        out[day] = (out[day] ?: 0L) + part
        t += part; left -= part
    }
    return out
}

/** "07H 27M" as in the Figma Play Time card. */
internal fun formatUsage(ms: Long): String {
    val m = ms / 60_000
    return "%02dH %02dM".format(m / 60, m % 60)
}
