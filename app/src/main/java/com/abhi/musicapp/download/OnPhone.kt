package com.abhi.musicapp.download

import com.abhi.musicapp.library.Song
import com.abhi.musicapp.ui.quiet.neat
import kotlin.math.abs

/**
 * Finds the song on this phone that a download would only repeat: the same video fetched before, or a song of the same name
 * by the same singer and of about the same length. When in doubt it isn't the same: a missed copy costs less than a missing song.
 */
class OnPhone(songs: List<Song>, jobs: List<DownloadJob> = emptyList()) {
    private val byId = songs.associateBy { it.id }
    private val fetched = jobs.filter { it.status == DownloadJob.Status.DONE && it.mediaId in byId }.associate { it.trackId to it.mediaId }
    private val byName = HashMap<String, MutableList<Song>>().also { m -> songs.forEach { s -> names(s.title).forEach { n -> m.getOrPut(n) { ArrayList() }.add(s) } } }

    fun of(t: RemoteTrack): Song? {
        fetched[t.id]?.let { return byId[it] }
        val all = flat(t.title + t.artist); val who = singers(t.artist)
        return names(t.title).flatMap { byName[it].orEmpty() }.firstOrNull { p ->
            val near = t.durationSec <= 0 || p.durationMs <= 0 || abs(t.durationSec - p.durationMs / 1000) <= 12
            val there = flat(p.title + p.artist)
            near && (who.any { it in there } || singers(p.artist).any { it in all } || p.title.trim().equals(t.title.trim(), true))
        }
    }

    private companion object {
        fun flat(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        fun singers(s: String) = s.split(',', '&', ';').map { flat(it).removeSuffix("vevo").removeSuffix("topic") }.filter { it.length > 2 && it != "unknown" && it != "unknownartist" }
        /** The name, and what follows "Singer - " in it. */
        fun names(title: String): Set<String> { val n = neat(title).replace(Regex("""[(\[].*"""), ""); return setOf(flat(n), flat(n.substringAfter(" - ", ""))).filter { it.length > 1 }.toSet() }
    }
}
