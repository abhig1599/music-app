package com.abhi.musicapp.ui.screens

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.abhi.musicapp.library.LibraryRepository
import com.abhi.musicapp.library.Song
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.components.FilterChip
import com.abhi.musicapp.ui.components.IconTile
import com.abhi.musicapp.ui.components.MiniPlayer
import com.abhi.musicapp.ui.modeIn
import com.abhi.musicapp.ui.pressScale
import com.abhi.musicapp.ui.components.ScreenTitle
import com.abhi.musicapp.ui.components.SectionHeader
import com.abhi.musicapp.ui.components.SongRow
import com.abhi.musicapp.ui.components.TickDial
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Orangs

/**
 * Home, matching his Figma "Playlist" home page:
 * header + icon grid + scan dial + Read Doc. row + filter chips + list + mini player.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenPlayer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenFolders: (String?) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    fixture: com.abhi.musicapp.playback.PlayerUiState? = null,
    /** Read Doc tile: documents read aloud by the reader API. */
    onOpenReadDoc: () -> Unit = {},
    /** Your listening tile: the listening page. */
    onOpenListening: () -> Unit = {},
    /** Artists tab row: that artist's songs ("" = untagged). */
    onOpenArtist: (String) -> Unit = {},
    /** Party tile (top-left grid): Group play. */
    onOpenGroupPlay: () -> Unit = {},
    /** The on / off line switch: this page is the offline side, [OnlineHome] the other. [slide] is where its mark is. */
    onGoOnline: () -> Unit = {}, slide: () -> Float = { 0f },
    /** Render-only: supply library contents so the shipped layout (not the design fixture) renders in tests without MediaStore. */
    songsFixture: List<Song>? = null,
    /** Render-only: Figma 'Home page- update avilable' shows an orange header pill. No updater exists, so the app never sets this. */
    updateAvailableFixture: Boolean = false,
    /** Render-only: Figma 'Download add in the home page' draws an orange progress arc around the Download button. No download engine exists. */
    downloadRingFixture: Boolean = false,
) {
    var chip by remember { mutableIntStateOf(0) }
    var songActions by remember { mutableStateOf<Song?>(null) }
    var showSort by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var songs by remember { mutableStateOf<List<Song>>(songsFixture ?: LibraryRepository.lastSongs ?: emptyList()) }
    val livePlayerState by PlayerManager.state.collectAsState()
    val playerState = fixture ?: livePlayerState
    var reload by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(context) {
        val owner = context as? androidx.lifecycle.LifecycleOwner
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) reload++ }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }
    val audioGranted = remember(reload) { LibraryRepository.hasAudioPermission(context) }
    // Playlists already on the phone (media library and .m3u files) are imported in the background on each visit.
    if (!designFixture0(fixture, songsFixture)) LaunchedEffect(audioGranted) {
        if (audioGranted && com.abhi.musicapp.library.PlaylistImport.run(context) > 0) reload++
    }
    var scanning by remember { mutableStateOf(false) }
    var scanNotice by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(scanNotice) { if (scanNotice != null) { kotlinx.coroutines.delay(3500); scanNotice = null } }
    LaunchedEffect(reload) {
        songs = songsFixture ?: LibraryRepository.querySongsAsync(context)
    }

    Box(Modifier.fillMaxSize()) {
    // One LazyColumn for the whole page (user request 2026-11-23, marked screenshot: swiping the tabs/list area
    // must scroll the whole Home page). The mini player stays pinned below; visuals and list behaviour are unchanged.
        // Design-fixture mode only when the Figma player fixture drives the frame alone; a songsFixture renders the shipped layout.
        val designFixture = fixture != null && songsFixture == null
        // Filter chips
        val chips = if (designFixture) listOf("All" to "20", "Folders" to "02", "Playlist" to "06", "Artists" to null) // Figma sample numbers (fixture only)
        else listOf(
            "All" to songs.size.toString().padStart(2, '0'),
            "Folders" to LibraryRepository.folders(songs).size.toString().padStart(2, '0'),
            "Playlist" to remember(reload) { com.abhi.musicapp.library.PlaylistStore(context).load().size }.toString().padStart(2, '0'),
            "Artists" to remember(songs) { artistsOf(songs).size }.toString().padStart(2, '0'),
        )
        val artists = remember(songs) { artistsOf(songs) }
        // Figma Frame 4: one white 475x46 pill (r10, 1px D3D3D1 stroke, pad 6, gap 12) holding the
        // chips; it overflows the 390 frame, so "Artists" is clipped there too (kept as reference).
        // User confirmed (2026-11-03): this bar slides horizontally to reveal further categories.

            // Figma sample rows (DemoData) only in design fixtures. Shipped state shows real data or an honest empty state.
            val realFolders = LibraryRepository.folders(songs).map { it.first to "${it.second.size} songs" }
            val rows: List<Pair<String, String>> = if (designFixture) when (chip) {
                1 -> DemoData.folders
                2 -> DemoData.playlists
                else -> DemoData.songs
            } else when (chip) {
                1 -> realFolders
                2 -> remember(reload, chip) { com.abhi.musicapp.library.PlaylistStore(context).load().map { it.name to "${it.songIds.count { id -> com.abhi.musicapp.online.OnlineTracks.isOnline(id) || songs.any { s -> s.id == id } }} songs" } }
                3 -> artists.map { (a, l) -> a.ifEmpty { "Unknown artist" } to "${l.size} song${if (l.size == 1) "" else "s"}" }
                else -> emptyList()
            }

    if (!designFixture && !updateAvailableFixture) LaunchedEffect(Unit) { com.abhi.musicapp.update.AppUpdater.check(context) }
    com.abhi.musicapp.library.SongSort.load(context)
    val sortOrder by com.abhi.musicapp.library.SongSort.order
    val sorted = remember(songs, sortOrder, playerState.mediaId) {
        com.abhi.musicapp.library.SongSort.apply(songs, sortOrder) { id -> com.abhi.musicapp.library.PlayCounts.get(context, id) }
    }
    // Bottom inset while the mini player is up: the pinned bar overlays the page, so the last list row
    // must be able to scroll fully clear of it (pixel review 2026-11-24: Track 30 hid behind the bar).
    // Figma blocks are Gray-light (D9D9D9) holding "White" (F0F0F0) circles; Ink keeps the same order: charcoal panel, raised circles.
    val blockBg = com.abhi.musicapp.ui.theme.themed(com.abhi.musicapp.ui.theme.Palette.dimTick, com.abhi.musicapp.ui.theme.Palette.panel)
    val circleBg = com.abhi.musicapp.ui.theme.FigmaWhite // Figma per-use fill style "White" READ on Search circle (63x63 r31.5 pad 20/19); other circles ASSUMED same
    // After a new sort the list jumps to the first song, so the new order is what you see (not wherever you had scrolled).
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val firstSort = remember { arrayOf(true) }
    LaunchedEffect(sortOrder) {
        if (firstSort[0]) { firstSort[0] = false; return@LaunchedEffect }
        chip = 0
        listState.animateScrollToItem(3)
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = if (playerState.hasTrack) 108.dp else 0.dp)) {
        // Measured from his Figma home frame (390x844 dp, 68%-zoom crop rescaled 1:1):
        // header centre y~65, mosaic y 110-272 / 289-450, chips y 471-507, list from y 528.
        val monoFont = com.abhi.musicapp.ui.theme.GeistMono
        item {
        Spacer(Modifier.height(46.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(37.dp).padding(start = 26.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Playlist", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = InkBlack)
            Spacer(Modifier.weight(1f))
            com.abhi.musicapp.ui.OnOffLine(false, slide, { onGoOnline() })
        }
        // Update pill, on a line of its own: only when GitHub has a newer build (fixtures keep the Figma frames' text).
        if (!(designFixture && !updateAvailableFixture)) {
            val update by com.abhi.musicapp.update.AppUpdater.state.collectAsState()
            val shown = if (updateAvailableFixture) com.abhi.musicapp.update.AppUpdater.State.Available("0.2.0", "", null, 0L) else update
            com.abhi.musicapp.ui.components.UpdatePill(shown,
                onDownload = { if (!updateAvailableFixture) com.abhi.musicapp.update.AppUpdater.download(context) },
                onInstall = { com.abhi.musicapp.update.AppUpdater.install(context) }, Modifier.padding(start = 26.dp, top = 12.dp))
        }
        Spacer(Modifier.height(26.dp))

        }
        item {
        Row(Modifier.modeIn(0).padding(horizontal = 26.dp).height(162.dp)) {
            Box(
                modifier = Modifier
                    .width(162.dp).fillMaxHeight()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                    .background(blockBg)
                    .padding(12.dp),
            ) {
                Column {
                    Row {
                        CircleTile(com.abhi.musicapp.R.drawable.hi_search, "Search", onOpenSearch, circleBg, Modifier.size(63.dp))
                        Spacer(Modifier.width(12.dp))
                        CircleTile(com.abhi.musicapp.R.drawable.hi_sort, "Sort", { showSort = true }, circleBg, Modifier.size(63.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row {
                        CircleTile(com.abhi.musicapp.R.drawable.hi_settings, "Settings", onOpenSettings, circleBg, Modifier.size(63.dp))
                        Spacer(Modifier.width(12.dp))
                        // Group play (party) sits where Downloads was; Downloads moved to Settings (Spotify and YouTube
                        // below already lead to downloading). A full orange ring shows while this phone is in a party.
                        val ringColor = com.abhi.musicapp.ui.theme.Orangs
                        val hosting by com.abhi.musicapp.party.PartyHost.state.collectAsState()
                        val guestState by com.abhi.musicapp.party.PartyGuest.state.collectAsState()
                        val inParty = !designFixture && (hosting.live || guestState !is com.abhi.musicapp.party.PartyGuest.State.Idle)
                        CircleTile(com.abhi.musicapp.R.drawable.hi_party, "Group play", onOpenGroupPlay, circleBg,
                            Modifier.size(63.dp).then(if (inParty) Modifier.drawWithContent {
                                drawContent()
                                val w = 3.dp.toPx()
                                drawArc(ringColor, -90f, 360f, false,
                                    topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                            } else Modifier))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Box(modifier = Modifier.width(147.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                ScanRays(modifier = Modifier.size(147.dp), scanning = scanning, turn = com.abhi.musicapp.ui.LocalModeIn.current)
                Box(
                    modifier = Modifier.size(60.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.GrayLight)
                        .clickable(enabled = !scanning) {
                            scanning = true
                            val before = songs.map { it.id }.toSet()
                            val hadPermission = LibraryRepository.hasAudioPermission(context)
                            var finished = false
                            fun finish(res: LibraryRepository.ScanResult) {
                                if (finished) return
                                finished = true
                                scope.launch {
                                    val after = if (hadPermission) withContext(kotlinx.coroutines.Dispatchers.IO) { LibraryRepository.querySongs(context) } else songs
                                    songs = after
                                    scanNotice = LibraryRepository.scanSummary(res.status, before, after.map { it.id }.toSet())
                                    scanning = false
                                    reload++
                                }
                            }
                            LibraryRepository.rescan(context) { finish(it) }
                            scope.launch { kotlinx.coroutines.delay(20000); finish(LibraryRepository.ScanResult(LibraryRepository.ScanStatus.TIMED_OUT)) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_folder_sync), contentDescription = if (scanning) "Scanning for songs" else "Scan device",
                        tint = InkBlack, modifier = Modifier.size(24.dp))
                }
            }
        }
        }
        item {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.modeIn(1).padding(horizontal = 26.dp).height(162.dp)) {
            Column(
                modifier = Modifier
                    .width(162.dp).fillMaxHeight()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                    .background(blockBg)
                    .clickable { onOpenReadDoc() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(32.dp))
                Text("Read Doc.", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkBlack)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier.size(64.dp)
                        .clip(CircleShape).background(com.abhi.musicapp.ui.theme.Contrast).clickable { onOpenReadDoc() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_read_doc), contentDescription = "Read Doc",
                        tint = com.abhi.musicapp.ui.theme.OnContrast, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.height(17.dp))
            }
            Spacer(Modifier.weight(1f))
            ListeningTile(designFixture, blockBg, onOpenListening)
        }
        Spacer(Modifier.height(16.dp))

        }
        item {
        // Category bar: the container is the page width (same 20dp margins as the rows); only the chips scroll
        // inside it, and a fade at the edge shows there is more to the right (and to the left once scrolled).
        val barShape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
        val barBg = com.abhi.musicapp.ui.theme.Palette.sheet
        val barScroll = rememberScrollState()
        Box(
            Modifier.modeIn(2).fillMaxWidth().padding(horizontal = 20.dp).height(46.dp).testTag("categoryBarFrame")
                .clip(barShape).background(barBg)
                .border(1.dp, com.abhi.musicapp.ui.theme.Palette.hairline, barShape),
        ) {
            Row(
                Modifier.fillMaxSize().testTag("categoryBar").horizontalScroll(barScroll).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chips.forEachIndexed { i, c -> FilterChip(c.first, c.second, active = chip == i) { chip = i } }
            }
            val fadeW = 36.dp
            if (barScroll.canScrollForward) Box(Modifier.align(Alignment.CenterEnd).width(fadeW).fillMaxHeight()
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(barBg.copy(alpha = 0f), barBg))))
            if (barScroll.canScrollBackward) Box(Modifier.align(Alignment.CenterStart).width(fadeW).fillMaxHeight()
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(barBg, barBg.copy(alpha = 0f)))))
        }

        Spacer(Modifier.height(16.dp))

        }

        // List content follows the active chip. "All" shows the real on-device
        // library (empty -> demo placeholder rows until permission/scan lands).
        if (chip == 0 && songs.isNotEmpty()) {
            items(sorted.size) { i ->
                    val song = sorted[i]
                    SongRow(
                        title = song.title,
                        subtitle = song.artist.ifBlank { "Unknown artist" },
                        trailing = {
                            // Songs carry no arrow: tapping plays, nothing opens. Only the playing song gets the orange mark.
                            if (playerState.title == song.title && playerState.isPlaying) com.abhi.musicapp.ui.components.NowPlayingGlyph(playing = true)
                        },
                        active = playerState.title == song.title && playerState.isPlaying,
                        onLongClick = { songActions = song },
                        onClick = {
                            PlayerManager.playAll(sorted, i)
                            onOpenPlayer()
                        },
                    )
                }
        } else {
            if (rows.isEmpty()) {
                item {
                Text(
                    when (chip) {
                        2 -> "No playlists yet. Playlists from your phone are imported automatically; you can also use Add to playlist in the player menu, or download a playlist."
                        else -> if (!audioGranted) "Music permission is off, so your songs can't be read. Tap here to open system settings."
                            else if (chip == 1) "No folders found on this device." else "No songs found on this device."
                    },
                    color = GrayText, fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 26.dp).then(
                        if (chip != 2 && !audioGranted) Modifier.clickable { LibraryRepository.openAppSettings(context) } else Modifier),
                )
                }
            }
            items(rows.size) { i ->
                    val (title, sub) = rows[i]
                    SongRow(
                        title = title,
                        subtitle = sub,
                        trailing = {
                            if (chip == 0 && playerState.hasTrack && playerState.isPlaying && (playerState.title == title || (designFixture && i == 0))) { // design fixture: Figma song-playing frames show an orange indicator on row 1 (read 20:46); base frame shows chevrons
                                com.abhi.musicapp.ui.components.NowPlayingGlyph(playing = true)
                            } else if (chip != 0) {
                                Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_chevron_right), contentDescription = null, tint = GrayText) // folders and playlists open a list
                            }
                        },
                        active = chip == 0 && playerState.hasTrack && playerState.isPlaying && (playerState.title == title || (designFixture && i == 0)),
                        leadingIcon = if (designFixture) null else when (chip) { 1 -> com.abhi.musicapp.R.drawable.hi_folder; 2 -> com.abhi.musicapp.R.drawable.hi_playlist; else -> null },
                        onClick = {
                            when (chip) {
                                1 -> onOpenFolders(title)
                                2 -> onOpenPlaylist(title)
                                3 -> onOpenArtist(artists.getOrNull(i)?.first ?: title)
                                else -> onOpenPlayer()
                            }
                        },
                    )
                }
        }

    }
        // Figma base Home (36-12141) has no player bar; it appears only in "Home page - song playing". Show only when a track is loaded.
    // Pinned below the scrolling page: the now-playing bar does not scroll away.
    androidx.compose.animation.AnimatedVisibility(
        modifier = Modifier.align(Alignment.BottomCenter),
        visible = playerState.hasTrack,
            enter = if (com.abhi.musicapp.ui.reducedMotion()) androidx.compose.animation.EnterTransition.None else
                androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)) { it / 2 } + androidx.compose.animation.fadeIn(),
        ) {
            // Folder the song is from (its MediaStore folder), else its artist.
            val folder = remember(playerState.mediaId, songs) {
                songs.firstOrNull { it.id == playerState.mediaId }?.folder?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: playerState.artist.ifBlank { "Local music" }
            }
            com.abhi.musicapp.ui.components.NowPlayingBar(
                title = playerState.title,
                folder = if (designFixture) "Love songs" else folder,
                time = formatMs(playerState.positionMs).padStart(5, '0'),
                isPlaying = playerState.isPlaying,
                progress = if (playerState.durationMs > 0) playerState.positionMs.toFloat() / playerState.durationMs else 0f,
                onOpen = onOpenPlayer,
                onToggle = { if (!designFixture) PlayerManager.togglePlayPause() },
                onCancel = { if (!designFixture) PlayerManager.cancel() },
            )
        }
    scanNotice?.let { msg ->
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = if (playerState.hasTrack) 130.dp else 40.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(com.abhi.musicapp.ui.theme.Contrast)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }.testTag("scanNotice"),
        ) { Text(msg, color = com.abhi.musicapp.ui.theme.OnContrast, fontSize = 15.sp, fontFamily = com.abhi.musicapp.ui.theme.GeistMono) }
    }

    songActions?.let { SongActionsSheet(it) { songActions = null; reload++ } }
    if (showSort) {
        ModalBottomSheet(
            onDismissRequest = { showSort = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = com.abhi.musicapp.ui.theme.SheetFill,
            contentColor = InkBlack,
            tonalElevation = 0.dp,
            scrimColor = com.abhi.musicapp.ui.theme.Scrim,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(com.abhi.musicapp.ui.theme.themed(com.abhi.musicapp.ui.theme.Palette.panel, com.abhi.musicapp.ui.theme.Palette.dimTick))) },
        ) {
            SortSheetContent(onDone = { showSort = false })
        }
    }
    }
}

