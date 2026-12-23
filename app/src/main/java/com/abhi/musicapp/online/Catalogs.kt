package com.abhi.musicapp.online

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

/** Audius (audius.co): full songs, free to stream, uploaded by the artists. A song can be saved only when its artist switched downloads on. */
object Audius {
    private const val API = "https://api.audius.co/v1/tracks"
    /** Genre names exactly as Audius spells them, with the label shown. */
    val GENRES = listOf("Electronic" to "Electronic", "Hip-Hop/Rap" to "Hip-hop", "Lo-Fi" to "Lo-fi", "House" to "House", "Pop" to "Pop",
        "R&B/Soul" to "R&B", "Techno" to "Techno", "Ambient" to "Ambient", "Rock" to "Rock", "Jazz" to "Jazz", "World" to "World")

    suspend fun trending(genre: String? = null): List<OnlineTrack> =
        parse(Net.text("$API/trending?limit=50" + (genre?.let { "&genre=" + Net.q(it) } ?: ""), "Audius"))

    suspend fun search(q: String): List<OnlineTrack> = parse(Net.text("$API/search?limit=50&query=" + Net.q(q), "Audius"))

    /**
     * Only songs the artist lets people download. The trending list has no such filter and about one song in ten qualifies,
     * so the lists of this week, this month and all time are asked for together.
     */
    suspend fun downloadable(genre: String?, q: String): List<OnlineTrack> = kotlinx.coroutines.coroutineScope {
        val asks = if (q.isNotEmpty()) listOf("$API/search?limit=50&has_downloads=true&query=" + Net.q(q))
            else listOf("week", "month", "allTime").map { "$API/trending?limit=100&time=$it" + (genre?.let { g -> "&genre=" + Net.q(g) } ?: "") }
        asks.map { async { parse(Net.text(it, "Audius")) } }.awaitAll().flatten().filter { it.downloadUrl != null }.distinctBy { it.id }
    }

    /** Titles that are really file names, "Lut_Gaye_(Full_Song)(256k).mp3", read as words. */
    internal fun tidy(title: String): String {
        val t = title.trim().replace(Regex("\\.(mp3|m4a|wav|flac)$", RegexOption.IGNORE_CASE), "").replace(Regex("\\s*[(\\[]\\d{2,3} ?k(bps)?[)\\]]\\s*$", RegexOption.IGNORE_CASE), "")
        return (if (' ' !in t && t.count { it == '_' } > 1) t.replace('_', ' ') else t).replace(Regex(" {2,}"), " ").trim()
    }

    internal fun parse(json: String): List<OnlineTrack> {
        val a = runCatching { JSONObject(json).optJSONArray("data") }.getOrNull() ?: throw OnlineException("Audius sent an answer the app can't read.")
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifBlank { return@mapNotNull null }
            val access = o.optJSONObject("access")
            // Paid or members-only songs are left out: they would only fail when tapped.
            if (!o.optBoolean("is_streamable", true) || o.optBoolean("is_stream_gated") || access?.optBoolean("stream", true) == false) return@mapNotNull null
            val save = o.optBoolean("is_downloadable") && !o.optBoolean("is_download_gated") && access?.optBoolean("download", true) != false
            OnlineTrack(OnlineSource.AUDIUS, id, tidy(o.optString("title")).ifBlank { "Untitled" }, o.optJSONObject("user")?.optString("name").orEmpty().trim(),
                o.optInt("duration"), "$API/$id/stream",
                artUrl = o.optJSONObject("artwork")?.let { w -> w.optString("480x480").ifBlank { w.optString("150x150") } }?.ifBlank { null },
                downloadUrl = if (save) "$API/$id/download" else null,
                pageUrl = o.optString("permalink").ifBlank { null }?.let { "https://audius.co$it" },
                licence = o.optString("license").takeIf { it.isNotBlank() && it != "null" })
        }.distinctBy { it.id }
    }
}

/** Internet Archive (archive.org): albums released under Creative Commons licences. Every one may be saved. */
object InternetArchive {
    suspend fun albums(q: String): List<OnlineCollection> {
        // Letters, digits and spaces only: anything else has a meaning in the Archive's search language.
        val words = q.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.joinToString(" ")
        val match = if (words.isEmpty()) "" else " AND (title:($words) OR creator:($words) OR subject:($words))"
        val query = "mediatype:audio AND licenseurl:*creativecommons* AND collection:(netlabels OR jamendo-albums OR opensource_audio)$match"
        val url = "https://archive.org/advancedsearch.php?q=" + Net.q(query) +
            "&fl[]=identifier,title,creator,licenseurl&sort[]=" + Net.q("downloads desc") + "&rows=40&output=json"
        return parseAlbums(Net.text(url, "The Internet Archive"))
    }

    internal fun parseAlbums(json: String): List<OnlineCollection> {
        val docs = runCatching { JSONObject(json).getJSONObject("response").getJSONArray("docs") }.getOrNull()
            ?: throw OnlineException("The Internet Archive sent an answer the app can't read.")
        return (0 until docs.length()).mapNotNull { i ->
            val o = docs.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("identifier").ifBlank { return@mapNotNull null }
            OnlineCollection(OnlineSource.ARCHIVE, id, words(o, "title").ifBlank { id }, words(o, "creator").ifBlank { "Various artists" },
                "https://archive.org/services/img/$id", licenceName(o.optString("licenseurl")))
        }
    }

    suspend fun tracks(album: OnlineCollection): List<OnlineTrack> =
        parseTracks(Net.text("https://archive.org/metadata/" + Net.q(album.key), "The Internet Archive"), album)

