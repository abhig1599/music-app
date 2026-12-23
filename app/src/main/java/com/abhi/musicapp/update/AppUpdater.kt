package com.abhi.musicapp.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.abhi.musicapp.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * In-app updates from this project's GitHub releases (github.com/abhig1599/music-app). Releases are the CI builds
 * tagged vX.Y.Z or cand-X.Y.Z[-test.N] carrying "music-app-<tag>-debug.apk" and usually SHA256SUMS.txt. They are signed with
 * the repo's fixed debug key and install as "Music App Test", so only a debug build offers them (a release build
 * would install a second app instead of updating itself).
 *
 * Flow: [check] (on every launch, then at most hourly) -> Available -> [download] (progress for the ring, checksum verified) ->
 * Ready -> [install] hands the file to Android's own installer. Nothing leaves the app for a browser.
 */
object AppUpdater {
    sealed interface State {
        data object None : State
        data class Available(val version: String, val apkUrl: String, val sumsUrl: String?, val bytes: Long, /** What is new, a few short lines. */ val notes: List<String> = emptyList()) : State
        data class Downloading(val version: String, val fraction: Float) : State
        data class Ready(val version: String, val file: File) : State
        data class Failed(val version: String, val message: String, val retry: Available) : State
    }

    private const val REPO = "abhig1599/music-app"
    private const val CHECK_EVERY_MS = 60 * 60 * 1000L
    private const val PREFS = "music_app_prefs"
    private const val KEY_CHECKED = "update_checked_at"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<State>(State.None)
    val state: StateFlow<State> = _state
    private var job: Job? = null

    /** Look for a newer release. Quietly does nothing when offline, rate-limited or not a debug build. */
    fun check(ctx: Context, force: Boolean = false) {
        if (!BuildConfig.DEBUG) return
        if (_state.value !is State.None) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_CHECKED, 0L) < CHECK_EVERY_MS && cached != null) { _state.value = cached!!; return }
        if (job?.isActive == true) return
        job = scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { latestRelease(httpGet("https://api.github.com/repos/$REPO/releases?per_page=10")) }.getOrNull()
            } ?: return@launch
            prefs.edit().putLong(KEY_CHECKED, now).apply()
            val next = if (compareVersions(found.version, BuildConfig.VERSION_NAME) > 0) found else null
            cached = next ?: State.None
            if (_state.value is State.None) _state.value = cached!!
        }
    }

    private var cached: State? = null
    internal fun offerForTest(a: State.Available) { _state.value = a }

    /** The newer release, asked for right now, or null. For [UpdateJob]; blocking. */
    internal fun newer(): State.Available? = if (!BuildConfig.DEBUG) null else runCatching { latestRelease(httpGet("https://api.github.com/repos/$REPO/releases?per_page=10")) }.getOrNull()?.takeIf { compareVersions(it.version, BuildConfig.VERSION_NAME) > 0 }

    /** Download the APK into the app's cache, reporting progress, then verify it against SHA256SUMS.txt when present. */
    fun download(ctx: Context) {
        val a = when (val s = _state.value) { is State.Available -> s; is State.Failed -> s.retry; else -> return }
        job?.cancel()
        _state.value = State.Downloading(a.version, 0f)
        job = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                    // Keep the release's own file name so it matches its line in SHA256SUMS.txt.
                    val out = File(dir, a.apkUrl.substringAfterLast('/').ifEmpty { "music-app-${a.version}.apk" })
                    val conn = open(a.apkUrl)
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: a.bytes
                    val md = MessageDigest.getInstance("SHA-256")
                    conn.inputStream.use { input ->
                        out.outputStream().use { o ->
                            val buf = ByteArray(64 * 1024); var done = 0L; var lastShown = -1
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                o.write(buf, 0, n); md.update(buf, 0, n); done += n
                                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                                if (pct != lastShown) { lastShown = pct; _state.value = State.Downloading(a.version, (done.toFloat() / total).coerceIn(0f, 1f)) }
                            }
                        }
                    }
                    val sum = md.digest().joinToString("") { "%02x".format(it) }
                    a.sumsUrl?.let { url ->
                        val listing = httpGet(url)
                        val expected = expectedSha(listing, out.name) ?: expectedShaAny(listing)
                        if (expected != null && !expected.equals(sum, ignoreCase = true)) { out.delete(); error("The download did not match its checksum") }
                    }
                    out
                }
            }
            _state.value = result.fold(
                { State.Ready(a.version, it) },
                { State.Failed(a.version, it.message ?: "Download failed", a) },
            )
        }
    }

    /**
     * Open Android's installer on the downloaded file. If this app is not yet allowed to install apps, open that
     * permission page instead; the user taps the pill again after allowing it.
     */
    fun install(ctx: Context) {
        val r = _state.value as? State.Ready ?: return
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", r.file)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
        setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        setRequestProperty("User-Agent", "MusicApp-Updater")
    }

    private fun httpGet(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }
}