/** Circular icon button used inside his grey home blocks. */
@Composable
internal fun CircleTile(
    @androidx.annotation.DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    bg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.pressScale().clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = label, tint = InkBlack, modifier = Modifier.size(24.dp))
    }
}

/** This week's listening at a glance: seven bars and the time. Opens the listening page. */
@Composable
private fun ListeningTile(sample: Boolean, bg: androidx.compose.ui.graphics.Color, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    var week by remember { mutableStateOf<com.abhi.musicapp.library.ListenLog.Stats?>(null) }
    if (!sample) LaunchedEffect(Unit) { week = withContext(kotlinx.coroutines.Dispatchers.IO) { com.abhi.musicapp.library.ListenLog.stats(com.abhi.musicapp.library.ListenLog.load(ctx), com.abhi.musicapp.library.ListenLog.Range.WEEK) } }
    val bars = if (sample) listOf(30L, 14, 38, 22, 44, 28, 18) else week?.bars?.map { it.second } ?: List(7) { 0L }
    val top = bars.max().coerceAtLeast(1L)
    Column(Modifier.width(162.dp).fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(bg)
        .clickable(onClickLabel = "Open your listening", onClick = onOpen).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp).testTag("listeningTile")) {
        Text("Your listening", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkBlack, maxLines = 1, softWrap = false)
        Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            bars.forEach { v -> Box(Modifier.weight(1f).fillMaxHeight((v.toFloat() / top).coerceAtLeast(0.06f)).clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(InkBlack.copy(alpha = if (v > 0) 0.55f else 0.2f))) }
        }
        Text(if (sample) "01H 40M" else com.abhi.musicapp.ui.formatUsage(week?.totalMs ?: 0L), fontSize = 18.sp, fontWeight = FontWeight.Medium, color = InkBlack, fontFamily = com.abhi.musicapp.ui.theme.GeistMono, maxLines = 1)
    }
}

