package com.abhi.musicapp.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import com.abhi.musicapp.MainActivity
import com.abhi.musicapp.R
import com.abhi.musicapp.playback.LastQueue
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.components.ArtworkCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Home screen widget: cover, song, previous / play / next. Works with the app closed: play picks up the last queue. */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val now = PlayerManager.state.value
        if (now.hasTrack) { show(ctx, now.mediaId, now.title, now.artist, now.isPlaying); return }
        val hold = goAsync()
        scope.launch(Dispatchers.IO) {
            try { LastQueue.load(ctx)?.let { val s = it.songs[it.index]; draw(ctx, s.id, s.title, s.artist, false) } ?: draw(ctx, -1L, "", "", false) } finally { hold.finish() }
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val act = intent.action
        if (act != PREV && act != TOGGLE && act != NEXT) return super.onReceive(ctx, intent)
        val hold = goAsync()
        scope.launch {
            // The receiver is kept open until the player has taken over, so the system doesn't stop the app in between.
            try {
                withTimeoutOrNull(8_000) {
                    var done = false
                    PlayerManager.command(ctx) { c ->
                        when (act) {
                            PREV -> c.seekToPreviousMediaItem()
                            NEXT -> c.seekToNextMediaItem()
                            else -> if (c.playWhenReady && c.playbackState != androidx.media3.common.Player.STATE_IDLE) c.pause() else { if (c.playbackState == androidx.media3.common.Player.STATE_IDLE) c.prepare(); c.play() }
                        }
                        done = true
                    }
                    while (!done) delay(50)
                    delay(1_500)
                }
            } finally { hold.finish() }
        }
    }

    companion object {
        private const val PREV = "com.abhi.musicapp.widget.PREV"
        private const val TOGGLE = "com.abhi.musicapp.widget.TOGGLE"
        private const val NEXT = "com.abhi.musicapp.widget.NEXT"
        private val scope = CoroutineScope(Dispatchers.Main)
        private var job: Job? = null

        /** Repaints every placed widget. Does nothing when none is placed. */
        fun show(ctx: Context, id: Long, title: String, artist: String, playing: Boolean) {
            val app = ctx.applicationContext
            if (ids(app).isEmpty()) return
            job?.cancel(); job = scope.launch { draw(app, id, title, artist, playing) }
        }

        private fun ids(ctx: Context): IntArray = runCatching { AppWidgetManager.getInstance(ctx)?.getAppWidgetIds(ComponentName(ctx, PlayerWidget::class.java)) }.getOrNull() ?: IntArray(0)

        private suspend fun draw(ctx: Context, id: Long, title: String, artist: String, playing: Boolean) {
            val v = views(ctx, title, artist, playing)
            push(ctx, v)
            val art = runCatching { ArtworkCache.load(ctx, id) }.getOrNull() ?: return
            v.setImageViewBitmap(R.id.w_art, cover(art.image)); v.setViewPadding(R.id.w_art, 0, 0, 0, 0)
            push(ctx, v)
        }

        private fun push(ctx: Context, v: RemoteViews) { runCatching { AppWidgetManager.getInstance(ctx).updateAppWidget(ComponentName(ctx, PlayerWidget::class.java), v) } }

        internal fun views(ctx: Context, title: String, artist: String, playing: Boolean): RemoteViews = RemoteViews(ctx.packageName, R.layout.widget_player).apply {
            setTextViewText(R.id.w_title, title.ifBlank { "Just Music" })
            setTextViewText(R.id.w_artist, if (title.isBlank()) "Tap to choose a song" else artist.ifBlank { "Unknown artist" })
            setImageViewResource(R.id.w_art, R.drawable.hi_music_note)
            val pad = (14 * ctx.resources.displayMetrics.density).toInt(); setViewPadding(R.id.w_art, pad, pad, pad, pad)
            setImageViewResource(R.id.w_play, if (playing) R.drawable.hi_pause else R.drawable.hi_play)
            setContentDescription(R.id.w_play, if (playing) "Pause" else "Play")
            setViewVisibility(R.id.w_controls, if (title.isBlank()) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            setOnClickPendingIntent(R.id.w_prev, button(ctx, PREV, 1)); setOnClickPendingIntent(R.id.w_play, button(ctx, TOGGLE, 2)); setOnClickPendingIntent(R.id.w_next, button(ctx, NEXT, 3))
        }

        private fun button(ctx: Context, action: String, n: Int) = PendingIntent.getBroadcast(ctx, n,
            Intent(ctx, PlayerWidget::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** A small rounded copy: widgets may only carry little images. */
        private fun cover(img: androidx.compose.ui.graphics.ImageBitmap): Bitmap {
            val n = 192; val src = img.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
            val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(out)
            val side = minOf(src.width, src.height); val x = (src.width - side) / 2; val y = (src.height - side) / 2
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            c.drawRoundRect(0f, 0f, n.toFloat(), n.toFloat(), 36f, 36f, p)
            p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
            c.drawBitmap(src, android.graphics.Rect(x, y, x + side, y + side), android.graphics.Rect(0, 0, n, n), p)
            return out
        }
    }
}
