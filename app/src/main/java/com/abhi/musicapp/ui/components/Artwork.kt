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
        if (id < 0) return null
        cache.get(id)?.let { return it as? Art }
        val art = withContext(Dispatchers.IO) { runCatching { decode(ctx, id) }.getOrNull() }?.let { Art(it.asImageBitmap(), toneOf(it)) }
        cache.put(id, art ?: NONE)
        return art
    }

    private fun decode(ctx: Context, id: Long): Bitmap? {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            return ctx.contentResolver.loadThumbnail(uri, android.util.Size(SIZE_PX, SIZE_PX), null)
        }
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            val bytes = r.embeddedPicture ?: return null
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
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
fun ArtworkThumb(mediaId: Long?, size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val preview = LocalInspectionMode.current
    val art by produceState(initialValue = mediaId?.let { ArtworkCache.peek(it) }, mediaId) {
        if (!preview && mediaId != null && value == null) value = ArtworkCache.load(ctx, mediaId)
    }
    val shown by animateFloatAsState(if (art != null) 1f else 0f, tween(180), label = "artIn")
    Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(Panel), contentAlignment = Alignment.Center) {
        if (art == null) Icon(androidx.compose.ui.res.painterResource(musicBlob(mediaId)), contentDescription = null, tint = GrayText, modifier = Modifier.size(size * 0.68f))
        art?.let { Image(it.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(shown)) }
    }
}
