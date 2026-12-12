package com.abhi.musicapp.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import com.abhi.musicapp.playback.PlayerManager
import com.abhi.musicapp.ui.screens.RecycleBinScreen
import com.abhi.musicapp.ui.screens.ReadNowScreen
import com.abhi.musicapp.ui.screens.DownloadsScreen
import com.abhi.musicapp.ui.screens.EqualiserScreen
import com.abhi.musicapp.ui.screens.FoldersScreen
import com.abhi.musicapp.ui.screens.HomeScreen
import com.abhi.musicapp.ui.screens.OnboardingScreen
import com.abhi.musicapp.ui.screens.PlayerScreen
import com.abhi.musicapp.ui.screens.PlaylistDetailScreen
import com.abhi.musicapp.ui.screens.SearchScreen
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import com.abhi.musicapp.ui.screens.BackupScreen
import com.abhi.musicapp.ui.screens.RingtoneMakerScreen
import com.abhi.musicapp.ui.screens.SettingsScreen
import com.abhi.musicapp.ui.screens.ThemesScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val PLAYER = "player"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val EQUALISER = "equaliser"
    const val THEMES = "themes"
    const val RINGTONE = "ringtone"
    const val BACKUP = "backup"
    const val DOWNLOADS = "downloads?source=youtube"
    const val FOLDERS = "folders"
    fun folders(name: String?) = "folders" + (name?.let { "?folder=" + android.net.Uri.encode(it) } ?: "")
    const val RECYCLE = "recycle"
    const val READ_NOW = "readnow"
    const val READ_DOC = "readdoc"
    const val GROUP_PLAY = "groupplay"
    const val PLAYLIST_DETAIL = "playlist/{name}"
    fun playlistDetail(name: String) = "playlist/${android.net.Uri.encode(name)}"
}

