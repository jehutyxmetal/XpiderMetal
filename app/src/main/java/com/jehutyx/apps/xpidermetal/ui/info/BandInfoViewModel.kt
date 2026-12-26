package com.jehutyx.apps.xpidermetal.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.MetalGenre
import com.jehutyx.apps.xpidermetal.core.util.SimilarArtist
import com.jehutyx.apps.xpidermetal.core.util.SimilarArtists
import com.jehutyx.apps.xpidermetal.data.band.AudioDbArtist
import com.jehutyx.apps.xpidermetal.data.band.AudioDbBandSource
import com.jehutyx.apps.xpidermetal.data.band.BandLookup
import com.jehutyx.apps.xpidermetal.data.band.BandMatch
import com.jehutyx.apps.xpidermetal.data.band.BandOption
import com.jehutyx.apps.xpidermetal.data.band.BandSource
import com.jehutyx.apps.xpidermetal.data.band.BandcampBand
import com.jehutyx.apps.xpidermetal.data.band.BandcampBandSource
import com.jehutyx.apps.xpidermetal.data.band.BandcampLinks
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.band.BandMediaSource
import com.jehutyx.apps.xpidermetal.data.band.BandPhoto
import com.jehutyx.apps.xpidermetal.data.band.BandVideo
import com.jehutyx.apps.xpidermetal.data.band.MetalArchivesBand
import com.jehutyx.apps.xpidermetal.data.band.MetalArchivesBandSource
import com.jehutyx.apps.xpidermetal.data.band.WikipediaArticle
import com.jehutyx.apps.xpidermetal.data.band.WikipediaBandSource
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.translate.TextTranslator
import com.jehutyx.apps.xpidermetal.data.translate.TranslationException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface TextTranslation {
    data class Working(val isDownloading: Boolean = false) : TextTranslation
    data class Ready(val text: String) : TextTranslation
    data object Failed : TextTranslation
}

/** A null lookup is still loading, and so is a null list. */
data class BandInfoUiState(
    val artist: String = "",
    val wikipedia: BandLookup<WikipediaArticle>? = null,
    val audioDb: BandLookup<AudioDbArtist>? = null,
    val metalArchives: BandLookup<MetalArchivesBand>? = null,
    val bandcamp: BandLookup<BandcampBand>? = null,
    /** All those with the same name in each source, also when none was taken as right. */
    val options: Map<BandSource, List<BandOption>> = emptyMap(),
    /** The page that is shown of each source, or [BandOption.NONE] if the user said that it has none. */
    val chosen: Map<BandSource, String> = emptyMap(),
    /** The genre because of which [BandSource.METAL_ARCHIVES] was not asked. */
    val otherGenre: String? = null,
    val photos: List<BandPhoto>? = null,
    val videos: List<BandVideo>? = null,
    val similar: List<SimilarArtist>? = null,
    /** By the original text, for those that the user asked to translate. */
    val translations: Map<String, TextTranslation> = emptyMap()
) {
    fun lookupOf(source: BandSource): BandLookup<*>? = when (source) {
        BandSource.WIKIPEDIA -> wikipedia
        BandSource.AUDIO_DB -> audioDb
        BandSource.METAL_ARCHIVES -> metalArchives
        BandSource.BANDCAMP -> bandcamp
    }
}

