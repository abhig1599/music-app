package com.abhi.musicapp.ui.components

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Album art for a song on the device, plus its overall tone. Loaded off the main thread and cached by media id. */
object ArtworkCache {
    class Art(val image: ImageBitmap, val tone: Color)

    private const val SIZE_PX = 192
    private val cache = object : android.util.LruCache<Long, Any>(64) {}
    private val NONE = Any()

    fun peek(id: Long): Art? = cache.get(id) as? Art

    suspend fun load(ctx: Context, id: Long): Art? {
        cache.get(id)?.let { return it as? Art }
        if (id < 0) {
            // Online song: its cover comes from the web. A failed download is not remembered, so it is tried again later.
            val url = com.abhi.musicapp.online.OnlineTracks.get(id)?.artUrl ?: return null
            return loadUrl(id, url)
        }
        val art = withContext(Dispatchers.IO) { runCatching { decode(ctx, id) }.getOrNull() }?.let { Art(it.asImageBitmap(), toneOf(it)) }
        cache.put(id, art ?: NONE)
        return art
    }

    /** A cover from the web, kept under [key]. */
    suspend fun loadUrl(key: Long, url: String): Art? {
        (cache.get(key) as? Art)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = com.abhi.musicapp.online.Net.bytes(url, "Cover art", 4_000_000)
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                o.inSampleSize = generateSequence(1) { it * 2 }.first { minOf(o.outWidth, o.outHeight) / (it * 2) < SIZE_PX }
                o.inJustDecodeBounds = false
                wide(url, android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o))
            }.getOrNull()
        } ?: return null
        return Art(bmp.asImageBitmap(), toneOf(bmp)).also { cache.put(key, it) }
    }

    /** YouTube's 4:3 pictures are wide ones with a black bar above and below: only the picture is kept. */
    internal fun wide(url: String, b: Bitmap?): Bitmap? {
        if (b == null || "ytimg.com" !in url || b.width * 3 != b.height * 4) return b
        val h = b.width * 9 / 16; return Bitmap.createBitmap(b, 0, (b.height - h) / 2, b.width, h)
    }

    private val large = android.util.LruCache<Long, ImageBitmap>(3)
    fun peekLarge(id: Long): ImageBitmap? = large.get(id)
    /** A cover big enough to fill the player. Null without one, or when it can't be fetched. */
    suspend fun loadLarge(ctx: Context, id: Long): ImageBitmap? {
        large.get(id)?.let { return it }
        if (id >= 0) return withContext(Dispatchers.IO) { runCatching { decode(ctx, id, 1000) }.getOrNull() }?.asImageBitmap()?.also { large.put(id, it) }
        val url = com.abhi.musicapp.online.OnlineTracks.get(id)?.artUrl?.replace(Regex("/\\d+x\\d+bb"), "/900x900bb") ?: return null
        return withContext(Dispatchers.IO) { runCatching {
            val bytes = com.abhi.musicapp.online.Net.bytes(url, "Cover art", 6_000_000)
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            o.inSampleSize = generateSequence(1) { it * 2 }.first { minOf(o.outWidth, o.outHeight) / (it * 2) < 600 }; o.inJustDecodeBounds = false
            wide(url, android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o))?.asImageBitmap()
        }.getOrNull() }?.also { large.put(id, it) }
    }

    private fun decode(ctx: Context, id: Long, px: Int = SIZE_PX): Bitmap? {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            return ctx.contentResolver.loadThumbnail(uri, android.util.Size(px, px), null)
        }
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            val bytes = r.embeddedPicture ?: return null
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = if (px > SIZE_PX) 1 else 4 }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } finally { r.release() }
    }

    /**
     * The colour a cover reads as from a distance: an average over a 12x12 sample in which saturated, mid-bright pixels
     * count most, so a red jacket on a grey wall reads red, not grey.
     */
    internal fun toneOf(b: Bitmap): Color {
        val s = Bitmap.createScaledBitmap(b, 12, 12, true)
        var r = 0.0; var g = 0.0; var bl = 0.0; var w = 0.0
        val hsv = FloatArray(3)
        for (y in 0 until 12) for (x in 0 until 12) {
            val c = s.getPixel(x, y)
            android.graphics.Color.colorToHSV(c, hsv)
            val weight = 0.15 + hsv[1] * (1.0 - kotlin.math.abs(hsv[2] - 0.6))
            r += android.graphics.Color.red(c) * weight; g += android.graphics.Color.green(c) * weight; bl += android.graphics.Color.blue(c) * weight; w += weight
        }
        if (s !== b) s.recycle()
        return Color((r / w / 255).toFloat(), (g / w / 255).toFloat(), (bl / w / 255).toFloat())
    }
}

