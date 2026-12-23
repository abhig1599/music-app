package com.abhi.musicapp.playback

import android.content.Context
import com.abhi.musicapp.online.Net
import com.abhi.musicapp.online.OnlineException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Headphone corrections from the AutoEq project (MIT licence): measured settings that even out one headphone model.
 * The list of models is kept for a month; settings in use work offline (see [HeadphoneSound]).
 */
object HeadphoneProfiles {
    data class Entry(val name: String, val path: String, val measuredBy: String)
    private const val BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"
    private const val WHO = "The headphone list"

    suspend fun index(c: Context): List<Entry> = withContext(Dispatchers.IO) {
        val f = File(c.cacheDir, "headphones.md")
        val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < 30L * 86_400_000
        val text = if (fresh) f.readText() else try { Net.text(BASE + "INDEX.md", WHO).also { f.writeText(it) } }
            catch (e: OnlineException) { if (f.exists()) f.readText() else throw e }
        parseIndex(text)
    }

    /** The settings of one model, as text; checked, so what is kept can be read. */
    suspend fun fetch(e: Entry): String {
        val text = Net.text(BASE + e.path + "/" + Net.q(e.path.substringAfterLast('/').let { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") } + " ParametricEQ.txt"), WHO, 20_000)
        parse(e.name, text) ?: throw OnlineException("That model's settings can't be read.")
        return text
    }

    internal fun parseIndex(md: String): List<Entry> {
        val row = Regex("""^- \[(.+?)]\(\./(.+)\) by (.+)$""")
        // The same model measured by several people: the first one listed is the project's own pick.
        return md.lineSequence().mapNotNull { row.find(it.trim()) }.map { Entry(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }.distinctBy { it.name.lowercase() }.toList()
    }

    internal fun search(all: List<Entry>, q: String): List<Entry> {
        val words = q.lowercase().split(' ').filter { it.isNotBlank() }
        return all.filter { e -> val n = e.name.lowercase(); words.all { it in n } }
    }

    /** "Filter 1: ON PK Fc 143 Hz Gain -5.2 dB Q 1.10" lines and the "Preamp: -6.1 dB" line. Values outside sane limits are refused. */
    internal fun parse(name: String, text: String): HeadphoneProfile? {
        val pre = Regex("""Preamp:\s*(-?[\d.]+)\s*dB""").find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        val line = Regex("""Filter \d+: ON (PK|LSC|LS|HSC|HS) Fc ([\d.]+) Hz Gain (-?[\d.]+) dB(?: Q ([\d.]+))?""")
        val filters = line.findAll(text).mapNotNull { m ->
            val type = when (m.groupValues[1]) { "PK" -> EqFilter.Type.PEAK; "LSC", "LS" -> EqFilter.Type.LOW_SHELF; else -> EqFilter.Type.HIGH_SHELF }
            val hz = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val g = m.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
            val q = m.groupValues[4].toDoubleOrNull() ?: 0.7
            if (hz !in 10.0..24_000.0 || g !in -30.0..30.0 || q !in 0.05..20.0) null else EqFilter(type, hz, g, q)
        }.take(20).toList()
        return if (filters.isEmpty() || pre !in -30.0..10.0) null else HeadphoneProfile(name, pre, filters)
    }
}
