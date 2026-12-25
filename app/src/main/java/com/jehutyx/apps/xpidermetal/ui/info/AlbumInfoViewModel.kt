package com.jehutyx.apps.xpidermetal.ui.info

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.data.band.AlbumPage
import com.jehutyx.apps.xpidermetal.data.band.BandLookup
import com.jehutyx.apps.xpidermetal.data.band.MetalArchivesBandSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlbumInfoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val source: MetalArchivesBandSource
) : ViewModel() {

    val title: String = savedStateHandle["name"] ?: ""
    val pageUrl: String = savedStateHandle["url"] ?: ""

    /** Whose album it is, to leave it out of the other bands of its members. */
    val bandId: Long = savedStateHandle["bandId"] ?: 0L

    /** Null while it loads. */
    private val _album = MutableStateFlow<BandLookup<AlbumPage>?>(null)
    val album: StateFlow<BandLookup<AlbumPage>?> = _album.asStateFlow()

    init {
        load()
    }

    fun load() {
        _album.value = null
        viewModelScope.launch { _album.value = source.album(pageUrl) }
    }
}
