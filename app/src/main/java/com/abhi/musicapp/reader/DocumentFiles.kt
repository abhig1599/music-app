package com.abhi.musicapp.reader

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** The kinds of document Read Doc accepts. Anything else (apps, scripts, archives, media) is refused. */
enum class DocKind(val label: String) { PDF("PDF"), DOCX("Word"), DOC("Word 97-2003"), ODT("OpenDocument"), RTF("RTF"), TEXT("Text"), GOOGLE_DOC("Google Docs") }

/**
 * Document-only limiter and text extraction for Read Doc. Only the types below are offered in the picker and
 * accepted after picking (checked by both the reported type and the file extension). Executables and scripts are
 * refused even if a file manager labels them as text. PDFs go to Gemini for their text; every other kind is read
 * on the phone.
 */
object DocumentFiles {
    /** Offered in the system picker. */
    val PICKER_TYPES = arrayOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/msword",
        "application/vnd.oasis.opendocument.text",
        "application/rtf", "text/rtf",
        "text/plain", "text/markdown", "text/csv",
        "application/vnd.google-apps.document",
    )

    private val EXT = mapOf(
        "pdf" to DocKind.PDF, "docx" to DocKind.DOCX, "doc" to DocKind.DOC, "odt" to DocKind.ODT, "rtf" to DocKind.RTF,
        "txt" to DocKind.TEXT, "md" to DocKind.TEXT, "markdown" to DocKind.TEXT, "csv" to DocKind.TEXT, "text" to DocKind.TEXT,
    )

    /** Never accepted, whatever their reported type. */
    private val BLOCKED_EXT = setOf("apk", "apks", "xapk", "aab", "exe", "msi", "bat", "cmd", "com", "sh", "bash", "ps1", "vbs", "js", "jar",
        "dex", "so", "bin", "elf", "dll", "app", "dmg", "deb", "rpm", "py", "pl", "rb", "php", "zip", "rar", "7z", "html", "htm", "svg")

    /** What kind of document this is, or null when it is not an accepted document. */
    fun kindOf(name: String, mime: String?): DocKind? {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in BLOCKED_EXT) return null
        val m = mime?.lowercase().orEmpty()
        if (m.contains("android.package-archive") || m.contains("executable") || m.contains("x-sh") || m.contains("javascript")) return null
        return when {
            m == "application/vnd.google-apps.document" -> DocKind.GOOGLE_DOC
            m == "application/pdf" -> DocKind.PDF
            m == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> DocKind.DOCX
            m == "application/msword" -> DocKind.DOC
            m == "application/vnd.oasis.opendocument.text" -> DocKind.ODT
            m == "application/rtf" || m == "text/rtf" -> DocKind.RTF
            m.startsWith("text/") && ext in EXT -> EXT[ext]
            m.startsWith("text/") && ext.isEmpty() -> DocKind.TEXT
            else -> EXT[ext] // some providers report application/octet-stream: trust a known document extension only
        }
    }

    /** Bytes of the document; a Google Docs file is exported by Drive as plain text (or PDF) first. Returns (bytes, kind to read as). */
    fun open(ctx: Context, uri: Uri, kind: DocKind): Pair<ByteArray, DocKind> {
        val cr = ctx.contentResolver
        if (kind == DocKind.GOOGLE_DOC || isVirtual(ctx, uri)) {
            val types = cr.getStreamTypes(uri, "*/*").orEmpty()
            for ((t, as_) in listOf("text/plain" to DocKind.TEXT, "application/pdf" to DocKind.PDF,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to DocKind.DOCX)) {
                if (types.any { it == t }) {
                    val bytes = cr.openTypedAssetFileDescriptor(uri, t, null)?.createInputStream()?.use { it.readBytes() }
                    if (bytes != null) return bytes to as_
                }
            }
            throw ReaderApiException("Google Drive didn't offer this document as text or PDF. Download it as .docx or .pdf and pick that file.")
        }
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw ReaderApiException("The file could not be opened.")
        return bytes to kind
    }

    private fun isVirtual(ctx: Context, uri: Uri): Boolean = runCatching {
        if (!DocumentsContract.isDocumentUri(ctx, uri)) return false
        ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { c ->
            c.moveToFirst() && (c.getInt(0) and DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT) != 0
        } ?: false
    }.getOrDefault(false)

    /** Text of a non-PDF document, read on the phone. */
    fun localText(bytes: ByteArray, kind: DocKind): String = when (kind) {
        DocKind.TEXT -> String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        DocKind.DOCX -> xmlText(zipEntry(bytes, "word/document.xml"), paragraph = "w:p", run = "w:t", tab = "w:tab", br = "w:br")
        DocKind.ODT -> xmlText(zipEntry(bytes, "content.xml"), paragraph = "text:p|text:h", run = null, tab = "text:tab", br = "text:line-break")
        DocKind.RTF -> rtfText(String(bytes, Charsets.ISO_8859_1))
        DocKind.DOC -> legacyWordText(bytes)
        DocKind.PDF, DocKind.GOOGLE_DOC -> throw IllegalArgumentException("not a local kind")
    }.trim().ifEmpty { throw ReaderApiException("No readable text was found in this document.") }

    private fun zipEntry(bytes: ByteArray, name: String): String {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name == name) return z.readBytes().toString(Charsets.UTF_8) }
        }
        throw ReaderApiException("This file isn't a readable document (it may be damaged or password protected).")
    }

    /** Paragraph-aware text from WordprocessingML / ODF XML, without a parser library. */
    internal fun xmlText(xml: String, paragraph: String, run: String?, tab: String, br: String): String {
        var s = xml
        s = s.replace(Regex("<($tab)\\b[^>]*/>"), "\t").replace(Regex("<($br)\\b[^>]*/>"), "\n")
        s = s.replace(Regex("</($paragraph)>"), "\n\n")
        s = if (run != null) {
            // Keep only the text runs (w:t), which hold the visible words.
            val sb = StringBuilder()
            Regex("<$run\\b[^>]*>(.*?)</$run>|(\n\n|\t|\n)", RegexOption.DOT_MATCHES_ALL).findAll(s).forEach { m -> sb.append(m.groupValues[1].ifEmpty { m.groupValues[2] }) }
            sb.toString()
        } else s.replace(Regex("<[^>]+>"), "")
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
            .replace(Regex("\n{3,}"), "\n\n")
    }

    /** Plain text from RTF: groups like fonts and colours dropped, control words removed, escapes decoded. */
    internal fun rtfText(rtf: String): String {
        val out = StringBuilder(); var i = 0; var depth = 0; val skipDepth = ArrayList<Int>()
        while (i < rtf.length) {
            val c = rtf[i]
            when {
                c == '{' -> { depth++; i++ }
                c == '}' -> { if (skipDepth.isNotEmpty() && skipDepth.last() == depth) skipDepth.removeAt(skipDepth.size - 1); depth--; i++ }
                c == '\\' -> {
                    val m = Regex("""\\([a-z]+)(-?\d+)? ?|\\'([0-9a-fA-F]{2})|\\(.)""").find(rtf, i)
                    if (m == null || m.range.first != i) { i++; continue }
                    val word = m.groupValues[1]
                    when {
                        m.groupValues[3].isNotEmpty() -> if (skipDepth.isEmpty()) out.append(m.groupValues[3].toInt(16).toChar())
                        word in setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "footer", "generator") -> skipDepth.add(depth)
                        word == "par" || word == "line" -> if (skipDepth.isEmpty()) out.append('\n')
                        word == "tab" -> if (skipDepth.isEmpty()) out.append('\t')
                        word.isEmpty() && m.groupValues[4] == "*" -> skipDepth.add(depth)
                        word.isEmpty() && m.groupValues[4] in setOf("{", "}", "\\") -> if (skipDepth.isEmpty()) out.append(m.groupValues[4])
                    }
                    i = m.range.last + 1
                }
                c == '\r' || c == '\n' -> i++
                else -> { if (skipDepth.isEmpty() && depth > 0) out.append(c); i++ }
            }
        }
        return out.toString()
    }

    /**
     * Readable text from a Word 97-2003 .doc without a parser: the document text is stored as UTF-16 or single-byte
     * runs, so this keeps runs of real words (at least four letters long) in order. Good for ordinary documents;
     * complex layouts read better saved as .docx.
     */
    internal fun legacyWordText(bytes: ByteArray): String {
        fun runs(chars: CharSequence) = Regex("""[\p{L}\p{N}][\p{L}\p{N}\p{P}\p{Zs}]{3,}""").findAll(chars).map { it.value.trim() }.filter { it.count(Char::isLetter) >= 3 }.toList()
        val utf16 = String(bytes, Charsets.UTF_16LE)
        val a = runs(utf16)
        val b = runs(String(bytes, Charsets.ISO_8859_1))
        val best = if (a.sumOf { it.length } >= b.sumOf { it.length }) a else b
        return best.joinToString("\n")
    }

    /**
     * Text of a PDF, read on the phone (PdfBox-Android). Null when the PDF has no text layer (scanned pages are
     * pictures of text), in which case only an AI reader can read it.
     */
    fun pdfText(ctx: Context, bytes: ByteArray): String? = runCatching {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
        com.tom_roush.pdfbox.pdmodel.PDDocument.load(bytes).use { doc ->
            if (doc.isEncrypted) throw ReaderApiException("This PDF is password protected.")
            com.tom_roush.pdfbox.text.PDFTextStripper().apply { sortByPosition = true }.getText(doc)
        }
    }.getOrElse { if (it is ReaderApiException) throw it else null }
        ?.replace(Regex("[ \\t]+\\n"), "\n")?.trim()?.takeIf { t -> t.count { it.isLetter() } >= 20 }
}
