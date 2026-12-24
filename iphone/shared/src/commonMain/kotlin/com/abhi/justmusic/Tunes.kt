package com.abhi.justmusic

/** Three short tunes that come with the app, so there is something to hear before any file is added. Made by tools/tunes.js. */
object Tunes {
    fun all(uri: (String) -> String): List<Song> = listOf("Night Drive" to "night_drive", "Paper Boats" to "paper_boats", "Slow Orbit" to "slow_orbit")
        .mapIndexed { i, (title, file) -> Song(-1L - i, title, "Just Music", uri("files/$file.m4a"), LENGTHS[i]) }
    private val LENGTHS = longArrayOf(48_000, 45_000, 52_000)
}

fun partOfDay(day: String, hour: Int): String = day.lowercase() + when (hour) { in 5..11 -> " morning"; in 12..16 -> " afternoon"; in 17..21 -> " evening"; else -> " night" }
