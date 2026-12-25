package com.jehutyx.apps.xpidermetal.ui.upload

import androidx.lifecycle.ViewModel
import com.jehutyx.apps.xpidermetal.data.upload.LyricsUploadManager
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SongUploadViewModel @Inject constructor(
    val manager: SongUploadManager,
    val lyrics: LyricsUploadManager
) : ViewModel()
