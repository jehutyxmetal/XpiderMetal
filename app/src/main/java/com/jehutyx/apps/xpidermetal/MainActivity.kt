package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.ui.skin.SkinBackdrop
import com.jehutyx.apps.xpidermetal.widget.GameShortcut
import com.jehutyx.apps.xpidermetal.widget.WidgetScreens
import com.jehutyx.apps.xpidermetal.widget.WidgetScreen
import com.jehutyx.apps.xpidermetal.data.lyrics.OtherLyrics
import com.jehutyx.apps.xpidermetal.ui.components.LocalOtherLyrics
import com.jehutyx.apps.xpidermetal.ui.components.LocalUserProfile
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import com.jehutyx.apps.xpidermetal.data.update.AppUpdater
import com.jehutyx.apps.xpidermetal.data.update.UpdateNotification
import com.jehutyx.apps.xpidermetal.player.SleepNotification
import com.jehutyx.apps.xpidermetal.ui.welcome.WelcomePermissions
import com.jehutyx.apps.xpidermetal.ui.welcome.WelcomeScreen
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import android.content.ActivityNotFoundException
import android.content.Context
import com.jehutyx.apps.xpidermetal.ui.components.FileAccessDialog
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import com.jehutyx.apps.xpidermetal.core.util.AppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.jehutyx.apps.xpidermetal.core.model.ThemeConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinCatalogRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.profile.UserProfile
import com.jehutyx.apps.xpidermetal.data.profile.UserProfileRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadManager
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadService
import com.jehutyx.apps.xpidermetal.data.tasks.BackgroundTasks
import com.jehutyx.apps.xpidermetal.data.tasks.TaskNotifications
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadManager
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadService
import com.jehutyx.apps.xpidermetal.player.GamePlayer
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.navigation.XpiderNavGraph
import com.jehutyx.apps.xpidermetal.ui.pip.PipController
import com.jehutyx.apps.xpidermetal.ui.pip.PipPlayer
import com.jehutyx.apps.xpidermetal.ui.theme.AlbumArtPaletteExtractor
import com.jehutyx.apps.xpidermetal.ui.theme.DynamicArtColors
import com.jehutyx.apps.xpidermetal.ui.theme.XpiderMetalTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: AppSettingsRepository
    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var playerController: PlayerController
    @Inject lateinit var gamePlayer: GamePlayer
    @Inject lateinit var jellyfinCatalog: JellyfinCatalogRepository
    @Inject lateinit var songUploads: SongUploadManager
    @Inject lateinit var songDownloads: SongDownloadManager
    @Inject lateinit var backgroundTasks: BackgroundTasks
    @Inject lateinit var sleepNotification: SleepNotification
    @Inject lateinit var updater: AppUpdater
    @Inject lateinit var updateNotification: UpdateNotification
    @Inject lateinit var widgetScreens: WidgetScreens
    @Inject lateinit var otherLyrics: OtherLyrics
    @Inject lateinit var profiles: UserProfileRepository

    private val pip by lazy { PipController(this) }
    private var hasAudioPermissionState by mutableStateOf(false)
    private var hasNotificationPermissionState by mutableStateOf(false)

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioPerm = requiredAudioPermission()
        val granted = grants[audioPerm] == true || hasAudioPermission()
        hasAudioPermissionState = granted
        hasNotificationPermissionState = hasNotificationPermission()
        if (granted && audioPerm in grants) {
            lifecycleScope.launch { libraryRepository.scanLibrary() }
        }
    }

    private val safTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                libraryRepository.addSafFolder(uri)
                if (hasAudioPermission()) {
                    libraryRepository.scanLibrary()
                }
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppLocale.overrideConfiguration(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Not again when the activity is made anew
        if (savedInstanceState == null) showWhatWasTouched(intent)

        lifecycleScope.launch(Dispatchers.Default) { GameShortcut.publish(this@MainActivity) }

        hasAudioPermissionState = hasAudioPermission()
        pip.start(settingsRepository, playerController, gamePlayer)

        lifecycleScope.launch {
            settingsRepository.themeConfig.map { it.language.tag }.distinctUntilChanged().collect { tag ->
                if (tag != AppLocale.tag(this@MainActivity)) {
                    AppLocale.setTag(this@MainActivity, tag)
                    recreate()
                }
            }
        }

        setContent {
            val themeConfig by settingsRepository.themeConfig
                .collectAsStateWithLifecycle(initialValue = ThemeConfig())
            val playbackState by playerController.state.collectAsStateWithLifecycle()

            var dynamicArtColors by remember { mutableStateOf<DynamicArtColors?>(null) }
            val currentArtUri = playbackState.currentTrack?.albumArtUri

            LaunchedEffect(currentArtUri, themeConfig.mode) {
                dynamicArtColors = if (themeConfig.mode == ThemeMode.AMOLED_DYNAMIC) {
                    AlbumArtPaletteExtractor.extract(this@MainActivity, currentArtUri)
                } else {
                    null
                }
            }

            XpiderMetalTheme(
                themeConfig = themeConfig,
                dynamicArtColors = dynamicArtColors
            ) {
                val appMode by settingsRepository.appMode.collectAsStateWithLifecycle(initialValue = AppMode.ADVANCED)
                // Null until it is read, so that neither of them shows up for a moment
                val wasWelcomeSeen by settingsRepository.wasWelcomeSeen.collectAsStateWithLifecycle<Boolean?>(initialValue = null)
                val others by otherLyrics.counts.collectAsStateWithLifecycle()
                val profile by profiles.profile.collectAsStateWithLifecycle(initialValue = UserProfile())
                CompositionLocalProvider(LocalAppMode provides appMode, LocalOtherLyrics provides others, LocalUserProfile provides profile) {
                    SkinBackdrop {
                        when (wasWelcomeSeen) {
                            null -> Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {}
                            false -> Welcome()
                            true -> Player()
                        }
                    }
                    // Over the screen that was open, which is still there on the way back
                    if (pip.isInPip) PipPlayer(playbackState.currentTrack)
                }
            }
        }
    }

    @Composable
    private fun Welcome() {
        val hasFileAccess by libraryRepository.hasFullFileAccess.collectAsStateWithLifecycle()
        WelcomeScreen(
            WelcomePermissions(
                hasAudio = hasAudioPermissionState,
                hasNotifications = hasNotificationPermissionState,
                hasFiles = hasFileAccess,
                onAskAudio = { audioPermissionLauncher.launch(arrayOf(requiredAudioPermission())) },
                onAskNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    { audioPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
                } else {
                    null
                },
                onAskFiles = ::requestFileAccess
            )
        )
    }

    @Composable
    private fun Player() {
        XpiderNavGraph(
            playerController = playerController,
            hasAudioPermission = hasAudioPermissionState,
            onRequestAudioPermission = { requestRequiredPermissions() },
            onRequestFileAccess = ::requestFileAccess,
            onChooseFolder = { safTreeLauncher.launch(null) }
        )

        val hasFileAccess by libraryRepository.hasFullFileAccess.collectAsStateWithLifecycle()
        val wasAsked by settingsRepository.wasFileAccessAsked.collectAsStateWithLifecycle(initialValue = true)
        if (canAskForFileAccess && hasAudioPermissionState && !hasFileAccess && !wasAsked) {
            val onAnswer = { lifecycleScope.launch { settingsRepository.setFileAccessAsked() } }
            FileAccessDialog(
                onAllow = {
                    onAnswer()
                    requestFileAccess()
                },
                onDismiss = { onAnswer() }
            )
        }
    }

    @Deprecated("All the screens that are opened go through here")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        pip.onOpenOther()
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pip.onUserLeave()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showWhatWasTouched(intent)
    }

    /** One of the notifications, a widget or a shortcut. */
    private fun showWhatWasTouched(intent: Intent) {
        WidgetScreen.of(intent)?.let(widgetScreens::ask)
        when (intent.action) {
            SongUploadService.ACTION_SHOW -> songUploads.show()
            SongDownloadService.ACTION_SHOW -> songDownloads.show()
            TaskNotifications.ACTION_SHOW -> backgroundTasks.askForScreen()
            SleepNotification.ACTION_SHOW -> sleepNotification.askForScreen()
            UpdateNotification.ACTION_SHOW -> updateNotification.askForScreen()
        }
    }

    override fun onStart() {
        super.onStart()
        // They may have been changed in the settings of Android
        hasAudioPermissionState = hasAudioPermission()
        hasNotificationPermissionState = hasNotificationPermission()
        jellyfinCatalog.syncIfStale()
        updater.checkIfStale()
        val couldWrite = libraryRepository.hasFullFileAccess.value
        libraryRepository.refreshFullFileAccess()
        // Now the .lrc files next to the songs can be seen too
        val isFirstTime = !couldWrite && libraryRepository.hasFullFileAccess.value
        if (hasAudioPermission()) {
            lifecycleScope.launch { if (isFirstTime) libraryRepository.scanLibrary() else libraryRepository.scanIfChanged() }
        }
    }

    private val canAskForFileAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** It is a screen of the settings of Android. Before Android 11 there isn't one, and a folder is chosen instead. */
    private fun requestFileAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return safTreeLauncher.launch(null)
        val ofThisApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", packageName, null))
        try {
            startActivity(ofThisApp)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (_: ActivityNotFoundException) {
                safTreeLauncher.launch(null)
            }
        }
    }

    private fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, requiredAudioPermission()) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasNotificationPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun requestRequiredPermissions() {
        val perms = buildList {
            add(requiredAudioPermission())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        audioPermissionLauncher.launch(perms)
    }
}
