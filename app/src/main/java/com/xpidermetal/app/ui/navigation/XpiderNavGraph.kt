package com.xpidermetal.app.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import com.xpidermetal.app.ui.library.LibraryScreen
import com.xpidermetal.app.ui.library.LibraryViewModel
import com.xpidermetal.app.ui.lyrics.AlbumLyricsDownloadDialog
import com.xpidermetal.app.ui.lyrics.LyricsEditorScreen
import com.xpidermetal.app.ui.lyrics.LyricsEditorViewModel
import com.xpidermetal.app.ui.lyrics.LyricsSearchScreen
import com.xpidermetal.app.ui.lyrics.LyricsSearchViewModel
import com.xpidermetal.app.ui.lyrics.LyricsWebBrowserScreen
import com.xpidermetal.app.ui.player.NowPlayingScreen
import com.xpidermetal.app.ui.player.NowPlayingViewModel
import com.xpidermetal.app.ui.settings.SettingsScreen
import com.xpidermetal.app.ui.settings.SettingsViewModel

object Routes {
    const val LIBRARY = "library"
    const val EQUALIZER = "equalizer"
    const val SETTINGS = "settings"
    const val NOW_PLAYING = "now_playing"
    const val LYRICS_SEARCH = "lyrics_search/{trackId}"
    const val LYRICS_BROWSER = "lyrics_browser/{trackId}"
    const val LYRICS_EDITOR = "lyrics_editor/{trackId}"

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
    val currentRoute = backStackEntry?.destination?.route ?: Routes.LIBRARY
    val playbackState by playerController.state.collectAsStateWithLifecycle()

    val lyricsVm: LyricsSearchViewModel = hiltViewModel()
    val albumDownloadState by lyricsVm.albumState.collectAsStateWithLifecycle()

    val showChrome = currentRoute in setOf(Routes.LIBRARY, Routes.EQUALIZER, Routes.SETTINGS)

    Scaffold(
        bottomBar = {
            if (showChrome) {
                Column {
                    MiniPlayerBar(
                        playbackState = playbackState,
                        onOpenNowPlaying = { navController.navigate(Routes.NOW_PLAYING) },
                        onPlayPause = playerController::playPause,
                        onSkipNext = playerController::skipNext
                    )
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentRoute == Routes.LIBRARY,
                            onClick = {
                                navController.navigate(Routes.LIBRARY) {
                                    popUpTo(Routes.LIBRARY) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Default.LibraryMusic, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_library)) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.EQUALIZER,
                            onClick = {
                                navController.navigate(Routes.EQUALIZER) {
                                    popUpTo(Routes.LIBRARY) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Default.Equalizer, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_equalizer)) }
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.SETTINGS,
                            onClick = {
                                navController.navigate(Routes.SETTINGS) {
                                    popUpTo(Routes.LIBRARY) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_settings)) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.LIBRARY,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(Routes.LIBRARY) {
                val vm: LibraryViewModel = hiltViewModel()
                LibraryScreen(
                    viewModel = vm,
                    hasAudioPermission = hasAudioPermission,
                    onRequestAudioPermission = onRequestAudioPermission,
                    onOpenNowPlaying = { navController.navigate(Routes.NOW_PLAYING) },
                    onSearchLyrics = { id -> navController.navigate(Routes.lyricsSearch(id)) },
                    onEditLyrics = { id -> navController.navigate(Routes.lyricsEditor(id)) },
                    onDownloadAlbumLyrics = { albumName, tracks ->
                        lyricsVm.openAlbumDownload(albumName, tracks)
                    }
                )
            }
            composable(Routes.EQUALIZER) {
                val vm: EqualizerViewModel = hiltViewModel()
                EqualizerScreen(viewModel = vm)
            }
            composable(Routes.SETTINGS) {
                val vm: SettingsViewModel = hiltViewModel()
                SettingsScreen(
                    viewModel = vm,
                    onRequestAddSafFolder = onRequestAddSafFolder
                )
            }
            composable(Routes.NOW_PLAYING) {
                val vm: NowPlayingViewModel = hiltViewModel()
                NowPlayingScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenEqualizer = {
                        navController.navigate(Routes.EQUALIZER) {
                            launchSingleTop = true
                        }
                    },
                    onOpenLyricsSearch = { id -> navController.navigate(Routes.lyricsSearch(id)) },
                    onOpenLyricsBrowser = { id -> navController.navigate(Routes.lyricsBrowser(id)) },
                    onOpenLyricsEditor = { id -> navController.navigate(Routes.lyricsEditor(id)) }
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
