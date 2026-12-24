package com.xpidermetal.app.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.core.util.SimilarArtist
import com.xpidermetal.app.core.util.SimilarArtists
import com.xpidermetal.app.data.band.AudioDbArtist
import com.xpidermetal.app.data.band.AudioDbBandSource
import com.xpidermetal.app.data.band.BandLookup
import com.xpidermetal.app.data.band.BandMediaSource
import com.xpidermetal.app.data.band.BandPhoto
import com.xpidermetal.app.data.band.BandVideo
import com.xpidermetal.app.data.band.MetalArchivesBand
import com.xpidermetal.app.data.band.MetalArchivesBandSource
import com.xpidermetal.app.data.band.MetalArchivesRef
import com.xpidermetal.app.data.band.WikipediaArticle
import com.xpidermetal.app.data.band.WikipediaBandSource
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.translate.TextTranslator
import com.xpidermetal.app.data.translate.TranslationException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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
    val photos: List<BandPhoto>? = null,
    val videos: List<BandVideo>? = null,
    val similar: List<SimilarArtist>? = null,
    /** By the original text, for those that the user asked to translate. */
    val translations: Map<String, TextTranslation> = emptyMap()
)

@HiltViewModel
class BandInfoViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val libraryRepository: LibraryRepository,
    private val wikipediaSource: WikipediaBandSource,
    private val metalArchivesSource: MetalArchivesBandSource,
    private val audioDbSource: AudioDbBandSource,
    private val mediaSource: BandMediaSource,
    private val translator: TextTranslator,
    private val strings: AppStrings
) : ViewModel() {

    private val _uiState = MutableStateFlow(BandInfoUiState())
    val uiState: StateFlow<BandInfoUiState> = _uiState.asStateFlow()

    private var track: Track? = null
    private var metalArchivesJob: Job? = null
    private var chosenBand: Pair<MetalArchivesRef, List<MetalArchivesRef>>? = null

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
                        photos = emptyList(),
                        videos = emptyList(),
                        similar = emptyList()
                    )
                }
            } else {
                loadWikipedia()
                loadAudioDb()
                loadMetalArchives()
                launch { loadPhotos() }
                launch { loadVideos(loaded.artist) }
                launch { loadSimilar(loaded.artist) }
            }
        }
    }

    fun loadAudioDb() {
        val track = track ?: return
        _uiState.update { it.copy(audioDb = null) }
        viewModelScope.launch {
            val result = audioDbSource.find(track.artist, strings.get(R.string.wikipedia_language))
            _uiState.update { it.copy(audioDb = result) }
        }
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
    fun toggleTranslation(text: String, from: String) {
        if (_uiState.value.translations[text] is TextTranslation.Working) return
        if (_uiState.value.translations[text] is TextTranslation.Ready) {
            _uiState.update { it.copy(translations = it.translations - text) }
            return
        }
        fun show(translation: TextTranslation) = _uiState.update { it.copy(translations = it.translations + (text to translation)) }
        show(TextTranslation.Working())
        viewModelScope.launch {
            try {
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

    fun loadWikipedia() {
        val track = track ?: return
        _uiState.update { it.copy(wikipedia = null) }
        viewModelScope.launch {
            val language = strings.get(R.string.wikipedia_language)
            var result = wikipediaSource.find(track.artist, track.album, language)
            // Smaller bands often only have an article in English
            if (result == BandLookup.NotFound && language != "en") {
                result = wikipediaSource.find(track.artist, track.album, "en")
            }
            _uiState.update { it.copy(wikipedia = result) }
        }
    }

    fun loadMetalArchives() {
        val track = track ?: return
        loadMetalArchives {
            chosenBand?.let { (ref, others) -> metalArchivesSource.load(ref, others) }
                ?: metalArchivesSource.find(track.artist, track.album, track.genre)
        }
    }

    /** Shows another band with the same name. */
    fun selectBand(ref: MetalArchivesRef) {
        val current = (_uiState.value.metalArchives as? BandLookup.Found)?.value ?: return
        chosenBand = ref to (listOf(current.ref) + current.sameName - ref)
        loadMetalArchives()
    }

    private fun loadMetalArchives(lookup: suspend () -> BandLookup<MetalArchivesBand>) {
        metalArchivesJob?.cancel()
        _uiState.update { it.copy(metalArchives = null) }
        metalArchivesJob = viewModelScope.launch {
            val result = lookup()
            _uiState.update { it.copy(metalArchives = result) }
        }
    }
}
