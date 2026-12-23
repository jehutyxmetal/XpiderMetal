package com.xpidermetal.app.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.band.BandLookup
import com.xpidermetal.app.data.band.MetalArchivesBand
import com.xpidermetal.app.data.band.MetalArchivesBandSource
import com.xpidermetal.app.data.band.MetalArchivesRef
import com.xpidermetal.app.data.band.WikipediaArticle
import com.xpidermetal.app.data.band.WikipediaBandSource
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A null lookup is still loading. */
data class BandInfoUiState(
    val artist: String = "",
    val wikipedia: BandLookup<WikipediaArticle>? = null,
    val metalArchives: BandLookup<MetalArchivesBand>? = null
)

@HiltViewModel
class BandInfoViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val libraryRepository: LibraryRepository,
    private val wikipediaSource: WikipediaBandSource,
    private val metalArchivesSource: MetalArchivesBandSource,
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
                _uiState.update { it.copy(wikipedia = BandLookup.NotFound, metalArchives = BandLookup.NotFound) }
            } else {
                loadWikipedia()
                loadMetalArchives()
            }
        }
    }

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