/** The points of a release's text ("- Playlists sync by themselves"), at most four. A text without points says nothing here. */
internal fun whatsNew(body: String): List<String> = body.lines().map { it.trim() }.filter { it.startsWith("- ") || it.startsWith("* ") }
    .map { it.drop(2).replace("**", "").replace("`", "").trim() }.filter { it.isNotEmpty() }.take(4)

/** Newest release that carries a debug APK, from the GitHub releases JSON. Drafts are skipped. */
internal fun latestRelease(json: String): AppUpdater.State.Available? {
    val arr = JSONArray(json)
    var best: AppUpdater.State.Available? = null
    for (i in 0 until arr.length()) {
        val r = arr.getJSONObject(i)
        if (r.optBoolean("draft")) continue
        val version = r.optString("tag_name").removePrefix("cand-").removePrefix("v")
        if (version.isEmpty()) continue
        val assets = r.optJSONArray("assets") ?: continue
        var apk: Pair<String, Long>? = null; var sums: String? = null
        for (j in 0 until assets.length()) {
            val a = assets.getJSONObject(j)
            val name = a.optString("name")
            if (name.endsWith("-debug.apk")) apk = a.optString("browser_download_url") to a.optLong("size")
            if (name == "SHA256SUMS.txt") sums = a.optString("browser_download_url")
        }
        if (apk == null) continue
        val cand = AppUpdater.State.Available(version, apk.first, sums, apk.second, whatsNew(r.optString("body")))
        if (best == null || compareVersions(cand.version, best.version) > 0) best = cand
    }
    return best
}

/**
 * Compare versions like 0.1.9, 0.1.9-test.1, 0.2.0. Numbers compare part by part; a plain version is newer than the
 * same version with a suffix (0.1.9 > 0.1.9-test.2), and suffixes compare by their trailing number.
 */
internal fun compareVersions(a: String, b: String): Int {
    fun split(v: String): Pair<List<Int>, String?> {
        val i = v.indexOf('-')
        val core = if (i < 0) v else v.substring(0, i)
        return core.split('.').map { it.toIntOrNull() ?: 0 } to (if (i < 0) null else v.substring(i + 1))
    }
    val (ca, sa) = split(a); val (cb, sb) = split(b)
    for (k in 0 until maxOf(ca.size, cb.size)) {
        val d = (ca.getOrNull(k) ?: 0).compareTo(cb.getOrNull(k) ?: 0)
        if (d != 0) return d
    }
    if (sa == sb) return 0
    if (sa == null) return 1
    if (sb == null) return -1
    val na = Regex("(\\d+)$").find(sa)?.value?.toIntOrNull() ?: 0
    val nb = Regex("(\\d+)$").find(sb)?.value?.toIntOrNull() ?: 0
    return if (na != nb) na.compareTo(nb) else sa.compareTo(sb)
}

/** SHA-256 for [fileName] from a sha256sum listing ("<hex>  <name>"). */
internal fun expectedSha(sums: String, fileName: String): String? =
    sums.lineSequence().map { it.trim().split(Regex("\\s+"), 2) }
        .firstOrNull { it.size == 2 && it[1].trimStart('*') == fileName }?.get(0)

/** The only hash in a one-file listing. */
private fun expectedShaAny(sums: String): String? =
    sums.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList().singleOrNull()?.split(Regex("\\s+"))?.firstOrNull()
