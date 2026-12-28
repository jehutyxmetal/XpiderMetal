package com.jehutyx.apps.xpidermetal.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.audio.AutoEqCurve
import com.jehutyx.apps.xpidermetal.core.model.BackgroundSettings
import com.jehutyx.apps.xpidermetal.core.model.CoverLook
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcons
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.model.VisualizerSettings
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.TranslationText
import com.jehutyx.apps.xpidermetal.data.band.BandSource
import com.jehutyx.apps.xpidermetal.data.band.BandcampLinks
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinCatalogRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinLyricsRepository
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsDownloads
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsSaveResult
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import com.jehutyx.apps.xpidermetal.data.translate.MeteredDownloadException
import com.jehutyx.apps.xpidermetal.data.translate.TextTranslator
import com.jehutyx.apps.xpidermetal.data.translate.TranslationException
import com.jehutyx.apps.xpidermetal.player.AudioSpectrum
import com.jehutyx.apps.xpidermetal.player.AutoEqualizerMode
import com.jehutyx.apps.xpidermetal.player.MixMode
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.player.SleepTimerManager
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsSaver
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsSavingState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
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

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager,
    private val libraryRepository: LibraryRepository,
    private val visRepository: VisRepository,
    private val lyricsRepository: LyricsRepository,
    private val lyricsDownloads: LyricsDownloads,
    private val jellyfinLyricsRepository: JellyfinLyricsRepository,
    jellyfinCatalog: JellyfinCatalogRepository,
    private val settingsRepository: AppSettingsRepository,
    private val translator: TextTranslator,
    private val saver: LyricsSaver,
    val spectrum: AudioSpectrum,
    val mixMode: MixMode,
    autoEqualizer: AutoEqualizerMode,
    private val bandcampLinks: BandcampLinks,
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

    val lyricsIcons: StateFlow<LyricsIcons> = settingsRepository.lyricsIcons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsIcons())

    fun setLyricsIcons(icons: LyricsIcons) {
        viewModelScope.launch { settingsRepository.setLyricsIcons(icons) }
    }

    fun setLyricsFont(font: LyricsFont) {
        viewModelScope.launch { settingsRepository.setLyricsFont(font) }
    }

    /** Null until it is read, so that a visualizer that is off doesn't show up for a moment. */
    val visualizer: StateFlow<VisualizerSettings?> = settingsRepository.visualizer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setVisualizer(settings: VisualizerSettings) {
        viewModelScope.launch { settingsRepository.setVisualizer(settings) }
    }

    /** Null until it is read, so that the cover doesn't change in sight. */
    val coverLook: StateFlow<CoverLook?> = settingsRepository.coverLook
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setCoverLook(look: CoverLook) {
        viewModelScope.launch { settingsRepository.setCoverLook(look) }
    }

    /** Null until it is read, so that the picture doesn't show up for a moment when it isn't wanted. */
    val background: StateFlow<BackgroundSettings?> = settingsRepository.playerBackground
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setBackground(settings: BackgroundSettings) {
        viewModelScope.launch { settingsRepository.setPlayerBackground(settings) }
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

    /** Whose lyrics the file that is being chosen has. It has to outlive the screen, which may turn meanwhile. */
    var lyricsFileTarget: Track? = null

    /** The lyrics of a file, in place of the ones that there are. */
    fun loadLyricsFile(track: Track, lines: List<LrcLine>) {
        if (timingJob?.isActive == true) return
        _lyricsMessage.value = null
        timingJob = viewModelScope.launch {
            val error = saver.save(track, LrcParser.serialize(lines, synced = lines.any { it.timestampMs >= 0L }))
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

    /** Of the band that plays. Null while it isn't known, and if it has none. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val bandcampPage: StateFlow<String?> = playerController.state.map { it.currentTrack }.distinctUntilChangedBy { it?.artist }
        .flatMapLatest { track ->
            if (track == null || track.artist.isBlank() || track.artist == strings.get(R.string.unknown_artist)) return@flatMapLatest flowOf<String?>(null)
            settingsRepository.bandChoices(track.artist).map { it[BandSource.BANDCAMP.name] }.distinctUntilChanged()
                .transformLatest { chosen ->
                    emit(null)
                    emit(bandcampLinks.pageOf(track, chosen))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until it is read, so that the diamond doesn't change by itself. */
    val visIds: StateFlow<Set<Long>?> = visRepository.ids.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val visComments: StateFlow<Map<Long, String>> = visRepository.comments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun comment(track: Track, text: String) {
        viewModelScope.launch { visRepository.comment(track.id, text) }
    }

    fun toggleVis(track: Track) {
        val ids = visIds.value ?: return
        viewModelScope.launch { visRepository.set(track.id, isVis = track.id !in ids) }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(track.id, track.isFavorite)
        }
    }
}
