package com.jehutyx.apps.xpidermetal.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.AppLanguage
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.DarkModePreference
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsageTotals
import com.jehutyx.apps.xpidermetal.core.model.HeadsetSettings
import com.jehutyx.apps.xpidermetal.core.model.HomeLayout
import com.jehutyx.apps.xpidermetal.core.model.JellyfinAccount
import com.jehutyx.apps.xpidermetal.core.model.LibraryTabs
import com.jehutyx.apps.xpidermetal.core.model.LocalAiApp
import com.jehutyx.apps.xpidermetal.core.model.Look
import com.jehutyx.apps.xpidermetal.core.model.LookFile
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcons
import com.jehutyx.apps.xpidermetal.core.model.LyricsSaveTarget
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.model.OwnBuild
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import com.jehutyx.apps.xpidermetal.core.model.ScraperSiteConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.core.model.VisualizerSettings
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.SongSkip
import com.jehutyx.apps.xpidermetal.data.ai.LocalAiClient
import com.jehutyx.apps.xpidermetal.data.ai.LocalAiException
import com.jehutyx.apps.xpidermetal.data.ai.LocalModelManager
import com.jehutyx.apps.xpidermetal.data.ai.LocalModelStatus
import com.jehutyx.apps.xpidermetal.data.ai.OllamaClient
import com.jehutyx.apps.xpidermetal.data.ai.OllamaException
import com.jehutyx.apps.xpidermetal.data.ai.OllamaModel
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.ManualScan
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface OllamaServerState {
    data object Unknown : OllamaServerState
    data object Asking : OllamaServerState
    data class Ready(val models: List<OllamaModel>) : OllamaServerState
    data class Failed(val message: String) : OllamaServerState
}

