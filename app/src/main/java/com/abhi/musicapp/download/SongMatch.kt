package com.abhi.musicapp.download

import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Finds the YouTube upload of a song known only by title, artist and length (a Spotify playlist entry).
 * The song is stored in the queue as a "match:" address; it is searched only when that song downloads, so reading a
 * 500-song playlist stays fast. Among the top search results the one closest in length wins, with covers, live
 * versions, remixes, sped-up/slowed edits and karaoke pushed down unless the Spotify title itself says so.
 */
object SongMatch {
    private const val PREFIX = "match:"

    data class Candidate(val url: String, val title: String, val channel: String, val durationSec: Int)
    data class Wanted(val title: String, val artist: String, val durationSec: Int)

    fun matchUrl(title: String, artist: String, durationSec: Int): String =
        PREFIX + durationSec + ":" + URLEncoder.encode(title, "UTF-8") + ":" + URLEncoder.encode(artist, "UTF-8")

    fun isMatch(url: String) = url.startsWith(PREFIX)

    fun parse(url: String): Wanted? {
        if (!isMatch(url)) return null
        val parts = url.removePrefix(PREFIX).split(":")
        if (parts.size < 3) return null
        return Wanted(URLDecoder.decode(parts[1], "UTF-8"), URLDecoder.decode(parts[2], "UTF-8"), parts[0].toIntOrNull() ?: 0)
    }

    /** What to type into YouTube search. */
    fun query(w: Wanted) = listOf(w.artist, w.title).filter { it.isNotBlank() }.joinToString(" - ")

    private val VARIANTS = listOf("live", "cover", "karaoke", "instrumental", "remix", "sped up", "speed up", "slowed", "reverb",
        "nightcore", "8d", "lyrics video", "reaction", "tutorial", "acoustic", "bass boosted", "1 hour", "loop")

    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }.toSet()

    /** Lower is better. */
    internal fun score(c: Candidate, w: Wanted): Double {
        var s = 0.0
        if (w.durationSec > 0 && c.durationSec > 0) {
            val diff = abs(c.durationSec - w.durationSec)
            s += diff.toDouble()
            if (diff > maxOf(20, w.durationSec / 6)) s += 200 // a different edit or a long video
        } else s += 40
        val ct = c.title.lowercase(); val wt = w.title.lowercase()
        VARIANTS.forEach { v -> if (Regex("\\b${Regex.escape(v)}\\b").containsMatchIn(ct) && !wt.contains(v)) s += 120 }
        val want = words(w.title); val have = words(c.title)
        if (want.isNotEmpty()) s += 60.0 * (1.0 - want.count { it in have }.toDouble() / want.size)
        val artist = w.artist.lowercase().split(",").first().trim()
        val ch = c.channel.lowercase()
        if (artist.isNotEmpty() && (ch.contains(artist) || ct.contains(artist))) s -= 15
        if (ch.endsWith(" - topic")) s -= 10 // YouTube's own "Artist - Topic" upload is the studio recording
        return s
    }

    fun pick(candidates: List<Candidate>, w: Wanted): Candidate? = candidates.minByOrNull { score(it, w) }
}
