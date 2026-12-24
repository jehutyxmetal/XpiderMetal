package com.xpidermetal.app.ui.upload

import androidx.lifecycle.ViewModel
import com.xpidermetal.app.data.upload.LyricsUploadManager
import com.xpidermetal.app.data.upload.SongUploadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SongUploadViewModel @Inject constructor(
    val manager: SongUploadManager,
    val lyrics: LyricsUploadManager
) : ViewModel()
