package com.xpidermetal.app.ui.navigation

import java.time.YearMonth
import com.xpidermetal.app.ui.web.GeminiWebScreen
import com.xpidermetal.app.ui.web.GeminiPage
import com.xpidermetal.app.ui.sleep.SleepHistoryViewModel
import com.xpidermetal.app.ui.sleep.SleepHistoryScreen
import com.xpidermetal.app.ui.recap.RecapViewModel
import com.xpidermetal.app.ui.recap.RecapScreen
import android.net.Uri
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
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.xpidermetal.app.core.model.Artist
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.ui.components.MiniPlayerBar
import com.xpidermetal.app.ui.equalizer.EqualizerScreen
import com.xpidermetal.app.ui.equalizer.EqualizerViewModel
import com.xpidermetal.app.ui.download.SongDownloadDialog
import com.xpidermetal.app.ui.download.SongDownloadViewModel
import com.xpidermetal.app.ui.home.HomeScreen
import com.xpidermetal.app.ui.home.HomeViewModel
import com.xpidermetal.app.data.band.BandMember
import com.xpidermetal.app.data.band.BandVideo
import com.xpidermetal.app.data.youtube.YouTubeVideo
import com.xpidermetal.app.ui.info.AlbumInfoScreen
import com.xpidermetal.app.ui.info.AlbumInfoViewModel
import com.xpidermetal.app.ui.youtube.YouTubeScreen
import com.xpidermetal.app.ui.youtube.YouTubeViewModel
import com.xpidermetal.app.ui.info.BandInfoScreen
import com.xpidermetal.app.ui.info.BandInfoViewModel
import com.xpidermetal.app.ui.info.MemberInfoScreen
import com.xpidermetal.app.ui.info.MemberInfoViewModel
import com.xpidermetal.app.ui.info.TrackInfoScreen
import com.xpidermetal.app.ui.info.TrackInfoViewModel
import com.xpidermetal.app.ui.library.LibraryDrillDown
import com.xpidermetal.app.ui.library.LibraryScreen
import com.xpidermetal.app.ui.library.LibraryTarget
import com.xpidermetal.app.ui.library.LibraryViewModel
import com.xpidermetal.app.ui.lyrics.AlbumLyricsDownloadDialog
import com.xpidermetal.app.ui.lyrics.LyricsEditorScreen
import com.xpidermetal.app.ui.lyrics.LyricsEditorViewModel
import com.xpidermetal.app.ui.lyrics.LyricsSearchScreen
import com.xpidermetal.app.ui.lyrics.LyricsSearchViewModel
import com.xpidermetal.app.ui.lyrics.LyricsUploadDialog
import com.xpidermetal.app.data.tasks.TaskKind
import com.xpidermetal.app.ui.tasks.BackgroundTasksViewModel
import com.xpidermetal.app.ui.tags.OrganizeDialog
import com.xpidermetal.app.ui.tags.OrganizeViewModel
import com.xpidermetal.app.ui.tags.TagEditorScreen
import com.xpidermetal.app.ui.tags.TagEditorViewModel
import com.xpidermetal.app.ui.upload.SongUploadDialog
import com.xpidermetal.app.ui.upload.SongUploadViewModel
import com.xpidermetal.app.ui.lyrics.LyricsWebBrowserScreen
import com.xpidermetal.app.ui.merge.MergeScreen
import com.xpidermetal.app.ui.mix.MixScreen
import com.xpidermetal.app.ui.mood.MoodReadyViewModel
import com.xpidermetal.app.ui.mood.MoodScreen
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import kotlinx.coroutines.flow.filter
import com.xpidermetal.app.ui.player.NowPlayingScreen
import com.xpidermetal.app.ui.player.NowPlayingViewModel
import com.xpidermetal.app.ui.settings.SettingsScreen
import com.xpidermetal.app.ui.settings.SettingsSection
import com.xpidermetal.app.ui.settings.SettingsSectionScreen
import com.xpidermetal.app.ui.settings.SettingsViewModel
import com.xpidermetal.app.ui.sleep.SleepScreen
import com.xpidermetal.app.ui.sleep.SleepViewModel
import com.xpidermetal.app.ui.stats.StatsScreen
import com.xpidermetal.app.ui.stats.StatsViewModel

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val EQUALIZER = "equalizer"
    const val SETTINGS = "settings"
    const val SETTINGS_SECTION = "settings/{section}"
    const val NOW_PLAYING = "now_playing"
    const val TRACK_INFO = "track_info/{trackId}"
    const val BAND_INFO = "band_info/{trackId}"
    const val MEMBER_INFO = "member_info/{bandId}?name={name}&url={url}"
    const val ALBUM_INFO = "album_info/{bandId}?name={name}&url={url}"
    const val YOUTUBE = "youtube?${YouTubeViewModel.QUERY}={${YouTubeViewModel.QUERY}}" +
        "&${YouTubeViewModel.IS_VIDEO}={${YouTubeViewModel.IS_VIDEO}}&${YouTubeViewModel.VIDEO_ID}={${YouTubeViewModel.VIDEO_ID}}" +
        "&${YouTubeViewModel.TITLE}={${YouTubeViewModel.TITLE}}&${YouTubeViewModel.CHANNEL}={${YouTubeViewModel.CHANNEL}}"
    const val STATS = "stats"
    const val MIX = "mix"
    const val MOOD = "mood"
    const val MERGE = "merge"
    const val TAG_EDITOR = "tag_editor/{trackId}"
    const val SLEEP = "sleep"
    const val SLEEP_HISTORY = "sleep_history"
    const val RECAP = "recap?${RecapViewModel.MONTH}={${RecapViewModel.MONTH}}"
    const val GEMINI_WEB = "gemini_web/{page}"
    const val LYRICS_SEARCH = "lyrics_search/{trackId}"
    const val LYRICS_BROWSER = "lyrics_browser/{trackId}"
    const val LYRICS_EDITOR = "lyrics_editor/{trackId}"

    fun settingsSection(section: SettingsSection) = "settings/${section.name}"
    fun recap(month: YearMonth) = "recap?${RecapViewModel.MONTH}=$month"
    fun geminiWeb(page: GeminiPage) = "gemini_web/${page.name}"
    fun trackInfo(trackId: Long) = "track_info/$trackId"
    fun bandInfo(trackId: Long) = "band_info/$trackId"
    fun memberInfo(name: String, url: String, bandId: Long) =
        "member_info/$bandId?name=${Uri.encode(name)}&url=${Uri.encode(url)}"
    fun albumInfo(name: String, url: String, bandId: Long) =
        "album_info/$bandId?name=${Uri.encode(name)}&url=${Uri.encode(url)}"
    fun youTube(query: String) = "youtube?${YouTubeViewModel.QUERY}=${Uri.encode(query)}"

    /** Of some videos only the title is known: then the first one that YouTube finds is shown. */
    fun youTubeVideo(video: BandVideo, artist: String) = youTube("$artist ${video.title}") +
        "&${YouTubeViewModel.IS_VIDEO}=true&${YouTubeViewModel.VIDEO_ID}=${YouTubeVideo.idOf(video.watchUrl).orEmpty()}" +
        "&${YouTubeViewModel.TITLE}=${Uri.encode(video.title)}&${YouTubeViewModel.CHANNEL}=${Uri.encode(artist)}"

    fun tagEditor(trackId: Long) = "tag_editor/$trackId"
    fun lyricsSearch(trackId: Long) = "lyrics_search/$trackId"
    fun lyricsBrowser(trackId: Long) = "lyrics_browser/$trackId"
    fun lyricsEditor(trackId: Long) = "lyrics_editor/$trackId"
}

