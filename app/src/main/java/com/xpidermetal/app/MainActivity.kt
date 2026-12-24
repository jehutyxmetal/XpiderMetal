package com.xpidermetal.app

import android.content.ActivityNotFoundException
import android.content.Context
import com.xpidermetal.app.ui.components.FileAccessDialog
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import com.xpidermetal.app.core.util.AppLocale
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
import com.xpidermetal.app.core.model.ThemeConfig
import com.xpidermetal.app.core.model.ThemeMode
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.download.SongDownloadManager
import com.xpidermetal.app.data.download.SongDownloadService
import com.xpidermetal.app.data.tasks.BackgroundTasks
import com.xpidermetal.app.data.tasks.TaskNotifications
import com.xpidermetal.app.data.upload.SongUploadManager
import com.xpidermetal.app.data.upload.SongUploadService
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.ui.navigation.XpiderNavGraph
import com.xpidermetal.app.ui.theme.AlbumArtPaletteExtractor
import com.xpidermetal.app.ui.theme.DynamicArtColors
import com.xpidermetal.app.ui.theme.XpiderMetalTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: AppSettingsRepository
    @Inject lateinit var libraryRepository: LibraryRepository
    @Inject lateinit var playerController: PlayerController
    @Inject lateinit var jellyfinCatalog: JellyfinCatalogRepository
    @Inject lateinit var songUploads: SongUploadManager
    @Inject lateinit var songDownloads: SongDownloadManager
    @Inject lateinit var backgroundTasks: BackgroundTasks

    private var hasAudioPermissionState by mutableStateOf(false)

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioPerm = requiredAudioPermission()
        val granted = grants[audioPerm] == true || hasAudioPermission()
        hasAudioPermissionState = granted
        if (granted) {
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

        hasAudioPermissionState = hasAudioPermission()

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
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showWhatWasTouched(intent)
    }

    /** One of the notifications. */
    private fun showWhatWasTouched(intent: Intent) {
        when (intent.action) {
            SongUploadService.ACTION_SHOW -> songUploads.show()
            SongDownloadService.ACTION_SHOW -> songDownloads.show()
            TaskNotifications.ACTION_SHOW -> backgroundTasks.askForScreen()
        }
    }

    override fun onStart() {
        super.onStart()
        jellyfinCatalog.syncIfStale()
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
