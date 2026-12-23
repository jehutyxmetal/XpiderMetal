package com.xpidermetal.app.ui.player

import com.xpidermetal.app.data.jellyfin.JellyfinLyricsLostException
import com.xpidermetal.app.core.model.LyricsSourceType
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.data.lyrics.AlbumLyricsSelector
import com.xpidermetal.app.ui.lyrics.describeUploadFailure
import com.xpidermetal.app.ui.lyrics.LyricsFinderState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.translate.TextTranslator
import com.xpidermetal.app.data.translate.TranslationException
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

    /** One text for each line of [lyrics]. */
    data class Ready(val lyrics: ParsedLyrics, val lines: List<String>) : LyricsTranslation
    data object AlreadySpanish : LyricsTranslation
    data object NotEnglish : LyricsTranslation
    data object Failed : LyricsTranslation
}

/** How the search in Jellyfin goes, for a song without lyrics on this phone. */
enum class ServerLyricsState { NOT_NEEDED, LOADING, NONE, FAILED }

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val jellyfinLyricsRepository: JellyfinLyricsRepository,
    jellyfinCatalog: JellyfinCatalogRepository,
    private val settingsRepository: AppSettingsRepository,
    private val translator: TextTranslator,
    private val strings: AppStrings
) : ViewModel() {

    val progressEffect: StateFlow<ProgressEffect> = settingsRepository.progressEffect
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressEffect.SEGMENTS)

    fun setProgressEffect(effect: ProgressEffect) {
        viewModelScope.launch { settingsRepository.setProgressEffect(effect) }
    }

    private val _activeLyrics = MutableStateFlow<ParsedLyrics?>(null)
    val activeLyrics: StateFlow<ParsedLyrics?> = _activeLyrics.asStateFlow()

    val canUploadLyrics: StateFlow<Boolean> = jellyfinLyricsRepository.canUpload
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val wantsTranslation = MutableStateFlow(false)
    private val _translation = MutableStateFlow<LyricsTranslation>(LyricsTranslation.Off)

    /** To Spanish. It stays on for the following songs until it is turned off. */
    val translation: StateFlow<LyricsTranslation> = _translation.asStateFlow()

    fun toggleTranslation() {
        // After a failure, the button tries again
        if (_translation.value == LyricsTranslation.Failed) wantsTranslation.value = false
        wantsTranslation.value = !wantsTranslation.value
    }

    private suspend fun translate(lyrics: ParsedLyrics) {
        val lines = lyrics.lines.map { it.text.trim() }
        _translation.value = LyricsTranslation.Working()
        // Short or unusual lyrics may not be recognized: then they are taken as English
        when (translator.languageOf(lines.joinToString("\n"))) {
            "en", null -> Unit
            "es" -> return _translation.update { LyricsTranslation.AlreadySpanish }
            else -> return _translation.update { LyricsTranslation.NotEnglish }
        }
        _translation.value = try {
            val translated = translator.translate(lines, from = "en", to = "es") {
                _translation.value = LyricsTranslation.Working(isDownloading = true)
            }
            LyricsTranslation.Ready(lyrics, translated)
        } catch (_: TranslationException) {
            LyricsTranslation.Failed
        }
    }

    private val _serverLyrics = MutableStateFlow(ServerLyricsState.NOT_NEEDED)
    val serverLyrics: StateFlow<ServerLyricsState> = _serverLyrics.asStateFlow()

    /** The same song on this phone, for one that comes from Jellyfin, or in Jellyfin for one of this phone. */
    private val links = jellyfinCatalog.links
    private var lyricsJob: Job? = null
    private var finderJob: Job? = null

    private val _lyricsFinder = MutableStateFlow<LyricsFinderState?>(null)
    val lyricsFinder: StateFlow<LyricsFinderState?> = _lyricsFinder.asStateFlow()

    private val _pendingOffsetSaveContent = MutableStateFlow<String?>(null)
    val pendingOffsetSaveContent: StateFlow<String?> = _pendingOffsetSaveContent.asStateFlow()

    private val _offsetSaveMessage = MutableStateFlow<String?>(null)
    val offsetSaveMessage: StateFlow<String?> = _offsetSaveMessage.asStateFlow()

    init {
        viewModelScope.launch {
            combine(_activeLyrics, wantsTranslation, ::Pair).collectLatest { (lyrics, isWanted) ->
                if (lyrics == null || !isWanted) _translation.value = LyricsTranslation.Off else translate(lyrics)
            }
        }
        viewModelScope.launch {
            var shownId: Long? = null
            combine(playerController.state.map { it.currentTrack?.id }, links) { id, links ->
                Triple(id, links.localIds[id], links.copies[id])
            }.distinctUntilChanged().collect { (trackId) ->
                // Those of the previous song would stay while the server answers
                if (trackId != shownId) {
                    _offsetSaveMessage.value = null
                    _activeLyrics.value = null
                    closeLyricsFinder()
                }
                shownId = trackId
                if (trackId != null) loadLyrics(trackId)
            }
        }
    }

    fun reloadCurrentLyrics() {
        val id = playerController.state.value.currentTrack?.id ?: return
        loadLyrics(id)
    }

    fun requestSaveOffsetLyrics(content: String) {
        _pendingOffsetSaveContent.value = content
    }

    fun cancelSaveOffsetLyrics() {
        _pendingOffsetSaveContent.value = null
    }

    fun confirmSaveOffsetLyrics(target: LyricsSaveTarget) {
        val track = playerController.state.value.currentTrack ?: return
        val content = _pendingOffsetSaveContent.value ?: return
        _pendingOffsetSaveContent.value = null
        viewModelScope.launch {
            when (val res = lyricsRepository.saveLyrics(track, content, target)) {
                is LyricsSaveResult.Success -> {
                    _offsetSaveMessage.value = strings.get(R.string.offset_saved)
                    loadLyrics(track.id)
                }
                is LyricsSaveResult.NeedsSafPermission -> {
                    _offsetSaveMessage.value = strings.get(R.string.saf_missing_for_folder, res.folderPath)
                }
                is LyricsSaveResult.Error -> {
                    _offsetSaveMessage.value = res.message
                }
            }
        }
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

    /** Looks for lyrics to give to a song of Jellyfin that has none, without leaving the player. */
    fun findLyrics() {
        val track = playerController.state.value.currentTrack ?: return
        finderJob?.cancel()
        _lyricsFinder.value = LyricsFinderState()
        finderJob = viewModelScope.launch {
            val found = lyricsRepository.searchCandidates(track.title, track.artist, track.album, track.durationMs)
                .filter { it.bestContent.isNotBlank() }
            // The one that would be chosen without asking, if there is any, goes first
            val best = AlbumLyricsSelector.select(
                MetalQueryNormalizer.normalize(track.title, track.artist, track.album, track.durationMs), found, syncedOnly = false
            )?.candidate
            _lyricsFinder.value = LyricsFinderState(isSearching = false, candidates = listOfNotNull(best) + (found - setOfNotNull(best)))
        }
    }

    fun showFoundLyrics(index: Int) = _lyricsFinder.update { state ->
        state?.copy(index = index.coerceIn(0, state.candidates.lastIndex.coerceAtLeast(0)), error = null)
    }

    fun closeLyricsFinder() {
        finderJob?.cancel()
        _lyricsFinder.value = null
    }

    fun uploadFoundLyrics() {
        val track = playerController.state.value.currentTrack ?: return
        val state = _lyricsFinder.value ?: return
        val candidate = state.shown ?: return
        if (state.isUploading) return
        _lyricsFinder.value = state.copy(isUploading = true, error = null)
        // Not the job of the search: what is on its way is finished even if the song changes
        viewModelScope.launch {
            val lyrics = LrcParser.parse(candidate.bestContent, LyricsSourceType.JELLYFIN)
            var isUploaded = false
            val error = try {
                isUploaded = jellyfinLyricsRepository.uploadNew(track.id, lyrics)
                null
            } catch (e: JellyfinException) {
                describeUploadFailure(e, strings)
            } catch (_: JellyfinLyricsLostException) {
                strings.get(R.string.lyrics_upload_lost)
            }
            if (playerController.state.value.currentTrack?.id != track.id) return@launch
            if (error != null) {
                _lyricsFinder.update { it?.copy(isUploading = false, error = error) }
                return@launch
            }
            closeLyricsFinder()
            if (isUploaded) {
                lyricsJob?.cancel()
                _activeLyrics.value = lyrics
                _serverLyrics.value = ServerLyricsState.NOT_NEEDED
            } else {
                // Someone put others there meanwhile
                loadLyrics(track.id)
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(track.id, track.isFavorite)
        }
    }
}