sealed interface LocalAiState {
    data object Unknown : LocalAiState
    data object Asking : LocalAiState
    data class Ready(val models: List<String>) : LocalAiState
    data class Failed(val message: String) : LocalAiState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val localModelManager: LocalModelManager,
    private val ollama: OllamaClient,
    private val localAiClient: LocalAiClient,
    private val strings: AppStrings,
    jellyfinRepository: JellyfinRepository,
    private val manualScan: ManualScan,
    private val playerController: PlayerController
) : ViewModel() {

    val themeConfig: StateFlow<ThemeConfig> = settingsRepository.themeConfig.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ThemeConfig()
    )

    val hasFullFileAccess: StateFlow<Boolean> = libraryRepository.hasFullFileAccess

    /** Only those that the user chose, which can be taken back here. */
    val safFolders: StateFlow<List<SafFolder>> = libraryRepository.safFolders.map { all -> all.filterNot { it.isFullAccess } }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /** Null until it is read, so the editor doesn't begin with the default order. */
    val libraryTabs: StateFlow<LibraryTabs?> = settingsRepository.libraryTabs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    /** Null until it is read. */
    val visualizer: StateFlow<VisualizerSettings?> = settingsRepository.visualizer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How everything looks now. Null until it is read. */
    val look: StateFlow<Look?> = settingsRepository.look.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val ownBuilds: StateFlow<List<OwnBuild>> =
        settingsRepository.ownBuilds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null if nothing plays. The samples of a build are drawn on it. */
    val currentCover: String? get() = playerController.state.value.currentTrack?.albumArtUri

    fun applyLook(look: Look) {
        viewModelScope.launch { settingsRepository.setLook(look) }
    }

    /** It is also used from now on. */
    fun saveBuild(build: OwnBuild) {
        viewModelScope.launch {
            settingsRepository.saveBuild(build)
            settingsRepository.setLook(build.look)
        }
    }

    /** They are only added to those of the user: the look of now stays. Gives how many were new. */
    suspend fun addBuilds(files: List<LookFile>, unnamed: String): Int = settingsRepository.addBuilds(files, unnamed)

    fun deleteBuild(build: OwnBuild) {
        viewModelScope.launch { settingsRepository.deleteBuild(build.id) }
    }

    val skipLimit: StateFlow<Int> = settingsRepository.skipLimit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongSkip.DEFAULT_TIMES)

    fun changeSkipLimit(by: Int) {
        viewModelScope.launch { settingsRepository.setSkipLimit(skipLimit.value + by) }
    }

    fun setFrame(style: FrameStyle) {
        viewModelScope.launch { settingsRepository.setVisualizer(settingsRepository.visualizer.first().copy(frame = style)) }
    }

    val progressEffect: StateFlow<ProgressEffect> = settingsRepository.progressEffect.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressEffect.SEGMENTS
    )

    /** Null until it is read, so that the switches don't move by themselves. */
    /** Null until it is read. */
    val isPipOn: StateFlow<Boolean?> = settingsRepository.isPipOn.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPipOn(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setPipOn(isOn) }
    }

    val headsetSettings: StateFlow<HeadsetSettings?> = settingsRepository.headsetSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val lyricsFont: StateFlow<LyricsFont> = settingsRepository.lyricsFont.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LyricsFont.GROTESK
    )

    val lyricsSettings: StateFlow<LyricsSettings> = settingsRepository.lyricsSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LyricsSettings()
    )

    val aiSyncSettings: StateFlow<AiSyncSettings> = settingsRepository.aiSyncSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AiSyncSettings()
    )

    /** Null until it is read. */
    val geminiUsage: StateFlow<GeminiUsageTotals?> = settingsRepository.geminiUsage.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val jellyfinAccount: StateFlow<JellyfinAccount?> = jellyfinRepository.account.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val localModels: StateFlow<List<LocalModelStatus>> = localModelManager.statuses

    fun setLibraryTabs(tabs: LibraryTabs) {
        viewModelScope.launch { settingsRepository.setLibraryTabs(tabs) }
    }

    fun updateHeadsetSettings(transform: (HeadsetSettings) -> HeadsetSettings) {
        viewModelScope.launch { settingsRepository.updateHeadsetSettings(transform) }
    }

    val lyricsIcons: StateFlow<LyricsIcons> =
        settingsRepository.lyricsIcons.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsIcons())

    fun setLyricsIcons(icons: LyricsIcons) {
        viewModelScope.launch { settingsRepository.setLyricsIcons(icons) }
    }

    fun setLyricsFont(font: LyricsFont) {
        viewModelScope.launch { settingsRepository.setLyricsFont(font) }
    }

    fun setProgressEffect(effect: ProgressEffect) {
        viewModelScope.launch { settingsRepository.setProgressEffect(effect) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDarkMode(pref: DarkModePreference) {
        viewModelScope.launch { settingsRepository.setDarkMode(pref) }
    }

    fun setCustomPalette(palette: CustomThemePalette) {
        viewModelScope.launch { settingsRepository.setCustomPalette(palette) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanMessage = MutableStateFlow<String?>(null)
    val scanMessage: StateFlow<String?> = _scanMessage.asStateFlow()

    fun scanLibrary() {
        if (_isScanning.value) return
        _isScanning.value = true
        _scanMessage.value = null
        viewModelScope.launch {
            _scanMessage.value = manualScan.run()
            _isScanning.value = false
        }
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            libraryRepository.addSafFolder(treeUri)
            libraryRepository.scanLibrary()
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch {
            libraryRepository.removeSafFolder(treeUri)
        }
    }

    fun setMusixmatchApiKey(key: String) {
        viewModelScope.launch { settingsRepository.setMusixmatchApiKey(key) }
    }

    fun setGeniusAccessToken(token: String) {
        viewModelScope.launch { settingsRepository.setGeniusAccessToken(token) }
    }

    fun setLyricsSaveTarget(target: LyricsSaveTarget) {
        viewModelScope.launch { settingsRepository.setLyricsSaveTarget(target) }
    }

    fun setWriteId3SyltFrame(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWriteId3SyltFrame(enabled) }
    }

    fun setEnableHeadlessScraper(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setEnableHeadlessScraper(enabled) }
    }

    fun toggleScraperSite(siteId: String, enabled: Boolean) {
        viewModelScope.launch {
            val updated = lyricsSettings.value.scraperSites.map {
                if (it.id == siteId) it.copy(enabled = enabled) else it
            }
            settingsRepository.setScraperSites(updated)
        }
    }

    fun addCustomScraperSite(name: String, urlTemplate: String, cssSelector: String) {
        if (name.isBlank() || urlTemplate.isBlank()) return
        viewModelScope.launch {
            val newSite = ScraperSiteConfig(
                id = "custom_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                searchUrlTemplate = urlTemplate.trim(),
                lyricsCssSelector = cssSelector.trim(),
                enabled = true,
                isBuiltIn = false
            )
            settingsRepository.setScraperSites(lyricsSettings.value.scraperSites + newSite)
        }
    }

    fun removeCustomScraperSite(siteId: String) {
        viewModelScope.launch {
            val updated = lyricsSettings.value.scraperSites.filterNot { it.id == siteId && !it.isBuiltIn }
            settingsRepository.setScraperSites(updated)
        }
    }

    // ---- Phase 4: AI Sync & On-Device Model Manager ----

    fun setAiSyncEngine(engine: AiSyncEngine) {
        viewModelScope.launch { settingsRepository.setAiSyncEngine(engine) }
    }

    fun setGeminiApiKey(key: String) {
        viewModelScope.launch { settingsRepository.setGeminiApiKey(key) }
    }

    fun setGeminiModel(model: String) {
        viewModelScope.launch { settingsRepository.setGeminiModel(model) }
    }

    fun setOpenAiApiKey(key: String) {
        viewModelScope.launch { settingsRepository.setOpenAiApiKey(key) }
    }

    private val _ollamaServer = MutableStateFlow<OllamaServerState>(OllamaServerState.Unknown)
    val ollamaServer: StateFlow<OllamaServerState> = _ollamaServer.asStateFlow()
    private var ollamaJob: Job? = null

    fun setOllamaUrl(url: String) {
        // What is known is of the server before
        ollamaJob?.cancel()
        _ollamaServer.value = OllamaServerState.Unknown
        viewModelScope.launch { settingsRepository.setOllamaUrl(url) }
    }

    fun setOllamaLyricsModel(model: String) {
        viewModelScope.launch { settingsRepository.setOllamaLyricsModel(model) }
    }

    fun setOllamaMoodModel(model: String) {
        viewModelScope.launch { settingsRepository.setOllamaMoodModel(model) }
    }

    fun findOllamaModels() {
        ollamaJob?.cancel()
        _ollamaServer.value = OllamaServerState.Asking
        ollamaJob = viewModelScope.launch {
            _ollamaServer.value = try {
                OllamaServerState.Ready(ollama.models(settingsRepository.aiSyncSettings.first().ollamaUrl))
            } catch (e: OllamaException) {
                OllamaServerState.Failed(e.message.orEmpty())
            }
        }
    }

    private val _localAi = MutableStateFlow<LocalAiState>(LocalAiState.Unknown)
    val localAi: StateFlow<LocalAiState> = _localAi.asStateFlow()
    private var localAiJob: Job? = null

    /** What is known is of how it was before. */
    private fun changeLocalAi(change: suspend () -> Unit) {
        localAiJob?.cancel()
        _localAi.value = LocalAiState.Unknown
        viewModelScope.launch { change() }
    }

    fun setLocalAiApp(app: LocalAiApp) = changeLocalAi { settingsRepository.setLocalAiApp(app) }

    fun setLocalAiUrl(url: String) = changeLocalAi { settingsRepository.setLocalAiUrl(url) }

    fun setLocalAiKey(key: String) = changeLocalAi { settingsRepository.setLocalAiKey(key) }

    fun setLocalAiModel(model: String) {
        viewModelScope.launch { settingsRepository.setLocalAiModel(model) }
    }

    fun setLocalImageKey(key: String) {
        viewModelScope.launch { settingsRepository.setLocalImageKey(key) }
    }

    fun setLocalImageUrl(url: String) {
        viewModelScope.launch { settingsRepository.setLocalImageUrl(url) }
    }

    fun testLocalAi() {
        localAiJob?.cancel()
        _localAi.value = LocalAiState.Asking
        localAiJob = viewModelScope.launch {
            val settings = settingsRepository.aiSyncSettings.first()
            _localAi.value = try {
                val models = localAiClient.models(settings.localUrl, settings.localApiKey)
                if (models.isEmpty()) LocalAiState.Failed(strings.get(R.string.local_app_error_no_model)) else LocalAiState.Ready(models)
            } catch (e: LocalAiException) {
                LocalAiState.Failed(e.message.orEmpty())
            }
        }
    }

    val appMode: StateFlow<AppMode> = settingsRepository.appMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppMode.ADVANCED)

    fun setAppMode(mode: AppMode) {
        viewModelScope.launch { settingsRepository.setAppMode(mode) }
    }

    val birthday: StateFlow<LocalDate?> = settingsRepository.birthday
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setBirthday(day: LocalDate?) {
        viewModelScope.launch { settingsRepository.setBirthday(day) }
    }

    /** Null until it is read. */
    val homeLayout: StateFlow<HomeLayout?> = settingsRepository.homeLayout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setHomeLayout(layout: HomeLayout) {
        viewModelScope.launch { settingsRepository.setHomeLayout(layout) }
    }

    /** Shows the welcome again. */
    fun repeatWelcome() {
        viewModelScope.launch { settingsRepository.setWelcomeSeen(false) }
    }

    fun setChooseLyrics(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setChooseLyrics(isOn) }
    }

    fun setWhisperXServerUrl(url: String) {
        viewModelScope.launch { settingsRepository.setWhisperXServerUrl(url) }
    }

    fun setWhisperXAuthToken(token: String) {
        viewModelScope.launch { settingsRepository.setWhisperXAuthToken(token) }
    }

    fun setAiEnhancedWords(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAiEnhancedWords(enabled) }
    }

    fun downloadLocalModel(modelId: String) {
        localModelManager.startDownload(modelId)
    }

    fun deleteLocalModel(modelId: String) {
        localModelManager.deleteModel(modelId)
    }
}
