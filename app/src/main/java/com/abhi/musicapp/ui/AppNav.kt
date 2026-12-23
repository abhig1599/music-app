package com.abhi.musicapp.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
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
import com.abhi.musicapp.ui.screens.OnboardingScreen
import com.abhi.musicapp.ui.screens.PlaylistDetailScreen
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
    /** Back to the app's four places, at [tab]. */
    fun home(tab: com.abhi.musicapp.library.Mine.Tab) { if (tab == com.abhi.musicapp.library.Mine.Tab.NOW) com.abhi.musicapp.ui.quiet.Quiet.player = true else { com.abhi.musicapp.ui.quiet.Quiet.stack.clear(); com.abhi.musicapp.ui.quiet.Quiet.go(tab) }; if (!nav.popBackStack(Routes.HOME, false)) nav.navigate(Routes.HOME) }
    val sleep by com.abhi.musicapp.playback.SleepTimer.state.collectAsState()

    val onboardingDone = context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_ONBOARDING_DONE, false)

    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
    // Sleep timer: shown at the top of every screen once set (the player draws its own in the Figma position).
    com.abhi.musicapp.ui.screens.GlobalSleepBar(visibleHere = route != Routes.ONBOARDING && (route != Routes.HOME || sleep is com.abhi.musicapp.playback.SleepState.Exiting), reducedMotion = reducedMotion())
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
            com.abhi.musicapp.ui.quiet.QuietShell(go = { nav.navigate(it) })
        }
        screen(Routes.GROUP_PLAY) { com.abhi.musicapp.ui.screens.GroupPlayScreen(onBack = { nav.popBackStack() }, onChooseSong = { home(com.abhi.musicapp.library.Mine.Tab.MINE) }) }
        screen(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onRowClick = { label ->
                    when (label) {
                        "Recycle bin" -> nav.navigate(Routes.RECYCLE)
                        "Read Now" -> nav.navigate(Routes.READ_NOW)
                        "Sound" -> nav.navigate("sound")
                        "Your listening" -> nav.navigate("listening")
                        "Home server" -> nav.navigate("server")
                        "Group play" -> nav.navigate(Routes.GROUP_PLAY)
                        "Downloads" -> nav.navigate("downloads/queue")
                        "Equaliser" -> nav.navigate(Routes.EQUALISER)
                        "Theme", "Accent color" -> nav.navigate(Routes.THEMES)
                        "Set ringtone" -> nav.navigate(Routes.RINGTONE)
                        "Backup" -> nav.navigate(Routes.BACKUP)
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
            com.abhi.musicapp.ui.screens.ArtistScreen(entry.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() }, onOpenPlayer = { home(com.abhi.musicapp.library.Mine.Tab.NOW) })
        }
        screen(Routes.READ_DOC) {
            com.abhi.musicapp.ui.screens.ReadDocScreen(
                onBack = { nav.popBackStack() },
                onOpenPlayer = { home(com.abhi.musicapp.library.Mine.Tab.NOW) },
                onOpenSettings = { nav.navigate(Routes.READ_NOW) },
            )
        }
        screen(Routes.EQUALISER) { EqualiserScreen(onBack = { nav.popBackStack() }) }
        screen("sound") { com.abhi.musicapp.ui.screens.SoundScreen(onBack = { nav.popBackStack() }, onHeadphones = { nav.navigate("headphones") }, onEqualiser = { nav.navigate(Routes.EQUALISER) }) }
        screen("headphones") { com.abhi.musicapp.ui.quiet.HeadphonesPage(onBack = { nav.popBackStack() }) }
        screen("listening") { com.abhi.musicapp.ui.screens.ListeningScreen(onBack = { nav.popBackStack() }) }
        screen("server") { com.abhi.musicapp.ui.screens.HomeServerScreen(onBack = { nav.popBackStack() }, onOpenDiscover = { com.abhi.musicapp.ui.quiet.Quiet.open(com.abhi.musicapp.ui.quiet.Place.Server); nav.popBackStack(Routes.HOME, false) }) }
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
        screen("downloads?source={source}&link={link}", arguments = listOf(androidx.navigation.navArgument("link") { defaultValue = "" }, androidx.navigation.navArgument("source") { defaultValue = "youtube" })) { entry ->
            DownloadsScreen(onBack = { nav.popBackStack() }, onOpenQueue = { nav.navigate("downloads/queue") { launchSingleTop = true } },
                onOpenPlaylist = { name -> home(com.abhi.musicapp.library.Mine.Tab.MINE); com.abhi.musicapp.ui.quiet.Quiet.shelf = com.abhi.musicapp.ui.quiet.Shelf.PLAYLISTS; com.abhi.musicapp.ui.quiet.Quiet.open(com.abhi.musicapp.ui.quiet.Place.Playlist(name)) },
                startWithSpotify = entry.arguments?.getString("source") == "spotify", startLink = entry.arguments?.getString("link").orEmpty())
        }
        screen("downloads/queue") { com.abhi.musicapp.ui.screens.DownloadQueueScreen(onBack = { nav.popBackStack() }, onOpenPlayer = { home(com.abhi.musicapp.library.Mine.Tab.NOW) },
            onAddPlaylist = { nav.navigate(Routes.DOWNLOADS) }) }
        screen(
            "folders?folder={folder}",
            arguments = listOf(androidx.navigation.navArgument("folder") { nullable = true; defaultValue = null }),
        ) { entry ->
            FoldersScreen(
                onBack = { nav.popBackStack() },
                onOpenPlayer = { home(com.abhi.musicapp.library.Mine.Tab.NOW) },
                initialFolder = entry.arguments?.getString("folder"),
            )
        }
        screen(Routes.PLAYLIST_DETAIL) { entry ->
            PlaylistDetailScreen(
                name = entry.arguments?.getString("name") ?: "Playlist",
                onBack = { nav.popBackStack() },
                onOpenPlayer = { home(com.abhi.musicapp.library.Mine.Tab.NOW) },
            )
        }
    }
    }
    com.abhi.musicapp.ui.quiet.FlightLayer()
    }
    val incoming = com.abhi.musicapp.ui.quiet.Quiet.incoming
    androidx.compose.runtime.LaunchedEffect(incoming, route == Routes.ONBOARDING) { if (incoming != null && route != Routes.ONBOARDING) { com.abhi.musicapp.ui.quiet.Quiet.incoming = null; home(com.abhi.musicapp.library.Mine.Tab.FIND); com.abhi.musicapp.ui.quiet.Quiet.query = incoming } }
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
