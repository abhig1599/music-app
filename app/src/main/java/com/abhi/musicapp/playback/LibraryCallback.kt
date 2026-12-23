package com.abhi.musicapp.playback

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.abhi.musicapp.library.LibraryRepository
import com.abhi.musicapp.library.PlayCounts
import com.abhi.musicapp.library.PlaylistStore
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.library.SongSort
import com.abhi.musicapp.library.SortOrder
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * What a car (Android Auto) sees: All songs, Recently added, Most played and the playlists, plus "play <something>" by
 * voice. Also hands back the last queue when a headset button or the system asks to resume. Only this app, the system
 * and the car may read the library; any other app that connects gets the ordinary transport buttons and nothing more.
 */
@OptIn(UnstableApi::class)
internal class LibraryCallback(private val ctx: Context) : MediaLibrarySession.Callback {
    private val worker = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    fun close() { worker.shutdownNow() }

    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
        if (mayBrowse(session, controller)) super.onConnect(session, controller)
        else MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS).build()

    private fun mayBrowse(session: MediaSession, c: MediaSession.ControllerInfo) = c.packageName == ctx.packageName || c.isTrusted ||
        session.isAutoCompanionController(c) || session.isAutomotiveController(c) || session.isMediaNotificationController(c)

    override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
        Futures.immediateFuture(if (mayBrowse(session, browser)) LibraryResult.ofItem(folder(ROOT, "Just Music"), params) else LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))

    override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?):
        ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        if (!mayBrowse(session, browser)) return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
        return worker.submit(Callable {
            val items = when (parentId) {
                ROOT -> listOf(folder("all", "All songs"), folder("new", "Recently added"), folder("top", "Most played"), folder("playlists", "Playlists"))
                "playlists" -> PlaylistStore(ctx).load().map { folder("pl:" + it.name, it.name) }
                else -> songsIn(parentId).map { carItem(parentId, it) }
            }
            LibraryResult.ofItemList(items.drop((page.toLong() * pageSize).coerceIn(0, items.size.toLong()).toInt()).take(pageSize), params)
        })
    }

    override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> {
        if (!mayBrowse(session, browser)) return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
        return worker.submit(Callable {
            val (list, id) = split(mediaId) ?: ("all" to mediaId.toLongOrNull())
            songsIn(list).firstOrNull { it.id == id }?.let { LibraryResult.ofItem(carItem(list, it), null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        })
    }

    /** The app sends complete items: used as they are. The car sends only an id or the words spoken: turned into songs here. */
    override fun onSetMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, items: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long):
        ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        if (items.all { it.localConfiguration != null }) return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(items, startIndex, startPositionMs))
        return worker.submit(Callable {
            val one = items.singleOrNull()
            val at = one?.let { split(it.mediaId) }
            if (at != null) { // a song tapped in the car: play the list it was in, from that song
                val songs = songsIn(at.first)
                MediaSession.MediaItemsWithStartPosition(songs.map { mediaItemOf(it) }, songs.indexOfFirst { it.id == at.second }.coerceAtLeast(0), startPositionMs)
            } else MediaSession.MediaItemsWithStartPosition(items.flatMap { resolve(it) }, 0, startPositionMs)
        })
    }

    override fun onAddMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
        if (items.all { it.localConfiguration != null }) Futures.immediateFuture(items)
        else worker.submit(Callable { items.flatMap { resolve(it) }.toMutableList() })

    override fun onPlaybackResumption(session: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
        worker.submit(Callable {
            val s = LastQueue.load(ctx) ?: throw UnsupportedOperationException("nothing to resume")
            MediaSession.MediaItemsWithStartPosition(s.songs.map { mediaItemOf(it) }, s.index, s.positionMs)
        })

    private fun resolve(item: MediaItem): List<MediaItem> {
        if (item.localConfiguration != null) return listOf(item)
        val said = item.requestMetadata.searchQuery
        val songs = if (said != null) find(LibraryRepository.querySongs(ctx), said)
            else (split(item.mediaId)?.second ?: item.mediaId.toLongOrNull())?.let { id -> LibraryRepository.querySongs(ctx).filter { it.id == id } }.orEmpty()
        return songs.map { mediaItemOf(it) }
    }

    private fun songsIn(list: String): List<Song> {
        val all = LibraryRepository.querySongs(ctx)
        return when {
            list == "new" -> SongSort.apply(all, SortOrder.NEWEST).take(100)
            list == "top" -> SongSort.apply(all.filter { PlayCounts.get(ctx, it.id) > 0 }, SortOrder.MOST_PLAYED) { PlayCounts.get(ctx, it) }.take(100)
            list.startsWith("pl:") -> { val byId = all.associateBy { it.id }; PlaylistStore(ctx).load().firstOrNull { it.name == list.drop(3) }?.songIds.orEmpty().mapNotNull { byId[it] } }
            else -> SongSort.apply(all, SortOrder.A_TO_Z)
        }
    }

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setExtras(Bundle.EMPTY).build()).build()
    private fun carItem(list: String, s: Song) = mediaItemOf(s).buildUpon().setMediaId("$list$SEP${s.id}").build()

    companion object {
        private const val ROOT = "root"
        private const val SEP = "#"
        internal fun split(id: String): Pair<String, Long>? {
            val at = id.lastIndexOf(SEP); if (at <= 0) return null
            return id.substring(at + 1).toLongOrNull()?.let { id.substring(0, at) to it }
        }
        /** Spoken words to songs: every word must appear in the title, artist or album; no words means everything. */
        internal fun find(all: List<Song>, said: String): List<Song> {
            val words = said.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() && it != "by" }
            return all.filter { s -> val hay = "${s.title} ${s.artist} ${s.album}".lowercase(); words.all { it in hay } }
        }
    }
}

/** Play from a headset button with the app closed. Ignored when there is no last queue, so the button never starts an empty player. */
class ResumeReceiver : android.content.BroadcastReceiver() {
    @OptIn(UnstableApi::class)
    override fun onReceive(context: Context, intent: android.content.Intent) {
        if (intent.action == android.content.Intent.ACTION_MEDIA_BUTTON && LastQueue.load(context) != null) androidx.media3.session.MediaButtonReceiver().onReceive(context, intent)
    }
}