/**
 * His scan dial: 12 thick rays, orange fading cluster at the upper left (decorative, not playback state).
 * While [scanning] the grey rays stay where they are and only the orange cluster travels around them (the ring is NOT rotated).
 * [phaseOverride] (0..12 ray steps) is for test renders only.
 */
@Composable
internal fun ScanRays(modifier: Modifier = Modifier, scanning: Boolean = false, phaseOverride: Float? = null,
    /** 0 to 1 while Home changes sides: the orange cluster goes round once. */ turn: () -> Float = { 1f }, dimColor: androidx.compose.ui.graphics.Color = com.abhi.musicapp.ui.theme.GrayLight) {
    val phase = if (phaseOverride != null) phaseOverride else if (scanning && !com.abhi.musicapp.ui.reducedMotion()) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "scan")
        val a by t.animateFloat(0f, 12f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing)), label = "scanPhase")
        a
    } else 0f
    val lit = Orangs
    val dim = dimColor
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val phase = phase + turn().coerceIn(0f, 1f).let { if (it < 1f) it * 12f else 0f }
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outer = size.minDimension / 2f
        val inner = outer * 0.62f
        val pattern = floatArrayOf(0.55f, 0.35f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.45f, 1f, 0.8f) // alpha per ray, index 0 = top
        val lo = kotlin.math.floor(phase).toInt()
        val fr = phase - lo
        for (i in 0 until 12) {
            val angle = Math.toRadians(i * 30.0 - 90.0)
            val a0 = pattern[((i - lo) % 12 + 12) % 12]
            val a1 = pattern[((i - lo - 1) % 12 + 12) % 12]
            val a = a0 + (a1 - a0) * fr
            val color = if (a > 0.02f) lit.copy(alpha = a) else dim
            drawLine(
                color = color,
                start = androidx.compose.ui.geometry.Offset(
                    (cx + inner * Math.cos(angle)).toFloat(), (cy + inner * Math.sin(angle)).toFloat()),
                end = androidx.compose.ui.geometry.Offset(
                    (cx + outer * Math.cos(angle)).toFloat(), (cy + outer * Math.sin(angle)).toFloat()),
                strokeWidth = 8.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

/** Small icon-only square tile used in the home mosaic grid. */
@Composable
private fun GridTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(com.abhi.musicapp.ui.theme.SurfaceSoft)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = InkBlack, modifier = Modifier.size(26.dp))
    }
}

