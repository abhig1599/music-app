package com.abhi.musicapp.playback

import android.content.Context
import com.abhi.musicapp.online.OnlineException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Better sound in headphones, by itself. When a headset is connected the app looks its name up in the list of measured models
 * ([HeadphoneProfiles]) and evens out what that model gets wrong; one that isn't listed gets a gentle all-round tuning. Each
 * headset keeps its own choice, and the phone's speaker is always left as it is.
 *
 * The list is fetched whole and searched on the phone: the name of the headset is never sent anywhere.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object HeadphoneSound {
    /** What is added on top of the correction. */
    enum class Style(val label: String, val detail: String, internal val filters: List<EqFilter>) {
        TRUE("true", "Only the correction, as the song was made", emptyList()),
        CLEAR("clear", "Voices and detail a little forward", listOf(EqFilter(EqFilter.Type.PEAK, 3_000.0, 2.0, 0.8), EqFilter(EqFilter.Type.HIGH_SHELF, 9_000.0, 2.5, 0.7))),
        RICH("rich", "Deeper bass, cleaner middle, some air on top", listOf(EqFilter(EqFilter.Type.LOW_SHELF, 100.0, 4.0, 0.7), EqFilter(EqFilter.Type.PEAK, 260.0, -1.5, 0.8), EqFilter(EqFilter.Type.HIGH_SHELF, 8_500.0, 2.0, 0.7)))
    }

    /** The headset in use ([key] null: none) and what is done for it. [model]: the measured model its correction is from. */
    data class Now(val key: String? = null, val name: String = "", val model: String? = null, val style: Style = Style.RICH, val on: Boolean = true, val wide: Boolean = false, val looking: Boolean = false)

    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("headphones", Context.MODE_PRIVATE)

    /** Called when the outputs change or the user picks one. */
    fun refresh(c: Context) {
        val options = AudioOutput.options(c); val kind = AudioOutput.active(c, options)
        val sets = options.filter { it.kind == OutputKind.WIRED_HEADPHONES || it.kind == OutputKind.BLUETOOTH || it.kind == OutputKind.USB }
        // Before Android 13 the phone doesn't say where the music goes; a connected headset is then taken to be it.
        val set = AudioOutput.selectedId?.let { id -> options.firstOrNull { it.id == id } }?.let { s -> sets.firstOrNull { it.id == s.id } ?: return use(c, null, "") }
            ?: if (kind == OutputKind.SPEAKER) null else sets.firstOrNull { it.kind == kind } ?: sets.firstOrNull()
        use(c, set?.let { keyOf(it.kind, it.label) }, set?.label.orEmpty())
    }
    internal fun keyOf(kind: OutputKind, label: String) = kind.name.lowercase() + ":" + label.trim().lowercase()

    internal fun use(c: Context, key: String?, name: String) {
        if (key != null && key == _now.value.key) return
        job?.cancel(); if (key == null) { _now.value = Now(); apply(null, null, false); return }
        load(c, key, name)
        val known = p(c).contains("model|$key")
        if (!known && !key.startsWith("wired")) { // a new headset with a name: look for its measurements once
            _now.value = _now.value.copy(looking = true)
            job = scope.launch {
                try {
                    val hit = withContext(Dispatchers.Default) { match(name, HeadphoneProfiles.index(c)) }
                    if (hit != null) keep(c, key, hit.name, HeadphoneProfiles.fetch(hit)) else p(c).edit().putString("model|$key", "").apply()
                } catch (_: OnlineException) { } // no internet: tried again the next time it is connected
                if (_now.value.key == key) load(c, key, name)
            }
        }
    }

    private fun load(c: Context, key: String, name: String) {
        val s = p(c); val model = s.getString("model|$key", null)?.ifEmpty { null }
        val style = Style.entries.firstOrNull { it.name == s.getString("style|$key", null) } ?: Style.RICH
        // A correction chosen before headsets were told apart goes to the first one connected after the update.
        val old = if (model == null && !s.contains("model|$key")) s.getString("name", null) else null
        if (old != null) { s.edit().putString("model|$key", old).putString("text|$key", s.getString("text", "")).remove("name").remove("text").apply(); return load(c, key, name) }
        val on = s.getBoolean("on|$key", true); val wide = s.getBoolean("wide|$key", false)
        _now.value = Now(key, name, model, style, on, wide)
        val fix = model?.let { HeadphoneProfiles.parse(it, s.getString("text|$key", "").orEmpty()) }
        if (on) apply(fix, style, wide) else apply(null, null, false)
    }

    private fun apply(fix: HeadphoneProfile?, style: Style?, wide: Boolean) { SoundProcessor.profile = combine(fix, style); SoundProcessor.crossfeed = wide }

    /** One set of filters from the correction and the style. The level is lowered by most of what the style adds, so loud passages stay clean. */
    internal fun combine(fix: HeadphoneProfile?, style: Style?): HeadphoneProfile? {
        val add = style?.filters.orEmpty(); if (fix == null && add.isEmpty()) return null
        return HeadphoneProfile(fix?.name ?: style!!.label, (fix?.preampDb ?: 0.0) - 0.7 * (add.maxOfOrNull { it.gainDb } ?: 0.0), fix?.filters.orEmpty() + add)
    }

    private fun keep(c: Context, key: String, model: String, text: String) = p(c).edit().putString("model|$key", model).putString("text|$key", text).apply()

    /** After a backup was put back. */
    fun reload(c: Context) = again(c)
    private fun again(c: Context) { val n = _now.value; n.key?.let { load(c, it, n.name) } }
    suspend fun choose(c: Context, e: HeadphoneProfiles.Entry) { val key = _now.value.key ?: return; job?.cancel(); keep(c, key, e.name, HeadphoneProfiles.fetch(e)); again(c) }
    fun noModel(c: Context) { val key = _now.value.key ?: return; p(c).edit().putString("model|$key", "").remove("text|$key").apply(); again(c) }
    fun setStyle(c: Context, s: Style) { val key = _now.value.key ?: return; p(c).edit().putString("style|$key", s.name).apply(); again(c) }
    fun setOn(c: Context, on: Boolean) { val key = _now.value.key ?: return; p(c).edit().putBoolean("on|$key", on).apply(); again(c) }
    fun setWide(c: Context, on: Boolean) { val key = _now.value.key ?: return; p(c).edit().putBoolean("wide|$key", on).apply(); again(c) }

    /** The app's one-word state for lists. */
    fun word(n: Now): String = when { n.key == null -> "none"; !n.on -> "off"; n.looking -> "looking"; n.model != null -> "tuned"; else -> n.style.label }

    private fun squash(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    private val MODE = Regex("""\s*\((?=[^)]*(anc|mode|passive|transparen|ambient|\bon\b|\boff\b|db))[^)]*\)""", RegexOption.IGNORE_CASE)
    private val SERIAL = Regex("""\s*\([0-9a-f]{4}\)\s*$""", RegexOption.IGNORE_CASE)
    /** Words a headset may add to its name without being another model. */
    private val EXTRA = setOf("", "bt", "tws", "le", "stereo", "headset", "headphones", "earbuds")
    /**
     * The measured model a headset's own name stands for. "Abhi's AirPods Pro" and "WH-1000XM4" leave out the maker, "JBL TUNE510BT"
     * the spaces, so names are compared without them. Whatever stands after the model means another model ("Buds2 Pro" is not
     * "Buds2"), and short or vague names don't count: a wrong correction is worse than none.
     */
    internal fun match(device: String, all: List<HeadphoneProfiles.Entry>): HeadphoneProfiles.Entry? {
        val d = squash(device.replace(SERIAL, "")); if (d.length < 5) return null
        return all.mapNotNull { e ->
            val plain = e.name.replace(MODE, ""); val full = squash(plain); val short = squash(plain.substringAfter(' ', ""))
            val part = when { full.length >= 6 && full in d -> full
                short.length >= 8 && short in d || short.length >= 6 && short.any { it.isDigit() } && short.any { it.isLetter() } && short in d -> short
                else -> return@mapNotNull null }
            if (d.substring(d.lastIndexOf(part) + part.length) !in EXTRA) null else Triple(e, part.length, if (plain != e.name) 1 else 0)
        }.sortedWith(compareByDescending<Triple<HeadphoneProfiles.Entry, Int, Int>> { it.second }.thenBy { it.third }).firstOrNull()?.first
    }
    internal fun resetForTest() { job?.cancel(); _now.value = Now(); apply(null, null, false) }
}