@HiltViewModel
class BandInfoViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val libraryRepository: LibraryRepository,
    private val wikipediaSource: WikipediaBandSource,
    private val metalArchivesSource: MetalArchivesBandSource,
    private val audioDbSource: AudioDbBandSource,
    private val bandcampSource: BandcampBandSource,
    private val bandcampLinks: BandcampLinks,
    private val settingsRepository: AppSettingsRepository,
    private val mediaSource: BandMediaSource,
    private val translator: TextTranslator,
    private val strings: AppStrings
) : ViewModel() {

    private val _uiState = MutableStateFlow(BandInfoUiState())
    val uiState: StateFlow<BandInfoUiState> = _uiState.asStateFlow()

    private var track: Track? = null
    private val jobs = mutableMapOf<BandSource, Job>()

    init {
        viewModelScope.launch {
            val loaded = savedStateHandle.get<Long>("trackId")?.let { libraryRepository.getTrackById(it) }
            track = loaded
            _uiState.update { it.copy(artist = loaded?.artist.orEmpty()) }
            if (loaded == null || loaded.artist == strings.get(R.string.unknown_artist)) {
                _uiState.update {
                    it.copy(
                        wikipedia = BandLookup.NotFound,
                        audioDb = BandLookup.NotFound,
                        metalArchives = BandLookup.NotFound,
                        bandcamp = BandLookup.NotFound,
                        photos = emptyList(),
                        videos = emptyList(),
                        similar = emptyList()
                    )
                }
            } else {
                BandSource.entries.forEach { load(it) }
                launch { loadPhotos() }
                launch { loadVideos(loaded.artist) }
                launch { loadSimilar(loaded.artist) }
            }
        }
    }

    /**
     * Also to try again.
     * @param isForced whether the user wants it although the band doesn't seem to be of metal
     */
    fun load(source: BandSource, isForced: Boolean = false) {
        val track = track ?: return
        jobs[source]?.cancel()
        _uiState.update {
            when (source) {
                BandSource.WIKIPEDIA -> it.copy(wikipedia = null)
                BandSource.AUDIO_DB -> it.copy(audioDb = null)
                BandSource.METAL_ARCHIVES -> it.copy(metalArchives = null, otherGenre = null)
                BandSource.BANDCAMP -> it.copy(bandcamp = null)
            }
        }
        jobs[source] = viewModelScope.launch {
            val chosen = settingsRepository.bandChoices(track.artist).first()[source.name]
            if (source == BandSource.METAL_ARCHIVES && !isForced && chosen == null && !mayBeMetal(track)) {
                _uiState.update { it.copy(metalArchives = BandLookup.NotFound, otherGenre = track.genre) }
                return@launch
            }
            val language = strings.get(R.string.wikipedia_language)
            when (source) {
                BandSource.WIKIPEDIA -> findInWikipedia(track, language, chosen).let { match ->
                    show(source, match, chosen, match.lookup.found()?.pageUrl) { it.copy(wikipedia = match.lookup) }
                }
                BandSource.AUDIO_DB -> audioDbSource.find(track.artist, language, chosen).let { match ->
                    show(source, match, chosen, match.lookup.found()?.id) { it.copy(audioDb = match.lookup) }
                }
                BandSource.METAL_ARCHIVES -> metalArchivesSource.find(track.artist, track.album, track.genre, chosen).let { match ->
                    show(source, match, chosen, match.lookup.found()?.ref?.id?.toString()) { it.copy(metalArchives = match.lookup) }
                }
                BandSource.BANDCAMP -> bandcampSource.find(track.artist, track.album, track.genre, chosen).let { match ->
                    if (chosen == null) bandcampLinks.remember(track.artist, match.lookup)
                    show(source, match, chosen, match.lookup.found()?.ref?.pageUrl) { it.copy(bandcamp = match.lookup) }
                }
            }
        }
    }

    /** The other songs of the band count too: one with a wrong genre is not enough to leave it out. */
    private suspend fun mayBeMetal(track: Track): Boolean {
        if (MetalGenre.mayBeMetal(listOf(track.genre))) return true
        val genres = libraryRepository.getAllTracksOnce().filter { it.artist.equals(track.artist, ignoreCase = true) }
            .map { it.genre }.filter { it.isNotBlank() }
        return genres.isNotEmpty() && MetalGenre.mayBeMetal(genres)
    }

    private fun show(
        source: BandSource,
        match: BandMatch<*>,
        chosen: String?,
        shown: String?,
        change: (BandInfoUiState) -> BandInfoUiState
    ) = _uiState.update { state ->
        val page = shown ?: chosen ?: BandOption.NONE
        change(state).copy(options = state.options + (source to match.options), chosen = state.chosen + (source to page))
    }

    /** The user says which one of [BandInfoUiState.options] it is. It is kept for the next times. */
    fun choose(source: BandSource, page: String) {
        val artist = track?.artist ?: return
        if (_uiState.value.chosen[source] == page) return
        viewModelScope.launch {
            settingsRepository.setBandChoice(artist, source.name, page)
            load(source)
        }
    }

    private suspend fun findInWikipedia(track: Track, language: String, chosen: String?): BandMatch<WikipediaArticle> {
        // One that was chosen in the other language is only there
        val first = if (chosen?.startsWith("https://en.") == true) "en" else language
        val match = wikipediaSource.find(track.artist, track.album, first, chosen)
        // Smaller bands often only have an article in English
        val isMissing = match.lookup == BandLookup.NotFound && match.options.isEmpty() && first != "en"
        return if (isMissing) wikipediaSource.find(track.artist, track.album, "en", chosen) else match
    }

    /** Again whenever one of the pages that leads to them is found, for example after trying again. */
    private suspend fun loadPhotos() {
        uiState.map { Triple(it.wikipedia == null || it.audioDb == null, it.wikipedia.found()?.wikidataId, it.audioDb.found()?.photos.orEmpty()) }
            .distinctUntilChanged()
            .collectLatest { (isLoading, wikidataId, audioDbPhotos) ->
                if (isLoading) return@collectLatest
                val photos = audioDbPhotos + wikidataId?.let { mediaSource.photos(it) }.orEmpty()
                _uiState.update { it.copy(photos = photos) }
            }
    }

    private suspend fun loadVideos(artist: String) {
        // Their names are enough to show something meanwhile
        val listed = mediaSource.videos(artist)
        _uiState.update { it.copy(videos = listed) }
        uiState.mapNotNull { it.audioDb.found()?.id }.distinctUntilChanged().collectLatest { id ->
            val linked = audioDbSource.videos(id)
            _uiState.update { state -> state.copy(videos = (linked + listed).distinctBy { it.title.lowercase() }) }
        }
    }

    /** Those of the library, first the ones that others recommend for this band. */
    private suspend fun loadSimilar(artist: String) {
        val related = mediaSource.relatedArtists(artist)
        uiState.filter { it.metalArchives != null }.map { it.metalArchives.found()?.ref?.id }.distinctUntilChanged()
            .collectLatest { bandId ->
                val recommended = bandId?.let { metalArchivesSource.similarTo(it) }.orEmpty() + related
                val library = libraryRepository.getAllTracksOnce()
                val similar = withContext(Dispatchers.Default) { SimilarArtists.find(artist, library, recommended) }
                _uiState.update { it.copy(similar = similar) }
            }
    }

    /** Shows the original again if it was already translated. */
    fun toggleTranslation(text: String, language: String?) {
        if (_uiState.value.translations[text] is TextTranslation.Working) return
        if (_uiState.value.translations[text] is TextTranslation.Ready) {
            _uiState.update { it.copy(translations = it.translations - text) }
            return
        }
        fun show(translation: TextTranslation) = _uiState.update { it.copy(translations = it.translations + (text to translation)) }
        show(TextTranslation.Working())
        viewModelScope.launch {
            try {
                // The bands of Bandcamp write in any language
                val from = language ?: translator.languageOf(text) ?: "en"
                val translated = translator.translate(listOf(text), from, to = if (from == "es") "en" else "es") {
                    show(TextTranslation.Working(isDownloading = true))
                }
                show(TextTranslation.Ready(translated.single()))
            } catch (_: TranslationException) {
                show(TextTranslation.Failed)
            }
        }
    }

    private fun <T> BandLookup<T>?.found(): T? = (this as? BandLookup.Found)?.value
}
