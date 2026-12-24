package com.xpidermetal.app.ui.player

import com.xpidermetal.app.core.model.LyricsFont
import com.xpidermetal.app.ui.lyrics.LyricsSaver
import com.xpidermetal.app.ui.lyrics.LyricsSavingState
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.model.BackgroundSettings
import com.xpidermetal.app.core.model.VisualizerSettings
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsDownloads
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.repository.SongDeleteResult
import com.xpidermetal.app.data.repository.SongDeleter
import com.xpidermetal.app.core.util.TranslationText
import com.xpidermetal.app.data.translate.MeteredDownloadException
import com.xpidermetal.app.data.translate.TextTranslator
import com.xpidermetal.app.data.translate.TranslationException
import com.xpidermetal.app.player.AudioSpectrum
import com.xpidermetal.app.player.MixMode
import com.xpidermetal.app.core.audio.AutoEqCurve
import com.xpidermetal.app.player.AutoEqualizerMode
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.player.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LyricsTranslation {
    data object Off : LyricsTranslation

    /** [isDownloading] the Spanish model, only the first time. */
    data class Working(val isDownloading: Boolean = false) : LyricsTranslation

    /**
     * One text for each line of [lyrics], which are in the language [from] if it is known.
     * [title] is that of the song, or null if it stays the same.
     */
    data class Ready(val lyrics: ParsedLyrics, val lines: List<String>, val title: String?, val from: String?) : LyricsTranslation
    data object AlreadySpanish : LyricsTranslation

    /** The phone can't translate from [language], a code such as `la`. */
    data class NotSupported(val language: String) : LyricsTranslation

    /** Only mobile data could download the language, and nobody has asked for that. */
    data object NeedsDownload : LyricsTranslation
    data object Failed : LyricsTranslation
}

/** How the search in Jellyfin goes, for a song without lyrics on this phone. */
enum class ServerLyricsState { NOT_NEEDED, LOADING, NONE, FAILED }

private data class TranslationWork(val lyrics: ParsedLyrics?, val isShowing: Boolean, val allowMetered: Boolean)

