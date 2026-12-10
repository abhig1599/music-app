package com.abhi.musicapp.reader

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** A document the reader has turned into a track. It is removed [KEEP_DAYS] after it was made. */
data class ReadItem(val title: String, val uri: String, val mediaId: Long, val createdAt: Long, val durationMs: Long)

/**
 * Read Doc: pick a PDF or text file (40 MB max), get its text from the reader API, speak it in chunks and save the
 * result as one WAV in Music/Read Now, where it plays like any song. Work continues if the user leaves the screen.
 */
object ReadNowEngine {
    const val MAX_BYTES = 40L * 1024 * 1024
    const val KEEP_DAYS = 3
    private const val PREFS = "read_now"

    sealed interface State {
        data object Idle : State
        data class Working(val title: String, val step: String, val fraction: Float) : State
        data class Done(val item: ReadItem) : State
        data class Failed(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private val _items = MutableStateFlow<List<ReadItem>>(emptyList())
    val items: StateFlow<List<ReadItem>> = _items
    private var job: Job? = null

    /** Name and size of a picked document. */
    fun describe(ctx: Context, uri: Uri): Pair<String, Long> {
        var name = "Document"; var size = -1L
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) { name = c.getString(0) ?: name; if (!c.isNull(1)) size = c.getLong(1) }
        }
        return name to size
    }

