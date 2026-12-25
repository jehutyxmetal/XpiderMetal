package com.jehutyx.apps.xpidermetal.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.band.BandLookup
import com.jehutyx.apps.xpidermetal.data.band.MemberBand
import com.jehutyx.apps.xpidermetal.data.band.MemberPage
import com.jehutyx.apps.xpidermetal.data.band.MetalArchivesBandSource
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class MemberInfoUiState(
    /** Null while they load. */
    val page: BandLookup<MemberPage>? = null,
    /** How the library writes the name of each band that it has. */
    val inLibrary: Map<String, String> = emptyMap()
)

@HiltViewModel
class MemberInfoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val source: MetalArchivesBandSource,
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    val name: String = savedStateHandle["name"] ?: ""
    val pageUrl: String = savedStateHandle["url"] ?: ""

    /** The one whose page led here, which is not another one. */
    private val bandId: Long? = savedStateHandle["bandId"]

    private val _uiState = MutableStateFlow(MemberInfoUiState())
    val uiState: StateFlow<MemberInfoUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.value = MemberInfoUiState()
        viewModelScope.launch {
            val found = source.member(pageUrl, except = bandId)
            val inLibrary = if (found is BandLookup.Found) findInLibrary(found.value.bands) else emptyMap()
            _uiState.value = MemberInfoUiState(found, inLibrary)
        }
    }

    private suspend fun findInLibrary(bands: List<MemberBand>): Map<String, String> {
        val tracks = libraryRepository.getAllTracksOnce()
        return withContext(Dispatchers.Default) {
            val artists = tracks.map { it.artist }.distinct()
            bands.map { it.name }.distinct().mapNotNull { name ->
                artists.find { MetalQueryNormalizer.isSameArtistName(it, name) }?.let { name to it }
            }.toMap()
        }
    }
}
