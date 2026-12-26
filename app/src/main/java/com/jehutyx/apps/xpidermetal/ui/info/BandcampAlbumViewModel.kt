package com.jehutyx.apps.xpidermetal.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.data.band.BandLookup
import com.jehutyx.apps.xpidermetal.data.band.BandcampAlbum
import com.jehutyx.apps.xpidermetal.data.band.BandcampBandSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BandcampAlbumViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val source: BandcampBandSource
) : ViewModel() {

    val title: String = savedStateHandle["name"] ?: ""
    val pageUrl: String = savedStateHandle["url"] ?: ""

    /** Null while it loads. */
    private val _album = MutableStateFlow<BandLookup<BandcampAlbum>?>(null)
    val album: StateFlow<BandLookup<BandcampAlbum>?> = _album.asStateFlow()

    init {
        load()
    }

    fun load() {
        _album.value = null
        viewModelScope.launch { _album.value = source.album(pageUrl) }
    }
}
