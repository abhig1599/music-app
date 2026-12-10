package com.abhi.musicapp

import com.abhi.musicapp.reader.DocKind
import com.abhi.musicapp.reader.DocumentFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentFilesTest {
    @Test fun onlyDocumentsAreAccepted() {
        assertEquals(DocKind.PDF, DocumentFiles.kindOf("a.pdf", "application/pdf"))
        assertEquals(DocKind.DOCX, DocumentFiles.kindOf("a.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertEquals(DocKind.DOC, DocumentFiles.kindOf("a.doc", "application/msword"))
        assertEquals(DocKind.GOOGLE_DOC, DocumentFiles.kindOf("Notes", "application/vnd.google-apps.document"))
        assertEquals(DocKind.TEXT, DocumentFiles.kindOf("notes.md", "text/markdown"))
        assertEquals(DocKind.DOCX, DocumentFiles.kindOf("a.docx", "application/octet-stream")) // provider without a type
        // Refused: apps, scripts, archives, web pages, media, and executables pretending to be text.
        assertNull(DocumentFiles.kindOf("app.apk", "application/vnd.android.package-archive"))
        assertNull(DocumentFiles.kindOf("setup.exe", "application/octet-stream"))
        assertNull(DocumentFiles.kindOf("run.sh", "text/plain"))
        assertNull(DocumentFiles.kindOf("tool.jar", "application/java-archive"))
        assertNull(DocumentFiles.kindOf("page.html", "text/html"))
        assertNull(DocumentFiles.kindOf("song.mp3", "audio/mpeg"))
        assertNull(DocumentFiles.kindOf("blob", "application/octet-stream"))
    }

    @Test fun readsWordDocx() {
        val xml = """<w:document><w:body><w:p><w:r><w:t>Hello</w:t></w:r><w:r><w:t xml:space="preserve"> world &amp; you</w:t></w:r></w:p><w:p><w:r><w:t>Second</w:t><w:tab/><w:t>para</w:t></w:r></w:p></w:body></w:document>"""
        val bytes = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> z.putNextEntry(ZipEntry("word/document.xml")); z.write(xml.toByteArray()); z.closeEntry() } }.toByteArray()
        assertEquals("Hello world & you\n\nSecond\tpara", DocumentFiles.localText(bytes, DocKind.DOCX))
    }

    @Test fun readsOpenDocument() {
        val xml = """<office:text><text:h>Title</text:h><text:p>Body <text:span>text</text:span></text:p></office:text>"""
        val bytes = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> z.putNextEntry(ZipEntry("content.xml")); z.write(xml.toByteArray()); z.closeEntry() } }.toByteArray()
        assertEquals("Title\n\nBody text", DocumentFiles.localText(bytes, DocKind.ODT))
    }

    @Test fun readsRtf() {
        val rtf = """{\rtf1\ansi{\fonttbl{\f0 Arial;}}{\colortbl;\red0\green0\blue0;}\f0 Hello \b bold\b0  world.\par Caf\'e9 time.}"""
        assertEquals("Hello bold world.\nCafé time.", DocumentFiles.localText(rtf.toByteArray(Charsets.ISO_8859_1), DocKind.RTF))
    }

    @Test fun readsLegacyWordText() {
        val junk = ByteArray(64) { (it * 7).toByte() }
        val body = "The quick brown fox jumps over the lazy dog".toByteArray(Charsets.UTF_16LE)
        val text = DocumentFiles.localText(junk + body + junk, DocKind.DOC)
        assertTrue(text, text.contains("The quick brown fox jumps over the lazy dog"))
    }
}
