package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.atLeast
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsSaveResult
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import javax.inject.Inject

data class LyricsSavingState(
    val isWorking: Boolean = false,
    /** The folder that Android doesn't let the app write to yet. */
    val folderNeeded: String? = null
)

/** Saves lyrics where the settings say, without asking anything but the permission for the folder. */
class LyricsSaver @Inject constructor(
    private val lyricsRepository: LyricsRepository,
    private val libraryRepository: LibraryRepository
) {
    private val _state = MutableStateFlow(LyricsSavingState())
    val state: StateFlow<LyricsSavingState> = _state.asStateFlow()

    /** Null once they are saved, or why not. Without a permission it waits for it, until it is cancelled. */
    suspend fun save(track: Track, content: String): String? {
        try {
            while (true) {
                _state.value = LyricsSavingState(isWorking = true)
                when (val result = atLeast(WORK_DIALOG_MS) { lyricsRepository.saveLyrics(track, content) }) {
                    is LyricsSaveResult.Success -> return null
                    is LyricsSaveResult.Error -> return result.message
                    is LyricsSaveResult.NeedsSafPermission -> {
                        _state.value = LyricsSavingState(folderNeeded = result.folderPath)
                        libraryRepository.safFolders.drop(1).first()
                    }
                }
            }
        } finally {
            _state.value = LyricsSavingState()
        }
    }
}

@Composable
internal fun LyricsSavingDialogs(state: LyricsSavingState, songTitle: String, onAllowFolder: () -> Unit, onCancel: () -> Unit) {
    if (state.isWorking) SavingLyricsDialog(songTitle)
    state.folderNeeded?.let { folder ->
        AlertDialog(
            onDismissRequest = onCancel,
            title = { Text(stringResource(R.string.lyrics_folder_title)) },
            text = { Text(stringResource(R.string.lyrics_folder_desc, folder)) },
            confirmButton = { Button(onClick = onAllowFolder) { Text(stringResource(R.string.lyrics_folder_choose).uppercase()) } },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel).uppercase()) } }
        )
    }
}