/** Album art if the device has it, faded in when it arrives; otherwise a quiet panel tile with a note. */
@Composable
fun ArtworkThumb(mediaId: Long?, size: Dp, corner: Dp, modifier: Modifier = Modifier, /** Without its colours: the song is not playing. */ grey: Boolean = false) {
    val ctx = LocalContext.current
    val preview = LocalInspectionMode.current
    val art by produceState(initialValue = mediaId?.let { ArtworkCache.peek(it) }, mediaId) {
        if (!preview && mediaId != null && value == null) value = ArtworkCache.load(ctx, mediaId)
    }
    val shown by animateFloatAsState(if (art != null) 1f else 0f, tween(180), label = "artIn")
    Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(Panel), contentAlignment = Alignment.Center) {
        if (art == null) Icon(androidx.compose.ui.res.painterResource(musicBlob(mediaId)), contentDescription = null, tint = GrayText, modifier = Modifier.size(size * 0.68f))
        art?.let { Image(it.image, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = if (grey) GreyFilter else null, modifier = Modifier.fillMaxSize().alpha(if (grey) shown * 0.8f else shown)) }
    }
}

/** A cover from a web address (albums and podcasts in Discover), or the quiet mark until it arrives. */
@Composable
fun UrlThumb(url: String?, seed: String, size: Dp, corner: Dp, modifier: Modifier = Modifier, grey: Boolean = false) {
    val preview = LocalInspectionMode.current
    val key = Long.MIN_VALUE + (seed.hashCode().toLong() and 0xffffffffL)
    val art by produceState(initialValue = ArtworkCache.peek(key), key, url) {
        if (!preview && url != null && value == null) value = ArtworkCache.loadUrl(key, url)
    }
    Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(Panel), contentAlignment = Alignment.Center) {
        val a = art
        if (a == null) Icon(androidx.compose.ui.res.painterResource(musicBlob(seed)), contentDescription = null, tint = GrayText, modifier = Modifier.size(size * 0.68f))
        else Image(a.image, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = if (grey) GreyFilter else null, modifier = Modifier.fillMaxSize().alpha(if (grey) 0.8f else 1f))
    }
}

private val GreyFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0.4f) })

/**
 * A song's cover melted into soft colour, to sit behind things. Made by shrinking it to a few pixels and stretching that
 * smoothly, which looks blurred on every Android version. Plain [fallback] until there is a cover.
 */
@Composable
fun ArtBackdrop(mediaId: Long?, fallback: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val preview = LocalInspectionMode.current
    val soft by produceState<ImageBitmap?>(null, mediaId) {
        if (!preview && mediaId != null) value = (ArtworkCache.peek(mediaId) ?: ArtworkCache.load(ctx, mediaId))?.let { art ->
            withContext(Dispatchers.Default) { runCatching {
                val src = art.image.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
                Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(src, 7, 7, true), 56, 56, true).asImageBitmap()
            }.getOrNull() }
        }
    }
    androidx.compose.animation.Crossfade(soft, modifier.background(fallback), tween(420), label = "backdrop") { b ->
        if (b != null) Image(b, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.High, modifier = Modifier.fillMaxSize())
    }
}