private const val SAVED_LYRICS = "saved_lyrics"
private val LYRICS_ROUTES = setOf(Routes.LYRICS_SEARCH, Routes.LYRICS_BROWSER, Routes.LYRICS_EDITOR)

@Composable
fun XpiderNavGraph(
    playerController: PlayerController,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRequestFileAccess: () -> Unit,
    onChooseFolder: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
    val playbackState by playerController.state.collectAsStateWithLifecycle()

    val lyricsVm: LyricsSearchViewModel = hiltViewModel()
    val uploadsVm: SongUploadViewModel = hiltViewModel()
    val lyricsUploads = uploadsVm.lyrics
    val songUploads = uploadsVm.manager
    val songDownloads = hiltViewModel<SongDownloadViewModel>().manager
    val songDownloadState by songDownloads.state.collectAsStateWithLifecycle()
    val organizeVm: OrganizeViewModel = hiltViewModel()
    val organizer = organizeVm.organizer
    val organizeState by organizer.state.collectAsStateWithLifecycle()
    val authorizedFolders by organizeVm.authorizedFolders.collectAsStateWithLifecycle()
    val songUploadState by songUploads.state.collectAsStateWithLifecycle()
    val uploadState by lyricsUploads.state.collectAsStateWithLifecycle()
    val albumDownloadState by lyricsVm.albumState.collectAsStateWithLifecycle()

    val showChrome = currentRoute in setOf(Routes.HOME, Routes.NOW_PLAYING, Routes.LIBRARY, Routes.SETTINGS)

    val openTopLevel = { route: String ->
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Only until the library shows it
    var libraryTarget by remember { mutableStateOf<LibraryTarget?>(null) }
    val openInLibrary = { target: LibraryTarget ->
        libraryTarget = target
        openTopLevel(Routes.LIBRARY)
    }
    val openArtist = { name: String ->
        // Otherwise its tab would come back to the screens that were opened from the player
        navController.popBackStack(Routes.NOW_PLAYING, inclusive = false)
        openInLibrary(LibraryTarget.Detail(LibraryDrillDown.ArtistDetail(Artist(name, 0, 0, null))))
    }

    val openMember = { member: BandMember, bandId: Long ->
        member.pageUrl?.let { url ->
            navController.navigate(Routes.memberInfo(member.name, url, bandId)) { launchSingleTop = true }
        }
        Unit
    }

    // From the library there is no player to go back to: it returns there
    val leaveSavedLyrics = { message: String ->
        if (navController.popBackStack(Routes.NOW_PLAYING, inclusive = false)) {
            navController.currentBackStackEntry?.savedStateHandle?.set(SAVED_LYRICS, message)
        } else {
            while (navController.currentDestination?.route in LYRICS_ROUTES && navController.popBackStack()) Unit
        }
    }
    LaunchedEffect(lyricsVm) { lyricsVm.saved.collect { leaveSavedLyrics(it) } }

    // The mood that the user was waiting for, in another screen or in another app
    val moodDetector = hiltViewModel<MoodReadyViewModel>().detector
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moodDetector) {
        moodDetector.needsScreen.flowWithLifecycle(lifecycle).filter { it }.collect {
            if (navController.currentDestination?.route != Routes.MOOD) {
                Toast.makeText(context, context.getString(R.string.mood_ready_short), Toast.LENGTH_SHORT).show()
                navController.navigate(Routes.MOOD) { launchSingleTop = true }
            }
        }
    }

    val tasksVm: BackgroundTasksViewModel = hiltViewModel()
    val tasks by tasksVm.tasks.tasks.collectAsStateWithLifecycle()
    val activeTasks by tasksVm.activeCount.collectAsStateWithLifecycle()
    LaunchedEffect(tasksVm) {
        // The mood already shows how it goes in its screen
        tasksVm.tasks.started.filter { it.kind != TaskKind.MOOD }.collect {
            Toast.makeText(context, context.getString(R.string.task_started, context.getString(it.kind.label)), Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(tasksVm) {
        // Somebody touched the notification of a task
        tasksVm.tasks.needsScreen.filter { it }.collect {
            tasksVm.tasks.onScreenOpened()
            navController.navigate(Routes.settingsSection(SettingsSection.TASKS)) { launchSingleTop = true }
        }
    }

    val openNowPlaying = { openTopLevel(Routes.NOW_PLAYING) }
    val openEqualizer = { navController.navigate(Routes.EQUALIZER) { launchSingleTop = true } }
    val openSleepHistory = { navController.navigate(Routes.SLEEP_HISTORY) { launchSingleTop = true } }
    val openRecap = { month: YearMonth -> navController.navigate(Routes.recap(month)) { launchSingleTop = true } }
    val openGemini = { page: GeminiPage -> navController.navigate(Routes.geminiWeb(page)) { launchSingleTop = true } }
    val openMerge = { navController.navigate(Routes.MERGE) { launchSingleTop = true } }
    val openYouTube = { navController.navigate(Routes.youTube("")) { launchSingleTop = true } }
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
                        TopLevelItem(Icons.Outlined.PlayCircle, R.string.nav_now_playing, currentRoute == Routes.NOW_PLAYING, onClick = openNowPlaying)
                        TopLevelItem(Icons.Outlined.LibraryMusic, R.string.nav_library, currentRoute == Routes.LIBRARY) {
                            openTopLevel(Routes.LIBRARY)
                        }
                        TopLevelItem(Icons.Outlined.Settings, R.string.nav_settings, currentRoute == Routes.SETTINGS, activeTasks) {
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
                        onOpenSleepHistory = openSleepHistory,
                        onOpenEqualizer = openEqualizer,
                        onOpenStats = { navController.navigate(Routes.STATS) { launchSingleTop = true } },
                        onOpenMix = { navController.navigate(Routes.MIX) { launchSingleTop = true } },
                        onOpenMood = { navController.navigate(Routes.MOOD) { launchSingleTop = true } },
                        onOpenRecap = openRecap,
                        onOpenYouTube = openYouTube,
                        onOpenMerge = openMerge,
                        onOpenBackup = {
                            navController.navigate(Routes.settingsSection(SettingsSection.BACKUP)) { launchSingleTop = true }
                        },
                        onOpenLibrary = openInLibrary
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
                        onDownloadLyrics = lyricsVm::download,
                        onEditLyrics = { id -> navController.navigate(Routes.lyricsEditor(id)) },
                        onEditTags = { id -> navController.navigate(Routes.tagEditor(id)) },
                        onRenameFiles = organizer::openRename,
                        onRestructureFolders = organizer::openRestructure,
                        onDownloadAlbumLyrics = { albumName, tracks ->
                            lyricsVm.openAlbumDownload(albumName, tracks)
                        },
                        onUploadSongs = songUploads::open,
                        onDownloadSongs = songDownloads::download,
                        onEditTabs = { navController.navigate(Routes.settingsSection(SettingsSection.TABS)) },
                        onOpenArtistInfo = { id -> navController.navigate(Routes.bandInfo(id)) { launchSingleTop = true } },
                        target = libraryTarget,
                        onTargetShown = { libraryTarget = null }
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
                        tasks = tasks,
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
                        onRequestFileAccess = onRequestFileAccess,
                        onRequestAddSafFolder = onChooseFolder,
                        onOpenSection = { navController.navigate(Routes.settingsSection(it)) { launchSingleTop = true } },
                        onOpenMerge = openMerge,
                        onOpenYouTube = openYouTube,
                        onOpenGemini = openGemini,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Routes.NOW_PLAYING) { entry ->
                    val savedLyrics by entry.savedStateHandle.getStateFlow<String?>(SAVED_LYRICS, null)
                        .collectAsStateWithLifecycle()
                    val vm: NowPlayingViewModel = hiltViewModel()
                    NowPlayingScreen(
                        viewModel = vm,
                        songImages = hiltViewModel(),
                        onOpenLyricsSearch = { id -> navController.navigate(Routes.lyricsSearch(id)) },
                        onOpenLyricsEditor = { id -> navController.navigate(Routes.lyricsEditor(id)) },
                        onOpenTrackInfo = { id ->
                            navController.navigate(Routes.trackInfo(id)) { launchSingleTop = true }
                        },
                        onOpenSleep = openSleep,
                        onOpenSleepHistory = openSleepHistory,
                        onUploadLyrics = { track -> lyricsUploads.open(listOf(track)) },
                        onDownloadSong = { track -> songDownloads.download(listOf(track)) },
                        onRequestAddSafFolder = onRequestFileAccess,
                        savedLyricsMessage = savedLyrics,
                        onSavedLyricsShown = { entry.savedStateHandle[SAVED_LYRICS] = null }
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
                        },
                        onEditTags = {
                            navController.navigate(Routes.tagEditor(trackId)) { launchSingleTop = true }
                        }
                    )
                }
                composable(
                    route = Routes.YOUTUBE,
                    arguments = listOf(
                        navArgument(YouTubeViewModel.QUERY) { defaultValue = "" },
                        navArgument(YouTubeViewModel.IS_VIDEO) { defaultValue = false },
                        navArgument(YouTubeViewModel.VIDEO_ID) { defaultValue = "" },
                        navArgument(YouTubeViewModel.TITLE) { defaultValue = "" },
                        navArgument(YouTubeViewModel.CHANNEL) { defaultValue = "" }
                    )
                ) {
                    val vm: YouTubeViewModel = hiltViewModel()
                    YouTubeScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }
                composable(
                    route = Routes.BAND_INFO,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) {
                    val vm: BandInfoViewModel = hiltViewModel()
                    BandInfoScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onSearchYouTube = { query -> navController.navigate(Routes.youTube(query)) { launchSingleTop = true } },
                        onOpenVideo = { video, artist ->
                            navController.navigate(Routes.youTubeVideo(video, artist)) { launchSingleTop = true }
                        },
                        onOpenArtist = openArtist,
                        onOpenMember = openMember,
                        onOpenAlbum = { release, bandId ->
                            release.pageUrl?.let { url ->
                                navController.navigate(Routes.albumInfo(release.title, url, bandId)) { launchSingleTop = true }
                            }
                        }
                    )
                }
                composable(
                    route = Routes.MEMBER_INFO,
                    arguments = listOf(
                        navArgument("bandId") { type = NavType.LongType },
                        navArgument("name") { defaultValue = "" },
                        navArgument("url") { defaultValue = "" }
                    )
                ) {
                    val vm: MemberInfoViewModel = hiltViewModel()
                    MemberInfoScreen(viewModel = vm, onBack = { navController.popBackStack() }, onOpenArtist = openArtist)
                }
                composable(
                    route = Routes.ALBUM_INFO,
                    arguments = listOf(
                        navArgument("bandId") { type = NavType.LongType },
                        navArgument("name") { defaultValue = "" },
                        navArgument("url") { defaultValue = "" }
                    )
                ) {
                    val vm: AlbumInfoViewModel = hiltViewModel()
                    AlbumInfoScreen(viewModel = vm, onBack = { navController.popBackStack() }, onOpenMember = openMember)
                }
                composable(
                    route = Routes.TAG_EDITOR,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) {
                    val vm: TagEditorViewModel = hiltViewModel()
                    TagEditorScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onAuthorizeFolder = onRequestFileAccess
                    )
                }
                composable(Routes.STATS) {
                    val vm: StatsViewModel = hiltViewModel()
                    StatsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenNowPlaying = openNowPlaying,
                        onOpenArtist = openArtist,
                        onOpenRecap = { openRecap(YearMonth.now()) }
                    )
                }
                composable(
                    route = Routes.RECAP,
                    arguments = listOf(navArgument(RecapViewModel.MONTH) { defaultValue = YearMonth.now().toString() })
                ) {
                    val vm: RecapViewModel = hiltViewModel()
                    RecapScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenNowPlaying = openNowPlaying,
                        onOpenArtist = openArtist,
                        onOpenSleepHistory = openSleepHistory
                    )
                }
                composable(Routes.SLEEP_HISTORY) {
                    val vm: SleepHistoryViewModel = hiltViewModel()
                    SleepHistoryScreen(viewModel = vm, onBack = { navController.popBackStack() }, onOpenNowPlaying = openNowPlaying)
                }
                composable(Routes.GEMINI_WEB) { entry ->
                    val page = entry.arguments?.getString("page")
                        ?.let { name -> GeminiPage.entries.find { it.name == name } }
                        ?: return@composable
                    GeminiWebScreen(page = page, onBack = { navController.popBackStack() })
                }
                composable(Routes.MIX) {
                    MixScreen(viewModel = hiltViewModel(), onBack = { navController.popBackStack() }, onOpenNowPlaying = openNowPlaying)
                }
                composable(Routes.MOOD) {
                    MoodScreen(
                        viewModel = hiltViewModel(),
                        onBack = { navController.popBackStack() },
                        onOpenNowPlaying = openNowPlaying,
                        onOpenGemini = openGemini
                    )
                }
                composable(Routes.MERGE) {
                    MergeScreen(viewModel = hiltViewModel(), onBack = { navController.popBackStack() })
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
                        onRequestAddSafFolder = onRequestFileAccess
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
                        onRequestAddSafFolder = onRequestFileAccess
                    )
                }
                composable(
                    route = Routes.LYRICS_EDITOR,
                    arguments = listOf(navArgument("trackId") { type = NavType.LongType })
                ) { entry ->
                    val trackId = entry.arguments?.getLong("trackId") ?: return@composable
                    val editorVm: LyricsEditorViewModel = hiltViewModel()
                    LaunchedEffect(editorVm) { editorVm.saved.collect { leaveSavedLyrics(it) } }
                    LyricsEditorScreen(
                        trackId = trackId,
                        viewModel = editorVm,
                        onBack = { navController.popBackStack() },
                        onRequestAddSafFolder = onRequestFileAccess,
                        onOpenAiSettings = {
                            navController.navigate(Routes.settingsSection(SettingsSection.AI_SYNC)) { launchSingleTop = true }
                        }
                    )
                }
            }

            if (showChrome && currentRoute != Routes.NOW_PLAYING) {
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

    LaunchedEffect(playerController) {
        playerController.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    val mustChooseQuality by playerController.mustChooseQuality.collectAsStateWithLifecycle()
    if (mustChooseQuality) {
        StreamingQualityDialog(onChoose = playerController::chooseQuality, onDismiss = playerController::dismissQuality)
    }

    songUploadState?.takeIf { !it.isHidden }?.let { SongUploadDialog(it, songUploads) }

    songDownloadState?.takeIf { !it.isHidden }?.let { SongDownloadDialog(it, songDownloads) }

    organizeState?.takeIf { !it.isHidden }?.let { OrganizeDialog(it, organizer, authorizedFolders, onAuthorizeFolder = onRequestFileAccess) }

    uploadState?.takeIf { !it.isHidden }?.let { st ->
        LyricsUploadDialog(
            state = st,
            onSetReplace = lyricsUploads::setReplace,
            onSetReplaceAll = lyricsUploads::setReplaceAll,
            onStart = lyricsUploads::start,
            onHide = lyricsUploads::hide,
            onDismiss = lyricsUploads::dismiss
        )
    }

    albumDownloadState?.let { st ->
        AlbumLyricsDownloadDialog(
            state = st,
            onToggleUpgradePlain = lyricsVm::updateAlbumUpgradePlain,
            onStart = lyricsVm::startAlbumDownload,
            onStop = { st.download?.let(lyricsVm.downloads::stop) },
            onRetry = { st.download?.let(lyricsVm.downloads::retry) },
            onDismiss = lyricsVm::dismissAlbumDownload,
            onOpenManualSearch = { trackId ->
                lyricsVm.dismissAlbumDownload()
                navController.navigate(Routes.lyricsSearch(trackId))
            },
            onRequestAddSafFolder = onRequestFileAccess
        )
    }
}

@Composable
private fun RowScope.TopLevelItem(
    icon: ImageVector,
    @StringRes label: Int,
    selected: Boolean,
    /** What is going on behind it, 0 for nothing. */
    badge: Int = 0,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            BadgedBox(badge = { if (badge > 0) CountBadge(badge) }) { Icon(icon, contentDescription = null) }
        },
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

@Composable
private fun CountBadge(count: Int) {
    val description = pluralStringResource(R.plurals.tasks_active, count, count)
    Badge(modifier = Modifier.semantics { contentDescription = description }) { Text(if (count > 99) "99+" else "$count") }
}
