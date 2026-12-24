package com.xpidermetal.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.GeminiUsageTotals
import com.xpidermetal.app.core.model.AppLanguage
import com.xpidermetal.app.core.model.CustomThemePalette
import com.xpidermetal.app.core.model.DarkModePreference
import com.xpidermetal.app.core.model.HeadsetSettings
import com.xpidermetal.app.core.model.JellyfinAccount
import com.xpidermetal.app.core.model.LibraryTabs
import com.xpidermetal.app.core.model.LyricsFont
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.LyricsSettings
import com.xpidermetal.app.core.model.FrameStyle
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.model.VisualizerSettings
import com.xpidermetal.app.core.model.SafFolder
import com.xpidermetal.app.core.model.ScraperSiteConfig
import com.xpidermetal.app.core.model.ThemeConfig
import com.xpidermetal.app.core.model.ThemeMode
import com.xpidermetal.app.data.ai.LocalModelManager
import com.xpidermetal.app.data.ai.LocalModelStatus
import com.xpidermetal.app.data.ai.OllamaClient
import com.xpidermetal.app.data.ai.OllamaException
import com.xpidermetal.app.data.ai.OllamaModel
import com.xpidermetal.app.data.jellyfin.JellyfinRepository
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.xpidermetal.app.data.scanner.ManualScan
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface OllamaServerState {
    data object Unknown : OllamaServerState
    data object Asking : OllamaServerState
    data class Ready(val models: List<OllamaModel>) : OllamaServerState
    data class Failed(val message: String) : OllamaServerState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val localModelManager: LocalModelManager,
    private val ollama: OllamaClient,
    jellyfinRepository: JellyfinRepository,
    private val manualScan: ManualScan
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

    fun setFrame(style: FrameStyle) {
        viewModelScope.launch { settingsRepository.setVisualizer(settingsRepository.visualizer.first().copy(frame = style)) }
    }

    val progressEffect: StateFlow<ProgressEffect> = settingsRepository.progressEffect.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressEffect.SEGMENTS
    )

    /** Null until it is read, so that the switches don't move by themselves. */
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
