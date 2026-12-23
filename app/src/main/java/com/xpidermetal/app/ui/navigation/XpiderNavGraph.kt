package com.xpidermetal.app.ui.navigation

import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.xpidermetal.app.ui.player.StreamingQualityDialog
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.xpidermetal.app.R
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.ui.components.MiniPlayerBar
import com.xpidermetal.app.ui.equalizer.EqualizerScreen
import com.xpidermetal.app.ui.equalizer.EqualizerViewModel
import com.xpidermetal.app.ui.home.HomeScreen
import com.xpidermetal.app.ui.home.HomeViewModel
import com.xpidermetal.app.ui.info.BandInfoScreen
import com.xpidermetal.app.ui.info.BandInfoViewModel
import com.xpidermetal.app.ui.info.TrackInfoScreen
import com.xpidermetal.app.ui.info.TrackInfoViewModel
import com.xpidermetal.app.ui.library.LibraryScreen
import com.xpidermetal.app.ui.library.LibraryViewModel
import com.xpidermetal.app.ui.lyrics.AlbumLyricsDownloadDialog
import com.xpidermetal.app.ui.lyrics.LyricsEditorScreen
import com.xpidermetal.app.ui.lyrics.LyricsEditorViewModel
import com.xpidermetal.app.ui.lyrics.LyricsSearchScreen
import com.xpidermetal.app.ui.lyrics.LyricsSearchViewModel
import com.xpidermetal.app.ui.lyrics.LyricsUploadDialog
import com.xpidermetal.app.ui.lyrics.LyricsUploadViewModel
import com.xpidermetal.app.ui.lyrics.LyricsWebBrowserScreen
import com.xpidermetal.app.ui.player.NowPlayingScreen
import com.xpidermetal.app.ui.player.NowPlayingViewModel
import com.xpidermetal.app.ui.settings.SettingsScreen
import com.xpidermetal.app.ui.settings.SettingsSection
import com.xpidermetal.app.ui.settings.SettingsSectionScreen
import com.xpidermetal.app.ui.settings.SettingsViewModel
import com.xpidermetal.app.ui.sleep.SleepScreen
import com.xpidermetal.app.ui.sleep.SleepViewModel

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val EQUALIZER = "equalizer"
    const val SETTINGS = "settings"
    const val SETTINGS_SECTION = "settings/{section}"
    const val NOW_PLAYING = "now_playing"
    const val TRACK_INFO = "track_info/{trackId}"
    const val BAND_INFO = "band_info/{trackId}"
    const val SLEEP = "sleep"
    const val LYRICS_SEARCH = "lyrics_search/{trackId}"
    const val LYRICS_BROWSER = "lyrics_browser/{trackId}"
    const val LYRICS_EDITOR = "lyrics_editor/{trackId}"

    fun settingsSection(section: SettingsSection) = "settings/${section.name}"
    fun trackInfo(trackId: Long) = "track_info/$trackId"
    fun bandInfo(trackId: Long) = "band_info/$trackId"
    fun lyricsSearch(trackId: Long) = "lyrics_search/$trackId"
    fun lyricsBrowser(trackId: Long) = "lyrics_browser/$trackId"
    fun lyricsEditor(trackId: Long) = "lyrics_editor/$trackId"
}

