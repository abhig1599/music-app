package com.abhi.musicapp.library

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/** The Figma "Audio Sort" options. Newest is by the date the file arrived on the phone (MediaStore DATE_ADDED). */
enum class SortOrder(val label: String) {
    NEWEST("Newest"), MOST_PLAYED("Most Played"), A_TO_Z("A to Z"), ARTIST("Artist"), LONGEST("Long Duration"), SHORTEST("Short Duration")
}

/** The library order the user picked; kept across launches and applied wherever the full song list is shown. */
object SongSort {
    private const val PREFS = "music_app_prefs"
    private const val KEY = "song_sort"
    val order = mutableStateOf(SortOrder.NEWEST)
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val saved = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        SortOrder.entries.firstOrNull { it.name == saved }?.let { order.value = it }
    }

    fun set(ctx: Context, o: SortOrder) {
        order.value = o
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, o.name).apply()
    }

    fun apply(songs: List<Song>, o: SortOrder, plays: (Long) -> Int = { 0 }): List<Song> = when (o) {
        SortOrder.NEWEST -> songs.sortedWith(compareByDescending<Song> { it.dateAdded }.thenByDescending { it.id })
        SortOrder.MOST_PLAYED -> songs.sortedWith(compareByDescending<Song> { plays(it.id) }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        SortOrder.A_TO_Z -> songs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { titleKey(it.title) })
        // Artists A to Z ("The" ignored), songs without an artist last, then by title.
        SortOrder.ARTIST -> songs.sortedWith(compareBy<Song> { it.artist.isBlank() }.thenBy(String.CASE_INSENSITIVE_ORDER) { titleKey(it.artist) }.thenBy(String.CASE_INSENSITIVE_ORDER) { titleKey(it.title) })
        SortOrder.LONGEST -> songs.sortedWith(compareByDescending<Song> { it.durationMs }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        SortOrder.SHORTEST -> songs.sortedWith(compareBy<Song> { it.durationMs }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    /** Sort key for names: leading "The "/"A " and punctuation ignored, so "The Weeknd" files under W. */
    internal fun titleKey(s: String): String = s.trim().trimStart('"', '\'', '(', '[', '.', '-', '_').let {
        when { it.startsWith("the ", true) -> it.substring(4); else -> it }
    }
}

/** How many times each song started playing in this app (for "Most Played"). Stored on the phone only. */
object PlayCounts {
    private const val PREFS = "play_counts"
    fun get(ctx: Context, id: Long): Int = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(id.toString(), 0)
    fun bump(ctx: Context, id: Long) {
        if (id < 0) return
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putInt(id.toString(), p.getInt(id.toString(), 0) + 1).apply()
    }
    internal fun set(p: android.content.SharedPreferences, id: Long, n: Int) { if (id >= 0) p.edit().putInt(id.toString(), n).apply() }
}