/** Sort sheet per Figma node 47-14214: "Audio Sort", six Geist Mono 12 options, selected one orange with sort icon.
 *  Option labels copied verbatim (incl. "Sort Duration"). Sheet pad 20, gap 10, top radius 24 (Frame 43 read).
 *  Row pitch ~39dp is estimated from the 68% view. Selection is visual only: not yet wired to list order. */
@Composable
fun SortSheetContent(onDone: () -> Unit) {
    // Figma "Sort" (47:14214): title, then the options in Geist Mono; the active one is orange with a tick. Picking applies at once.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val current by com.abhi.musicapp.library.SongSort.order
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp)) {
        Text("Audio Sort", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = InkBlack)
        Spacer(Modifier.height(12.dp))
        com.abhi.musicapp.library.SortOrder.entries.forEach { o ->
            val on = o == current
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .background(if (on) com.abhi.musicapp.ui.theme.Raised else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { com.abhi.musicapp.library.SongSort.set(ctx, o); onDone() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(o.label, fontFamily = com.abhi.musicapp.ui.theme.GeistMono, fontSize = 15.sp,
                    color = if (on) Orangs else InkBlack, modifier = Modifier.weight(1f))
                if (on) Icon(androidx.compose.ui.res.painterResource(com.abhi.musicapp.R.drawable.hi_tick), null, tint = Orangs, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** True for the Figma design fixture render (no real data, no background work). */
private fun designFixture0(fixture: Any?, songsFixture: Any?) = fixture != null || songsFixture != null