    fun start(ctx: Context, doc: Uri) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        // No API needed: documents are read on the phone and spoken by the phone's voice. A Gemini or custom API, when
        // added, gives a more natural voice and can read scanned PDFs.
        val api = ReaderConfig.load(app)?.takeIf { it.enabled }
        val (name, size) = describe(app, doc)
        if (size > MAX_BYTES) { _state.value = State.Failed("That file is over 40 MB."); return }
        // Documents only: PDF, Word, Google Docs, OpenDocument, RTF, text. Apps, scripts and anything else are refused.
        val kind = DocumentFiles.kindOf(name, app.contentResolver.getType(doc))
            ?: run { _state.value = State.Failed("Only PDF, Word, Google Docs, OpenDocument, RTF or text files can be read."); return }
        val title = name.substringBeforeLast('.').ifBlank { "Document" }
        _state.value = State.Working(title, "Reading the document", 0f)
        job = scope.launch {
            _state.value = runCatching {
                withContext(Dispatchers.IO) {
                    val (bytes, readAs) = DocumentFiles.open(app, doc, kind)
                    if (bytes.size > MAX_BYTES) throw ReaderApiException("That file is over 40 MB.")
                    // Every kind is read on the phone. Only a PDF without a text layer (scanned pages) needs Gemini.
                    val text = if (readAs == DocKind.PDF) {
                        DocumentFiles.pdfText(app, bytes)
                            ?: if (api != null && api.kind == ReaderKind.GEMINI) ReaderApiClient.documentText(api, bytes, "application/pdf")
                            else throw ReaderApiException("This PDF is scanned pages (pictures of text). Add a Gemini key in Settings > Read Now to read scanned PDFs.")
                    } else DocumentFiles.localText(bytes, readAs)
                    // Fewer, larger parts: each request carries up to ~5 minutes of speech.
                    val chunks = chunkText(text, if (api != null) 4500 else 3500)
                    val rate = ReaderApiClient.SAMPLE_RATE
                    val parts = arrayOfNulls<ByteArray>(chunks.size)
                    val done = java.util.concurrent.atomic.AtomicInteger(0)
                    fun progress(how: String) { _state.value = State.Working(title, "$how: ${done.get()} of ${chunks.size} parts", done.get().toFloat() / chunks.size) }
                    // Gemini speaks up to three parts at once. A busy part gives up after a short retry, and after two
                    // failures with no success Gemini is skipped altogether, so nothing waits on a busy service.
                    if (api != null) {
                        val ok = java.util.concurrent.atomic.AtomicInteger(0); val bad = java.util.concurrent.atomic.AtomicInteger(0)
                        val gate = kotlinx.coroutines.sync.Semaphore(3)
                        progress("Speaking")
                        kotlinx.coroutines.coroutineScope {
                            chunks.indices.map { i -> async(Dispatchers.IO) { gate.withPermit {
                                if (bad.get() >= 2 && ok.get() == 0) return@withPermit
                                try { parts[i] = ReaderApiClient.speak(api, chunks[i]); ok.incrementAndGet(); done.incrementAndGet(); progress("Speaking") }
                                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { bad.incrementAndGet() }
                            } } }.awaitAll()
                        }
                    }
                    // Whatever Gemini couldn't speak (or everything, with no API) is read by the phone's own voice.
                    val missing = chunks.indices.filter { parts[it] == null }
                    if (missing.isNotEmpty()) {
                        val how = if (api == null) "Reading with the phone's voice" else "Gemini is busy, phone voice"
                        progress(how)
                        val local = LocalSpeech.open(app)
                        try {
                            for (i in missing) {
                                val (bytes, r) = local.speak(app, chunks[i])
                                parts[i] = resamplePcm16(bytes, r, rate); done.incrementAndGet(); progress(how)
                            }
                        } finally { local.close() }
                    }
                    val pcm = ByteArrayOutputStream().apply { parts.forEach { write(it!!) } }
                    _state.value = State.Working(title, "Saving the track", 1f)
                    val item = saveTrack(app, title, pcm.toByteArray(), rate)
                    remember(app, item)
                    State.Done(item)
                }
            }.getOrElse { State.Failed(it.message ?: "Reading failed.") }
        }
    }

    fun cancel() { job?.cancel(); _state.value = State.Idle }
    fun dismiss() { if (_state.value !is State.Working) _state.value = State.Idle }

    /** Load the list and delete tracks older than [KEEP_DAYS]. */
    fun refresh(ctx: Context) {
        val now = System.currentTimeMillis()
        val (keep, old) = load(ctx).partition { now - it.createdAt < KEEP_DAYS * 86_400_000L }
        old.forEach { runCatching { ctx.contentResolver.delete(Uri.parse(it.uri), null, null) } }
        if (old.isNotEmpty()) store(ctx, keep)
        _items.value = keep
    }

    fun clearAll(ctx: Context) {
        load(ctx).forEach { runCatching { ctx.contentResolver.delete(Uri.parse(it.uri), null, null) } }
        store(ctx, emptyList()); _items.value = emptyList()
    }

    fun daysLeft(item: ReadItem, now: Long = System.currentTimeMillis()): Int =
        (KEEP_DAYS - ((now - item.createdAt) / 86_400_000L).toInt()).coerceAtLeast(1)

    private fun remember(ctx: Context, item: ReadItem) { val l = listOf(item) + load(ctx); store(ctx, l); _items.value = l }

    private fun load(ctx: Context): List<ReadItem> = runCatching {
        val a = JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", "[]"))
        (0 until a.length()).map { val o = a.getJSONObject(it); ReadItem(o.getString("t"), o.getString("u"), o.getLong("id"), o.getLong("c"), o.optLong("d")) }
    }.getOrDefault(emptyList())

    private fun store(ctx: Context, l: List<ReadItem>) {
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("t", it.title).put("u", it.uri).put("id", it.mediaId).put("c", it.createdAt).put("d", it.durationMs)) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("items", a.toString()).apply()
    }

    /** Write the PCM as a WAV into Music/Read Now so the player and the library can see it. */
    private fun saveTrack(ctx: Context, title: String, pcm: ByteArray, sampleRate: Int = ReaderApiClient.SAMPLE_RATE): ReadItem {
        val wav = wavHeader(pcm.size, sampleRate) + pcm
        val durationMs = pcm.size / 2L * 1000L / sampleRate
        val fileName = title.replace(Regex("[\\\\/:*?\"<>|]"), " ").take(80) + " (Read Now).wav"
        val created = System.currentTimeMillis()
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, "Read Now")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Read Now")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: error("The track could not be saved.")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(wav) } ?: error("The track could not be saved.")
            ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            return ReadItem(title, uri.toString(), uri.lastPathSegment?.toLongOrNull() ?: -1L, created, durationMs)
        }
        val dir = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC), "Read Now").apply { mkdirs() }
        val f = File(dir, fileName); f.writeBytes(wav)
        android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), arrayOf("audio/wav"), null)
        return ReadItem(title, Uri.fromFile(f).toString(), -1L, created, durationMs)
    }
}

/** Split text into pieces the speech model accepts (about [max] characters), breaking at sentence ends where possible. */
internal fun chunkText(text: String, max: Int = 2400): List<String> {
    val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
    if (clean.isEmpty()) return emptyList()
    val out = ArrayList<String>()
    var rest = clean
    while (rest.length > max) {
        val window = rest.substring(0, max)
        val cut = listOf(window.lastIndexOf(". "), window.lastIndexOf("? "), window.lastIndexOf("! "), window.lastIndexOf('\n'))
            .max().takeIf { it > max / 2 }?.plus(1) ?: (window.lastIndexOf(' ').takeIf { it > max / 2 } ?: max)
        out.add(rest.substring(0, cut).trim()); rest = rest.substring(cut).trim()
    }
    if (rest.isNotEmpty()) out.add(rest)
    return out
}

/** 44-byte WAV header for 16-bit mono PCM. */
internal fun wavHeader(dataBytes: Int, sampleRate: Int): ByteArray {
    val b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()); b.putInt(36 + dataBytes); b.put("WAVE".toByteArray())
    b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1); b.putShort(1); b.putInt(sampleRate); b.putInt(sampleRate * 2); b.putShort(2); b.putShort(16)
    b.put("data".toByteArray()); b.putInt(dataBytes)
    return b.array()
}
