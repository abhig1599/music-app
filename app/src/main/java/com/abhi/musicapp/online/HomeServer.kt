package com.abhi.musicapp.online

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest

/**
 * The user's own music server (Navidrome, Jellyfin's Subsonic plugin, Airsonic and others that speak the Subsonic
 * API). The password itself is never stored: only the salted token Subsonic asks for, in the app's private storage.
 */
object HomeServer {
    private const val PREFS = "home_server"
    private const val WHO = "Your server"

    data class Login(val url: String, val user: String, val token: String, val salt: String)

    fun login(ctx: Context): Login? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = p.getString("url", null) ?: return null
        return Login(url, p.getString("user", "").orEmpty(), p.getString("token", "").orEmpty(), p.getString("salt", "").orEmpty())
    }

    fun forget(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()

    /** "music.home:4533" becomes "http://music.home:4533"; a typed https:// is kept, a trailing slash or /rest dropped. */
    internal fun cleanUrl(raw: String): String {
        val s = raw.trim().trimEnd('/').removeSuffix("/rest").trimEnd('/')
        return if (s.startsWith("http://", true) || s.startsWith("https://", true)) s else "http://$s"
    }

    internal fun makeLogin(url: String, user: String, password: String): Login {
        val salt = ByteArray(9).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val token = MessageDigest.getInstance("MD5").digest((password + salt).toByteArray()).joinToString("") { "%02x".format(it) }
        return Login(cleanUrl(url), user.trim(), token, salt)
    }

    /** Tries the login and keeps it when the server accepts it. */
    suspend fun connect(ctx: Context, url: String, user: String, password: String) {
        val l = makeLogin(url, user, password)
        call(l, "ping")
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("url", l.url).putString("user", l.user).putString("token", l.token).putString("salt", l.salt).apply()
    }

    internal fun address(l: Login, method: String, extra: String = ""): String =
        "${l.url}/rest/$method.view?u=${Net.q(l.user)}&t=${l.token}&s=${l.salt}&v=1.13.0&c=player&f=json$extra"

    private suspend fun call(l: Login, method: String, extra: String = ""): JSONObject {
        val r = runCatching { JSONObject(Net.text(address(l, method, extra), WHO)).getJSONObject("subsonic-response") }
            .getOrElse { throw it as? OnlineException ?: OnlineException("No Subsonic music server answered at that address.") }
        if (r.optString("status") != "ok") {
            val e = r.optJSONObject("error")
            throw OnlineException(if (e?.optInt("code") in setOf(40, 41)) "Wrong user name or password." else e?.optString("message")?.ifBlank { null } ?: "Your server refused the request.")
        }
        return r
    }

    private fun need(ctx: Context) = login(ctx) ?: throw OnlineException("No server is connected.")

    /** Random songs to start from, or what matches [q]. */
    suspend fun songs(ctx: Context, q: String): List<OnlineTrack> {
        val l = need(ctx)
        val box = if (q.isBlank()) call(l, "getRandomSongs", "&size=50").optJSONObject("randomSongs")
            else call(l, "search3", "&songCount=60&albumCount=0&artistCount=0&query=" + Net.q(q)).optJSONObject("searchResult3")
        val a = box?.optJSONArray("song") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parseSong(l, it) }
    }

    internal fun parseSong(l: Login, o: JSONObject): OnlineTrack? {
        val id = o.optString("id").ifBlank { return null }
        val art = o.optString("coverArt").ifBlank { id }
        return OnlineTrack(OnlineSource.SERVER, id, o.optString("title").ifBlank { "Untitled" }, o.optString("artist"), o.optInt("duration"),
            address(l, "stream", "&id=" + Net.q(id)), address(l, "getCoverArt", "&size=480&id=" + Net.q(art)), downloadUrl = "server:$id")
    }

    /** The real download address of a "server:<id>" entry, made when it is needed so no login ends up in the download list. */
    fun downloadAddress(ctx: Context, ref: String): String = address(need(ctx), "download", "&id=" + Net.q(ref.removePrefix("server:")))

    /** A saved server song with today's login; null when the server is no longer connected. */
    fun refresh(ctx: Context, t: OnlineTrack): OnlineTrack? {
        val l = login(ctx) ?: return null
        return t.copy(streamUrl = address(l, "stream", "&id=" + Net.q(t.key)), artUrl = address(l, "getCoverArt", "&size=480&id=" + Net.q(t.key)))
    }
}