/** A song that is about to be deleted. With a [request], Android has to ask the user. */
data class SongDeletion(
    val track: Track,
    val isWorking: Boolean = false,
    val request: IntentSender? = null,
    val error: String? = null
)

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val lyricsDownloads: LyricsDownloads,
    private val jellyfinLyricsRepository: JellyfinLyricsRepository,
    jellyfinCatalog: JellyfinCatalogRepository,
    private val settingsRepository: AppSettingsRepository,
    private val translator: TextTranslator,
    private val songDeleter: SongDeleter,
    private val saver: LyricsSaver,
    val spectrum: AudioSpectrum,
    val mixMode: MixMode,
    autoEqualizer: AutoEqualizerMode,
    private val strings: AppStrings
) : ViewModel() {

    val isAutoEq: StateFlow<Boolean> = settingsRepository.audioSettings.map { it.isAuto }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val autoEqCurve: StateFlow<AutoEqCurve?> = autoEqualizer.curve

    fun setAutoEq(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoEq(isOn) }
    }

    val progressEffect: StateFlow<ProgressEffect> = settingsRepository.progressEffect
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressEffect.SEGMENTS)

    fun setProgressEffect(effect: ProgressEffect) {
        viewModelScope.launch { settingsRepository.setProgressEffect(effect) }
    }

    val lyricsFont: StateFlow<LyricsFont> = settingsRepository.lyricsFont
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsFont.GROTESK)

    fun setLyricsFont(font: LyricsFont) {
        viewModelScope.launch { settingsRepository.setLyricsFont(font) }
    }

    /** Null until it is read, so that a visualizer that is off doesn't show up for a moment. */
    val visualizer: StateFlow<VisualizerSettings?> = settingsRepository.visualizer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setVisualizer(settings: VisualizerSettings) {
        viewModelScope.launch { settingsRepository.setVisualizer(settings) }
    }

    /** Null until it is read, so that the picture doesn't show up for a moment when it isn't wanted. */
    val background: StateFlow<BackgroundSettings?> = settingsRepository.playerBackground
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setBackground(settings: BackgroundSettings) {
        viewModelScope.launch { settingsRepository.setPlayerBackground(settings) }
    }

    private val _deletion = MutableStateFlow<SongDeletion?>(null)
    val deletion: StateFlow<SongDeletion?> = _deletion.asStateFlow()

    fun askToDelete(track: Track) {
        _deletion.value = SongDeletion(track)
    }

    fun cancelDeletion() {
        _deletion.value = null
    }

    fun confirmDeletion() = runDeletion { songDeleter.delete(it) }

    /** What the user answered to Android. */
    fun onDeletionConsent(isGranted: Boolean) {
        if (isGranted) runDeletion { songDeleter.afterConsent(it) } else cancelDeletion()
    }

    private fun runDeletion(step: suspend (Track) -> SongDeleteResult) {
        val track = _deletion.value?.track ?: return
        _deletion.value = SongDeletion(track, isWorking = true)
        viewModelScope.launch {
            when (val result = step(track)) {
                is SongDeleteResult.Deleted -> {
                    playerController.removeFromQueue(result.ids)
                    _deletion.value = null
                }
                is SongDeleteResult.NeedsConsent -> _deletion.value = SongDeletion(track, isWorking = true, request = result.request)
                is SongDeleteResult.Failed -> _deletion.value = SongDeletion(track, error = result.message)
            }
        }
    }

    private val _activeLyrics = MutableStateFlow<ParsedLyrics?>(null)
    val activeLyrics: StateFlow<ParsedLyrics?> = _activeLyrics.asStateFlow()

    val canUploadLyrics: StateFlow<Boolean> = jellyfinLyricsRepository.canUpload
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Nothing is translated, nor downloaded for it, while the lyrics are not on the screen. */
    private val isShowingLyrics = MutableStateFlow(false)

    /** How many times the user asked for the translation, which also allows using mobile data. */
    private val translationRequests = MutableStateFlow(0)
    private val _translation = MutableStateFlow<LyricsTranslation>(LyricsTranslation.Off)

    /** To Spanish, from whatever language the lyrics are in. It is on until the user turns it off. */
    val translation: StateFlow<LyricsTranslation> = _translation.asStateFlow()

    fun toggleTranslation() {
        val current = _translation.value
        // After a failure, the button tries again
        val turnsOff = current != LyricsTranslation.Off &&
            current != LyricsTranslation.Failed && current != LyricsTranslation.NeedsDownload
        if (!turnsOff) translationRequests.update { it + 1 }
        viewModelScope.launch { settingsRepository.setAutoTranslate(!turnsOff) }
    }

    fun setShowingLyrics(isShowing: Boolean) {
        isShowingLyrics.value = isShowing
    }

    private suspend fun translate(lyrics: ParsedLyrics, allowMetered: Boolean) {
        if ((_translation.value as? LyricsTranslation.Ready)?.lyrics === lyrics) return
        val lines = lyrics.lines.map { it.text.trim() }
        val title = TranslationText.titleToTranslate(playerController.state.value.currentTrack?.title.orEmpty())
        _translation.value = LyricsTranslation.Working()
        // Short or unusual lyrics may not be recognized: then they are taken as English
        val language = translator.languageOf(lines.joinToString("\n"))
        if (language == "es") return _translation.update { LyricsTranslation.AlreadySpanish }
        if (language != null && !translator.canTranslate(language)) {
            return _translation.update { LyricsTranslation.NotSupported(language) }
        }
        _translation.value = try {
            val translated = translator.translate(lines + title, from = language ?: "en", to = "es", allowMetered) {
                _translation.value = LyricsTranslation.Working(isDownloading = true)
            }
            LyricsTranslation.Ready(
                lyrics = lyrics,
                lines = translated.dropLast(1),
                title = translated.last().trim().takeIf { it.isNotEmpty() && !it.equals(title, ignoreCase = true) },
                from = language
            )
        } catch (_: MeteredDownloadException) {
            LyricsTranslation.NeedsDownload
        } catch (_: TranslationException) {
            LyricsTranslation.Failed
        }
    }

    private val _serverLyrics = MutableStateFlow(ServerLyricsState.NOT_NEEDED)
    val serverLyrics: StateFlow<ServerLyricsState> = _serverLyrics.asStateFlow()

    /** The same song on this phone, for one that comes from Jellyfin, or in Jellyfin for one of this phone. */
    private val links = jellyfinCatalog.links
    private var lyricsJob: Job? = null
    private var timingJob: Job? = null
    val saving: StateFlow<LyricsSavingState> = saver.state

    private val _lyricsMessage = MutableStateFlow<String?>(null)
    val lyricsMessage: StateFlow<String?> = _lyricsMessage.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                _activeLyrics, settingsRepository.autoTranslate, isShowingLyrics, translationRequests
            ) { lyrics, isWanted, isShowing, requests ->
                TranslationWork(lyrics.takeIf { isWanted }, isShowing, allowMetered = requests > 0)
            }.collectLatest { work ->
                when {
                    work.lyrics == null -> _translation.value = LyricsTranslation.Off
                    work.isShowing -> translate(work.lyrics, work.allowMetered)
                }
            }
        }
        viewModelScope.launch { showSavedLyrics() }
        viewModelScope.launch {
            var shownId: Long? = null
            combine(playerController.state.map { it.currentTrack?.id }, links) { id, links ->
                Triple(id, links.localIds[id], links.copies[id])
            }.distinctUntilChanged().collect { (trackId) ->
                // Those of the previous song would stay while the server answers
                if (trackId != shownId) {
                    _lyricsMessage.value = null
                    _activeLyrics.value = null
                }
                shownId = trackId
                if (trackId != null) loadLyrics(trackId)
            }
        }
    }

    /** Whether the lyrics of this song are being looked for in the background. */
    val isDownloadingLyrics: StateFlow<Boolean> =
        combine(playerController.state.map { it.currentTrack?.id }, links, lyricsDownloads.pendingTracks) { id, links, pending ->
            id != null && (links.localIds[id] ?: id) in pending
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun downloadLyrics(track: Track) = lyricsDownloads.start(track.title, listOf(track))

    fun reloadCurrentLyrics() {
        val id = playerController.state.value.currentTrack?.id ?: return
        loadLyrics(id)
    }

    /** They were saved in another screen, which told so with [message]. */
    fun onLyricsSaved(message: String) {
        _lyricsMessage.value = message
        reloadCurrentLyrics()
    }

    /** Those of the file, never the ones in Jellyfin. */
    fun deleteLyrics(track: Track) {
        _lyricsMessage.value = null
        viewModelScope.launch {
            val message = when (val result = lyricsRepository.deleteLyrics(track)) {
                is LyricsSaveResult.Success -> strings.get(R.string.lyrics_deleted)
                is LyricsSaveResult.NeedsSafPermission -> strings.get(R.string.saf_missing_for_folder, result.folderPath)
                is LyricsSaveResult.Error -> result.message
            }
            if (playerController.state.value.currentTrack?.id != track.id) return@launch
            _lyricsMessage.value = message
            loadLyrics(track.id)
        }
    }

    /** The same lyrics, with the times that were adjusted while listening. */
    fun saveTiming(content: String) {
        val track = playerController.state.value.currentTrack ?: return
        if (timingJob?.isActive == true) return
        _lyricsMessage.value = null
        timingJob = viewModelScope.launch {
            val error = saver.save(track, content)
            if (playerController.state.value.currentTrack?.id != track.id) return@launch
            _lyricsMessage.value = error ?: strings.get(R.string.lyrics_saved)
            if (error == null) loadLyrics(track.id)
        }
    }

    fun cancelSaving() {
        timingJob?.cancel()
    }

    /** Those of this phone first, and otherwise those of Jellyfin. */
    private fun loadLyrics(trackId: Long) {
        lyricsJob?.cancel()
        _serverLyrics.value = ServerLyricsState.NOT_NEEDED
        lyricsJob = viewModelScope.launch {
            val track = libraryRepository.getTrackById(links.value.localIds[trackId] ?: trackId)
            val local = track?.takeIf { !it.isRemote }?.let { lyricsRepository.loadLyricsForTrack(it) }
            if (local != null || (trackId >= 0 && trackId !in links.value.copies)) {
                _activeLyrics.value = local
                return@launch
            }
            _serverLyrics.value = ServerLyricsState.LOADING
            try {
                val found = jellyfinLyricsRepository.load(trackId)
                _activeLyrics.value = found
                _serverLyrics.value = if (found == null) ServerLyricsState.NONE else ServerLyricsState.NOT_NEEDED
            } catch (_: JellyfinException) {
                _serverLyrics.value = ServerLyricsState.FAILED
            }
        }
    }

    /** They may have been downloaded in the background, or saved in another screen. */
    private suspend fun showSavedLyrics() {
        lyricsRepository.saved.collect { savedId ->
            val current = playerController.state.value.currentTrack?.id ?: return@collect
            if (savedId == (links.value.localIds[current] ?: current)) loadLyrics(current)
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(track.id, track.isFavorite)
        }
    }
}