@Composable
fun XpiderNavGraph(
    playerController: PlayerController,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRequestAddSafFolder: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
    val playbackState by playerController.state.collectAsStateWithLifecycle()

    val lyricsVm: LyricsSearchViewModel = hiltViewModel()
    val uploadVm: LyricsUploadViewModel = hiltViewModel()
    val uploadState by uploadVm.state.collectAsStateWithLifecycle()
    val albumDownloadState by lyricsVm.albumState.collectAsStateWithLifecycle()

    val showChrome = currentRoute in setOf(Routes.HOME, Routes.LIBRARY, Routes.SETTINGS)

    val openTopLevel = { route: String ->
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openNowPlaying = { navController.navigate(Routes.NOW_PLAYING) { launchSingleTop = true } }
    val openEqualizer = { navController.navigate(Routes.EQUALIZER) { launchSingleTop = true } }
    val openSleep = { navController.navigate(Routes.SLEEP) { launchSingleTop = true } }

    Scaffold(
        // Each screen draws up to the edges and leaves room for the system bars itself
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showChrome) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                        TopLevelItem(Icons.Outlined.Home, R.string.nav_home, currentRoute == Routes.HOME) {
                            openTopLevel(Routes.HOME)
                        }
                        TopLevelItem(Icons.Outlined.LibraryMusic, R.string.nav_library, currentRoute == Routes.LIBRARY) {
                            openTopLevel(Routes.LIBRARY)
                        }
                        TopLevelItem(Icons.Outlined.Settings, R.string.nav_settings, currentRoute == Routes.SETTINGS) {
                            openTopLevel(Routes.SETTINGS)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.HOME) {
                    val vm: HomeViewModel = hiltViewModel()
                    HomeScreen(
                        viewModel = vm,
                        hasAudioPermission = hasAudioPermission,
                        onRequestAudioPermission = onRequestAudioPermission,
                        onOpenNowPlaying = openNowPlaying,
                        onOpenSleep = openSleep,
                        onOpenEqualizer = openEqualizer
                    )
                }
                composable(Routes.LIBRARY) {
                    val vm: LibraryViewModel = hiltViewModel()
                    LibraryScreen(
                        viewModel = vm,
                        hasAudioPermission = hasAudioPermission,
                        onRequestAudioPermission = onRequestAudioPermission,
                        onOpenNowPlaying = openNowPlaying,
                        onSearchLyrics = { id -> navController.navigate(Routes.lyricsSearch(id)) },
                        onEditLyrics = { id -> navController.navigate(Routes.lyricsEditor(id)) },
                        onDownloadAlbumLyrics = { albumName, tracks ->
                            lyricsVm.openAlbumDownload(albumName, tracks)
                        },
                        onUploadLyrics = uploadVm::open,
                        onEditTabs = { navController.navigate(Routes.settingsSection(SettingsSection.TABS)) }
                    )
                }
                composable(Routes.EQUALIZER) {
                    val vm: EqualizerViewModel = hiltViewModel()
                    EqualizerScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    val vm: SettingsViewModel = hiltViewModel()
                    SettingsScreen(
                        viewModel = vm,
                        onOpenSection = { navController.navigate(Routes.settingsSection(it)) }
                    )
                }
                composable(Routes.SETTINGS_SECTION) { entry ->
                    val section = entry.arguments?.getString("section")
                        ?.let { name -> SettingsSection.entries.find { it.name == name } }
                        ?: return@composable
                    val vm: SettingsViewModel = hiltViewModel()
                    SettingsSectionScreen(
                        section = section,
                        viewModel = vm,
                        onRequestAddSafFolder = onRequestAddSafFolder,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Routes.NOW_PLAYING) {
                    val vm: NowPlayingViewModel = hiltViewModel()
                    NowPlayingScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenEqualizer = openEqualizer,
                        onOpenLyricsSearch = { id -> navController.navigate(Routes.lyricsSearch(id)) },
                        onOpenLyricsBrowser = { id -> navController.navigate(Routes.lyricsBrowser(id)) },
                        onOpenLyricsEditor = { id -> navController.navigate(Routes.lyricsEditor(id)) },
                        onOpenTrackInfo = { id ->
                            navController.navigate(Routes.trackInfo(id)) { launchSingleTop = true }
                        }
                    )
                }
                composable(
                    route = Routes.TRACK_INFO,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) { entry ->
                    val trackId = entry.arguments?.getLong("trackId") ?: return@composable
                    val vm: TrackInfoViewModel = hiltViewModel()
                    TrackInfoScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenBandInfo = {
                            navController.navigate(Routes.bandInfo(trackId)) { launchSingleTop = true }
                        }
                    )
                }
                composable(
                    route = Routes.BAND_INFO,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) {
                    val vm: BandInfoViewModel = hiltViewModel()
                    BandInfoScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }
                composable(Routes.SLEEP) {
                    val vm: SleepViewModel = hiltViewModel()
                    SleepScreen(
                        viewModel = vm,
                        onExit = { navController.popBackStack(Routes.SLEEP, inclusive = true) }
                    )
                }
                composable(
                    route = Routes.LYRICS_SEARCH,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) { entry ->
                    val trackId = entry.arguments?.getLong("trackId") ?: return@composable
                    LyricsSearchScreen(
                        trackId = trackId,
                        viewModel = lyricsVm,
                        onBack = { navController.popBackStack() },
                        onOpenWebBrowser = { id -> navController.navigate(Routes.lyricsBrowser(id)) },
                        onRequestAddSafFolder = onRequestAddSafFolder
                    )
                }
                composable(
                    route = Routes.LYRICS_BROWSER,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) { entry ->
                    val trackId = entry.arguments?.getLong("trackId") ?: return@composable
                    LyricsWebBrowserScreen(
                        trackId = trackId,
                        viewModel = lyricsVm,
                        onBack = { navController.popBackStack() },
                        onRequestAddSafFolder = onRequestAddSafFolder
                    )
                }
                composable(
                    route = Routes.LYRICS_EDITOR,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) { entry ->
                    val trackId = entry.arguments?.getLong("trackId") ?: return@composable
                    val editorVm: LyricsEditorViewModel = hiltViewModel()
                    LyricsEditorScreen(
                        trackId = trackId,
                        viewModel = editorVm,
                        onBack = { navController.popBackStack() },
                        onRequestAddSafFolder = onRequestAddSafFolder
                    )
                }
            }

            if (showChrome) {
                MiniPlayerBar(
                    playbackState = playbackState,
                    positionMs = playerController.positionMs,
                    onOpenNowPlaying = openNowPlaying,
                    onPlayPause = playerController::playPause,
                    onSkipNext = playerController::skipNext,
                    onClose = playerController::close,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                )
            }
        }
    }

    val context = LocalContext.current
    LaunchedEffect(playerController) {
        playerController.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    val mustChooseQuality by playerController.mustChooseQuality.collectAsStateWithLifecycle()
    if (mustChooseQuality) {
        StreamingQualityDialog(onChoose = playerController::chooseQuality, onDismiss = playerController::dismissQuality)
    }

    uploadState?.let { st ->
        LyricsUploadDialog(
            state = st,
            onSetReplace = uploadVm::setReplace,
            onSetReplaceAll = uploadVm::setReplaceAll,
            onStart = uploadVm::start,
            onDismiss = uploadVm::dismiss
        )
    }

    albumDownloadState?.let { st ->
        AlbumLyricsDownloadDialog(
            state = st,
            onSelectTarget = lyricsVm::updateAlbumSaveTarget,
            onToggleUpgradePlain = lyricsVm::updateAlbumUpgradePlain,
            onStart = lyricsVm::startAlbumDownload,
            onDismiss = lyricsVm::dismissAlbumDownload,
            onOpenManualSearch = { trackId ->
                lyricsVm.dismissAlbumDownload()
                navController.navigate(Routes.lyricsSearch(trackId))
            },
            onRequestAddSafFolder = onRequestAddSafFolder
        )
    }
}

@Composable
private fun RowScope.TopLevelItem(icon: ImageVector, @StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(stringResource(label).uppercase(), maxLines = 1) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            indicatorColor = Color.Transparent
        )
    )
}
