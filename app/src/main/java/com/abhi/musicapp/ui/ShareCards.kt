package com.abhi.musicapp.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.abhi.musicapp.library.ListenLog
import java.io.File

/** Pictures to share: chosen lyric lines, and the listening recap. Drawn on the phone in the app's own colours. */
object ShareCards {
    private const val W = 1080
    private const val PAD = 88f
    private const val BG = 0xFF262624.toInt()
    private const val PANEL = 0xFF30302E.toInt()
    private const val INK = 0xFFFAF9F5.toInt()
    private const val MUTED = 0xFFA6A39A.toInt()
    private const val ACCENT = 0xFFFF6603.toInt()

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    private fun text(s: String, p: TextPaint, width: Int, lines: Int = 20) = StaticLayout.Builder.obtain(s, 0, s.length, p, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.18f).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
    private fun Canvas.put(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }

    fun lyrics(lines: List<String>, title: String, artist: String, cover: Bitmap?): Bitmap {
        val inner = (W - 2 * PAD).toInt()
        val words = lines.joinToString("\n")
        // The largest size at which every chosen line fits.
        val body = listOf(84f, 72f, 62f, 54f, 46f).map { text(words, paint(it, bold = true), inner, 40) }.let { l -> l.firstOrNull { it.height <= 860 } ?: l.last() }
        val h = maxOf(1080, (PAD + 150 + 72 + body.height + 72 + 50 + PAD).toInt())
        val out = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(BG)
        var x = PAD
        if (cover != null) { drawCover(c, cover, PAD, PAD, 150f); x += 150 + 32 }
        val room = (W - PAD - x).toInt()
        c.put(text(title, paint(44f, bold = true), room, 1), x, PAD + 28); c.put(text(artist, paint(36f, MUTED), room, 1), x, PAD + 88)
        c.put(body, PAD, PAD + 150 + 72)
        sign(c, h)
        return out
    }

    fun recap(heading: String, s: ListenLog.Stats): Bitmap {
        val h = 1500; val out = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(BG)
        val inner = (W - 2 * PAD).toInt()
        c.put(text(heading, paint(44f, MUTED), inner, 1), PAD, PAD)
        c.put(text(formatUsage(s.totalMs), paint(150f, bold = true), inner, 1), PAD, PAD + 70)
        c.put(text("${s.plays} plays, ${s.songs} songs, ${s.artists} artists", paint(38f, MUTED), inner, 1), PAD, PAD + 270)
        fun list(name: String, rows: List<ListenLog.Top>, y: Float) {
            c.drawRoundRect(PAD - 32, y, W - PAD + 32, y + 440, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PANEL })
            c.put(text(name, paint(34f, MUTED), inner, 1), PAD, y + 30)
            rows.take(5).forEachIndexed { i, r ->
                c.put(text("${i + 1}", paint(40f, if (i == 0) ACCENT else MUTED, true), 60, 1), PAD, y + 92 + i * 66)
                c.put(text(r.name, paint(40f, bold = i == 0), inner - 70, 1), PAD + 70, y + 92 + i * 66)
            }
        }
        list("Top songs", s.topSongs, 440f); list("Top artists", s.topArtists, 912f)
        sign(c, h)
        return out
    }

    private fun sign(c: Canvas, h: Int) {
        c.drawCircle(PAD + 11, h - PAD + 2, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT })
        c.drawText("Just Music", PAD + 38, h - PAD + 14, paint(34f, MUTED))
    }

    private fun drawCover(c: Canvas, b: Bitmap, x: Float, y: Float, size: Float) {
        val src = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val side = minOf(src.width, src.height)
        val m = android.graphics.Matrix().apply { setTranslate(-(src.width - side) / 2f, -(src.height - side) / 2f); postScale(size / side, size / side); postTranslate(x, y) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.shader = android.graphics.BitmapShader(src, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
        c.drawRoundRect(x, y, x + size, y + size, 28f, 28f, p)
    }

    /** Opens the phone's share sheet with [b]. */
    fun share(ctx: Context, b: Bitmap, name: String) {
        val dir = File(ctx.cacheDir, "cards").apply { mkdirs() }
        val f = File(dir, "$name.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", f)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("", uri)
        ctx.startActivity(Intent.createChooser(send, "Share picture").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