private const val PREFS = "music_app_prefs"
private const val KEY_ONBOARDING_DONE = "onboarding_done"

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val context = LocalContext.current

    LaunchedEffect(Unit) { PlayerManager.connect(context) }

    val onboardingDone = context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_ONBOARDING_DONE, false)

    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
    // Sleep timer: shown at the top of every screen once set (the player draws its own in the Figma position).
    com.abhi.musicapp.ui.screens.GlobalSleepBar(visibleHere = route != Routes.PLAYER && route != Routes.ONBOARDING, reducedMotion = reducedMotion())
    NavHost(
        modifier = androidx.compose.ui.Modifier.weight(1f),
        navController = nav,
        // Forward: the new screen slides in from the right while the old one drifts left and dims; back reverses it.
        enterTransition = { navSlide(true, forward = true) },
        exitTransition = { navSlideOut(forward = true) },
        popEnterTransition = { navSlide(true, forward = false) },
        popExitTransition = { navSlideOut(forward = false) },
        startDestination = if (onboardingDone) Routes.HOME else Routes.ONBOARDING,
    ) {
        screen(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        screen(Routes.HOME) {
            HomeScreen(
                onOpenPlayer = { nav.navigate(Routes.PLAYER) },
                onOpenSearch = { nav.navigate(Routes.SEARCH) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenDownloads = { nav.navigate("downloads/queue") }, // the Download button: what you have downloaded and what is in progress
                onOpenGroupPlay = { nav.navigate(Routes.GROUP_PLAY) },
                onOpenDownloadSource = { spotify -> nav.navigate(if (spotify) "downloads?source=spotify" else Routes.DOWNLOADS) },
                onOpenFolders = { name -> nav.navigate(Routes.folders(name)) },
                onOpenPlaylist = { name -> nav.navigate(Routes.playlistDetail(name)) },
                onOpenReadDoc = { nav.navigate(Routes.READ_DOC) },
                onOpenArtist = { name -> nav.navigate("artist?name=" + android.net.Uri.encode(name)) },
            )
        }
        screen(Routes.PLAYER) { PlayerScreen(onBack = { nav.popBackStack() }, onOpenEqualiser = { nav.navigate(Routes.EQUALISER) }, onOpenGroupPlay = { nav.navigate(Routes.GROUP_PLAY) }) }
        screen(Routes.GROUP_PLAY) { com.abhi.musicapp.ui.screens.GroupPlayScreen(onBack = { nav.popBackStack() }, onChooseSong = { if (!nav.popBackStack(Routes.HOME, false)) nav.navigate(Routes.HOME) }) }
        screen(Routes.SEARCH) { SearchScreen(onBack = { nav.popBackStack() }, onOpenPlayer = { nav.navigate(Routes.PLAYER) }) }
        screen(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onRowClick = { label ->
                    when (label) {
                        "Recycle bin" -> nav.navigate(Routes.RECYCLE)
                        "Read Now" -> nav.navigate(Routes.READ_NOW)
                        "Group play" -> nav.navigate(Routes.GROUP_PLAY)
                        "Downloads" -> nav.navigate("downloads/queue")
                        "Equaliser" -> nav.navigate(Routes.EQUALISER)
                        "Theme", "Accent color" -> nav.navigate(Routes.THEMES)
                        "Set ringtone" -> nav.navigate(Routes.RINGTONE)
                        "Google Drive backup" -> nav.navigate(Routes.BACKUP)
                        "Floating player" -> context.startActivity(
                            Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        )
                        else -> Unit
                    }
                },
            )
        }
        screen(Routes.RECYCLE) { RecycleBinScreen(onBack = { nav.popBackStack() }) }
        screen(Routes.READ_NOW) { ReadNowScreen(onBack = { nav.popBackStack() }) }
        screen("artist?name={name}", arguments = listOf(androidx.navigation.navArgument("name") { defaultValue = "" })) { entry ->
            com.abhi.musicapp.ui.screens.ArtistScreen(entry.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() }, onOpenPlayer = { nav.navigate(Routes.PLAYER) })
        }
        screen(Routes.READ_DOC) {
            com.abhi.musicapp.ui.screens.ReadDocScreen(
                onBack = { nav.popBackStack() },
                onOpenPlayer = { nav.navigate(Routes.PLAYER) },
                onOpenSettings = { nav.navigate(Routes.READ_NOW) },
            )
        }
        screen(Routes.EQUALISER) { EqualiserScreen(onBack = { nav.popBackStack() }) }
        screen(Routes.THEMES) { ThemesScreen(onBack = { nav.popBackStack() }) }
        screen(Routes.RINGTONE) {
            RingtoneMakerScreen(
                onBack = { nav.popBackStack() },
                onOpenSystemConsent = {
                    context.startActivity(
                        Intent(AndroidSettings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    )
                },
            )
        }
        screen(Routes.BACKUP) { BackupScreen(onBack = { nav.popBackStack() }) }
        screen("downloads?source={source}", arguments = listOf(androidx.navigation.navArgument("source") { defaultValue = "youtube" })) { entry ->
            DownloadsScreen(onBack = { nav.popBackStack() }, onOpenQueue = { nav.navigate("downloads/queue") },
                startWithSpotify = entry.arguments?.getString("source") == "spotify")
        }
        screen("downloads/queue") { com.abhi.musicapp.ui.screens.DownloadQueueScreen(onBack = { nav.popBackStack() }, onOpenPlayer = { nav.navigate(Routes.PLAYER) },
            onAddPlaylist = { nav.navigate(Routes.DOWNLOADS) }) }
        screen(
            "folders?folder={folder}",
            arguments = listOf(androidx.navigation.navArgument("folder") { nullable = true; defaultValue = null }),
        ) { entry ->
            FoldersScreen(
                onBack = { nav.popBackStack() },
                onOpenPlayer = { nav.navigate(Routes.PLAYER) },
                initialFolder = entry.arguments?.getString("folder"),
            )
        }
        screen(Routes.PLAYLIST_DETAIL) { entry ->
            PlaylistDetailScreen(
                name = entry.arguments?.getString("name") ?: "Playlist",
                onBack = { nav.popBackStack() },
                onOpenPlayer = { nav.navigate(Routes.PLAYER) },
            )
        }
    }
    }
}

private val NavEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val NAV_MS = 240 // quick enough to feel immediate, long enough to read as forward/back

private fun navSlide(@Suppress("UNUSED_PARAMETER") enter: Boolean, forward: Boolean): androidx.compose.animation.EnterTransition =
    androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(NAV_MS, easing = NavEase)) { w -> if (forward) w else -w / 4 } +
        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(NAV_MS / 2, easing = NavEase), initialAlpha = if (forward) 1f else 0.6f)

private fun navSlideOut(forward: Boolean): androidx.compose.animation.ExitTransition =
    androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(NAV_MS, easing = NavEase)) { w -> if (forward) -w / 4 else w } +
        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(NAV_MS, easing = NavEase), targetAlpha = if (forward) 0.6f else 1f)

/** A destination with a solid palette ground, so two screens never show through each other while they slide. */
private fun androidx.navigation.NavGraphBuilder.screen(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(route, arguments) { entry ->
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.abhi.musicapp.ui.theme.Bg)) { content(entry) }
}
