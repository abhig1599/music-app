package com.abhi.justmusic

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.abhi.justmusic.res.Res
import com.abhi.justmusic.res.music_blob_1
import com.abhi.justmusic.res.music_blob_2
import com.abhi.justmusic.res.music_blob_3
import com.abhi.justmusic.res.music_blob_4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** Covers: the picture inside the file, or, for the songs that come with the app (negative ids), one drawn here. */
object Covers {
    private val kept = HashMap<Long, ImageBitmap?>()
    private val soft = HashMap<Long, ImageBitmap?>()
    fun peek(song: Song): ImageBitmap? = kept[song.id]
    suspend fun load(song: Song): ImageBitmap? = if (song.id in kept) kept[song.id] else {
        val made = withContext(Dispatchers.Default) { runCatching { if (song.id < 0) drawn((-song.id - 1).toInt()) else song.art?.decodeToImageBitmap() }.getOrNull() }
        if (kept.size > 200) kept.clear(); kept[song.id] = made; made
    }
    /** The cover's own colours, a few soft patches of them. */
    suspend fun backdrop(song: Song): ImageBitmap? = soft.getOrPut(song.id) { load(song)?.let { c -> withContext(Dispatchers.Default) { shrink(shrink(c, 7), 56) } } }

    private fun shrink(from: ImageBitmap, to: Int): ImageBitmap = ImageBitmap(to, to).also { out ->
        val side = minOf(from.width, from.height)
        Canvas(out).drawImageRect(from, IntOffset((from.width - side) / 2, (from.height - side) / 2), IntSize(side, side), IntOffset.Zero, IntSize(to, to), Paint().apply { filterQuality = FilterQuality.High })
    }

    private val inks = listOf(0xFF262624 to 0xFFFF6603, 0xFFF0EEE6 to 0xFF262624, 0xFFFF6603 to 0xFFFAF9F5, 0xFF1F3D3A to 0xFFB8E0C8, 0xFFE9D8C4 to 0xFFB5482A, 0xFF2B2A4C to 0xFFE6B8FF)
    private val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    internal fun drawn(i: Int): ImageBitmap {
        val n = 48; val px = 12f; val out = ImageBitmap((n * px).toInt(), (n * px).toInt()); val c = Canvas(out); val (bg, fg) = inks[i % inks.size]
        c.drawRect(Rect(0f, 0f, n * px, n * px), Paint().apply { color = Color(bg) }); val p = Paint().apply { color = Color(fg); isAntiAlias = false }
        for (y in 0 until n) for (x in 0 until n) {
            val u = (x - n / 2f) / n * 2; val v = (y - n / 2f) / n * 2; val r = hypot(u, v)
            val g = when (i % 5) { 0 -> 1.1f - r * 1.25f + 0.25f * sin(v * 9); 1 -> 0.5f + 0.5f * sin(v * 7 + sin(u * 4) * 1.6f); 2 -> if (r < 0.62f) 0.35f + v * 0.8f else 0.05f; 3 -> 0.5f + 0.5f * sin(r * 15); else -> 0.9f - abs(u * 1.2f + sin(v * 5) * 0.35f) * 1.6f }
            if (g > (bayer[(y % 4) * 4 + x % 4] + 0.5f) / 16f) c.drawRect(Rect(x * px, y * px, (x + 1) * px, (y + 1) * px), p)
        }
        return out
    }
}

private val blobs = listOf(Res.drawable.music_blob_1, Res.drawable.music_blob_2, Res.drawable.music_blob_3, Res.drawable.music_blob_4)

/** The cover filling its place; the app's own mark when there is none. */
@Composable
fun Cover(song: Song, modifier: Modifier) {
    val art by produceState(Covers.peek(song), song.id) { value = Covers.load(song) }
    Box(modifier.background(if (Palette.isDark) Palette.raised else Palette.dimTick), contentAlignment = Alignment.Center) {
        val a = art
        if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(blobs[song.id.mod(blobs.size)]), null, tint = GrayText, modifier = Modifier.fillMaxSize(0.62f))
    }
}

@Composable
fun Thumb(song: Song, size: Dp, corner: Dp, modifier: Modifier = Modifier) = Cover(song, modifier.size(size).clip(RoundedCornerShape(corner)))

@Composable
fun Backdrop(song: Song?, fallback: Color, modifier: Modifier) {
    val soft by produceState<ImageBitmap?>(null, song?.id) { value = song?.let { Covers.backdrop(it) } }
    Crossfade(soft, modifier.background(fallback), tween(420), label = "backdrop") { b -> if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
}
