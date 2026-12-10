package com.abhi.musicapp.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import com.abhi.musicapp.ui.theme.Palette

/**
 * Matte grain: a fixed 96px tile of fine noise repeated over the area, drawn above the fill and below the content.
 * It is deterministic (same seed every launch) so render tests stay stable, and it costs one shader per surface.
 * Light grain on Ink, dark grain on Light; the strength comes from the palette.
 */
fun Modifier.grain(shape: androidx.compose.ui.graphics.Shape? = null): Modifier = composed {
    val p = Palette
    val tint = if (p.isDark) Color.White else Color.Black
    val alpha = p.grain
    drawWithCache {
        val brush = ShaderBrush(ImageShader(GrainTile.bitmap, TileMode.Repeated, TileMode.Repeated))
        val outline = shape?.createOutline(size, layoutDirection, this)
        onDrawWithContent {
            val paint: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                drawRect(brush = brush, alpha = alpha, colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint, androidx.compose.ui.graphics.BlendMode.SrcIn))
            }
            if (outline != null) {
                val path = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }
                clipPath(path) { paint() }
            } else paint()
            drawContent()
        }
    }
}

internal object GrainTile {
    private const val SIZE = 96
    val bitmap: ImageBitmap by lazy {
        val rnd = java.util.Random(0x6D757369L) // fixed seed: identical grain every run
        val px = IntArray(SIZE * SIZE) {
            // Sparse, soft specks: most pixels transparent, the rest a low random alpha.
            val v = rnd.nextFloat()
            val a = if (v < 0.55f) 0 else ((v - 0.55f) / 0.45f * 255f).toInt()
            (a shl 24) or 0x00FFFFFF
        }
        android.graphics.Bitmap.createBitmap(px, SIZE, SIZE, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