    internal fun parseTracks(json: String, album: OnlineCollection): List<OnlineTrack> {
        val files = runCatching { JSONObject(json).getJSONArray("files") }.getOrNull() ?: throw OnlineException("This album isn't available any more.")
        val mp3 = (0 until files.length()).mapNotNull { files.optJSONObject(it) }.filter { it.optString("name").endsWith(".mp3", true) }
        // The same song is often there twice (the upload and a smaller copy made from it): keep the best of each name.
        val best = mp3.groupBy { it.optString("name").removeSuffix(".mp3").removeSuffix("_vbr").removeSuffix("_64kb") }
            .map { (_, l) -> l.minByOrNull { f -> val n = f.optString("name"); if (n.contains("_64kb")) 2 else if (n.contains("_vbr")) 1 else 0 }!! }
        return best.sortedWith(compareBy<JSONObject> { it.optString("track").substringBefore('/').trim().toIntOrNull() ?: 999 }.thenBy { it.optString("name") }).map { f ->
            val name = f.optString("name")
            val url = "https://archive.org/download/" + Net.q(album.key) + "/" + name.split('/').joinToString("/") { Net.q(it) }
            OnlineTrack(OnlineSource.ARCHIVE, album.key + "/" + name,
                f.optString("title").ifBlank { name.substringAfterLast('/').removeSuffix(".mp3").replace('_', ' ') },
                f.optString("artist").ifBlank { f.optString("creator") }.ifBlank { album.subtitle }, seconds(f.optString("length")), url,
                artUrl = album.artUrl, downloadUrl = url, pageUrl = "https://archive.org/details/" + album.key, licence = album.licence)
        }
    }

    /** A text field the Archive gives either as one value or as a list. */
    private fun words(o: JSONObject, key: String): String = when (val v = o.opt(key)) {
        is org.json.JSONArray -> (0 until v.length()).joinToString(", ") { v.optString(it) }
        null, JSONObject.NULL -> ""
        else -> v.toString().trim()
    }

    /** "CC BY-NC 3.0" from the licence's web address. */
    internal fun licenceName(url: String): String? {
        val m = Regex("""creativecommons\.org/(licenses|publicdomain)/([a-z-]+)(?:/([\d.]+))?""").find(url) ?: return null
        return if (m.groupValues[1] == "publicdomain") "Public domain" else ("CC " + m.groupValues[2].uppercase() + " " + m.groupValues[3]).trim()
    }
}

/** "127.35", "2:07" or "1:02:07" in whole seconds; 0 when unknown. */
internal fun seconds(s: String): Int {
    val parts = s.trim().split(':').map { it.toDoubleOrNull() ?: return 0 }
    return parts.fold(0.0) { a, p -> a * 60 + p }.toInt()
}

/** Podcasts: shows found through Apple's public podcast directory, episodes read from each show's own feed. */
object Podcasts {
    suspend fun shows(q: String): List<OnlineCollection> =
        parseShows(Net.text("https://itunes.apple.com/search?media=podcast&limit=40&term=" + Net.q(q), "The podcast directory"))

    internal fun parseShows(json: String): List<OnlineCollection> {
        val a = runCatching { JSONObject(json).getJSONArray("results") }.getOrNull() ?: throw OnlineException("The podcast directory sent an answer the app can't read.")
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val feed = o.optString("feedUrl").ifBlank { return@mapNotNull null }
            OnlineCollection(OnlineSource.PODCAST, feed, o.optString("collectionName"), o.optString("artistName"),
                o.optString("artworkUrl600").ifBlank { o.optString("artworkUrl100") }.ifBlank { null })
        }.distinctBy { it.key }
    }

    suspend fun episodes(show: OnlineCollection): List<OnlineTrack> = parseFeed(Net.text(show.key, "This podcast", maxBytes = 12_000_000), show)

    /** The newest 100 episodes. A feed cut short by the size limit still gives every episode before the cut. */
    internal fun parseFeed(xml: String, show: OnlineCollection): List<OnlineTrack> {
        val out = ArrayList<OnlineTrack>()
        val p = android.util.Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(StringReader(xml.trimStart('\uFEFF', ' ', '\n', '\r', '\t')))
        var inItem = false; var title = ""; var audio = ""; var dur = ""; var guid = ""; var tag = ""
        try {
            while (p.next() != XmlPullParser.END_DOCUMENT && out.size < 100) when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    tag = p.name
                    if (tag == "item") { inItem = true; title = ""; audio = ""; dur = ""; guid = "" }
                    else if (inItem && tag == "enclosure" && p.getAttributeValue(null, "type").orEmpty().let { it.isBlank() || it.startsWith("audio") })
                        audio = p.getAttributeValue(null, "url").orEmpty()
                }
                XmlPullParser.TEXT -> if (inItem) when (tag) {
                    "title" -> title += p.text; "itunes:duration" -> dur += p.text; "guid" -> guid += p.text
                }
                XmlPullParser.END_TAG -> {
                    if (p.name == "item") {
                        inItem = false
                        if (audio.startsWith("http")) out += OnlineTrack(OnlineSource.PODCAST, guid.trim().ifBlank { audio }, title.trim().ifBlank { "Episode" },
                            show.title, seconds(dur), audio, artUrl = show.artUrl, downloadUrl = audio)
                    }
                    tag = ""
                }
            }
        } catch (e: org.xmlpull.v1.XmlPullParserException) { if (out.isEmpty()) throw OnlineException("This podcast's feed can't be read.") }
        if (out.isEmpty()) throw OnlineException("This podcast has no episodes to play.")
        return out
    }
}
