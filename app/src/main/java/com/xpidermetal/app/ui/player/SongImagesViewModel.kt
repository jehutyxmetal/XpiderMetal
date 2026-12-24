package com.xpidermetal.app.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.MoodSource
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.model.moodSource
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.ai.SongImageAiService
import com.xpidermetal.app.data.ai.SongImageException
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.scanner.SafFolderManager
import com.xpidermetal.app.data.tags.CoverImages
import com.xpidermetal.app.data.tags.ImageSaver
import com.xpidermetal.app.data.tags.SongPicture
import com.xpidermetal.app.data.tags.SongTagRepository
import com.xpidermetal.app.data.tags.TagSaveResult
import com.xpidermetal.app.ui.theme.AlbumArtPaletteExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject

/** The picture of a song, from the words that ask for it to what is done with it. */
sealed interface SongImageStep {
    val track: Track

    /** For the AI that the user prefers, or to go on with Gemini. */
    data class Prompt(override val track: Track, val prompt: String) : SongImageStep
    data class Asking(override val track: Track, val prompt: String) : SongImageStep
    data class Working(override val track: Track, val prompt: String) : SongImageStep
    data class Failed(override val track: Track, val prompt: String, val message: String) : SongImageStep
    class Ready(override val track: Track, val image: ByteArray) : SongImageStep
}

data class SongImagesUiState(
    /** Those inside the file of the song that is playing, the cover first. */
    val pictures: List<SongPicture> = emptyList(),
    val isGalleryOpen: Boolean = false,
    /** The songs that would get a new cover. */
    val albumSongs: Int = 0,
    val step: SongImageStep? = null,
    val isDownloaded: Boolean = false,
    val isAdded: Boolean = false,
    /** What is happening, which can't be interrupted. */
    val working: String? = null,
    val message: String? = null,
    val isError: Boolean = false
) {
    /** It costs money, so it isn't lost by accident. */
    val isUnsaved: Boolean get() = step is SongImageStep.Ready && !isDownloaded && !isAdded
}

@HiltViewModel
class SongImagesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val service: SongImageAiService,
    private val tagRepository: SongTagRepository,
    private val imageSaver: ImageSaver,
    private val libraryRepository: LibraryRepository,
    private val safFolderManager: SafFolderManager,
    private val catalog: JellyfinCatalogRepository,
    private val strings: AppStrings,
    settingsRepository: AppSettingsRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(SongImagesUiState())
    val uiState: StateFlow<SongImagesUiState> = _uiState.asStateFlow()

    val isGeminiActive: StateFlow<Boolean> = settingsRepository.aiSyncSettings
        .map { it.preferredEngine.moodSource == MoodSource.GEMINI }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var songJob: Job? = null
    private var imageJob: Job? = null

    /** The song on this phone, null for one that is only in the server. */
    private var song: Track? = null
    private var album: List<Track> = emptyList()
    private var followedId: Long? = null

    fun follow(trackId: Long) {
        songJob?.cancel()
        // The same one comes again when the screen turns, and it may also have been edited meanwhile
        if (trackId != followedId) {
            followedId = trackId
            song = null
            _uiState.update { it.copy(pictures = emptyList(), isGalleryOpen = false, albumSongs = 0) }
        }
        songJob = viewModelScope.launch {
            val local = localSong(trackId) ?: return@launch
            song = local
            loadPictures(local)
        }
    }

    private suspend fun localSong(trackId: Long): Track? =
        libraryRepository.getTrackById(catalog.links.value.localIds[trackId] ?: trackId)?.takeIf { !it.isRemote }

    private suspend fun loadPictures(track: Track) {
        val pictures = tagRepository.pictures(track)
        album = if (pictures.size > 1) libraryRepository.getLocalTracksOnce().filter { it.albumId == track.albumId } else emptyList()
        _uiState.update { it.copy(pictures = pictures, albumSongs = album.size) }
    }

    fun openGallery() = _uiState.update { it.copy(isGalleryOpen = true, message = null) }

    fun closeGallery() = _uiState.update { it.copy(isGalleryOpen = false, message = null) }

    fun useAsAlbumCover(picture: SongPicture) {
        val track = song ?: return
        val tracks = album.ifEmpty { listOf(track) }
        edit(track) {
            val result = tagRepository.setFrontCover(tracks, picture) { done ->
                _uiState.update { it.copy(working = strings.get(R.string.cover_saving, done + 1, tracks.size)) }
            }
            result to strings.plural(R.plurals.cover_saved, result.saved)
        }
    }

    fun writePrompt(track: Track, lyrics: String) {
        imageJob?.cancel()
        imageJob = viewModelScope.launch {
            // A cover of the server may take long, or never come
            val colors = withTimeoutOrNull(COVER_WAIT_MS) { AlbumArtPaletteExtractor.mainColors(context, track.albumArtUri) }.orEmpty()
            val step = SongImageStep.Prompt(track, SongImageAiService.prompt(track, lyrics, colors))
            _uiState.update { it.copy(step = step, message = null, isDownloaded = false, isAdded = false) }
        }
    }

    /** It costs money, so it asks first. */
    fun askToCreate() {
        val step = _uiState.value.step as? SongImageStep.Prompt ?: return
        _uiState.update { it.copy(step = SongImageStep.Asking(step.track, step.prompt)) }
    }

    fun create() {
        val (track, prompt) = when (val step = _uiState.value.step) {
            is SongImageStep.Asking -> step.track to step.prompt
            is SongImageStep.Failed -> step.track to step.prompt
            else -> return
        }
        _uiState.update { it.copy(step = SongImageStep.Working(track, prompt)) }
        imageJob = viewModelScope.launch {
            val step = try {
                SongImageStep.Ready(track, service.imageOf(prompt))
            } catch (e: SongImageException) {
                SongImageStep.Failed(track, prompt, e.message.orEmpty())
            }
            _uiState.update { it.copy(step = step) }
        }
    }

    fun closeImage() {
        imageJob?.cancel()
        _uiState.update { it.copy(step = null, message = null) }
    }

    fun download() {
        val step = _uiState.value.step as? SongImageStep.Ready ?: return
        if (_uiState.value.working != null) return
        viewModelScope.launch {
            try {
                val folder = imageSaver.save(step.image, "${step.track.artist} - ${step.track.title}")
                _uiState.update { it.copy(isDownloaded = true, isError = false, message = strings.get(R.string.song_image_downloaded, folder)) }
            } catch (_: IOException) {
                _uiState.update { it.copy(isError = true, message = strings.get(R.string.download_not_saved)) }
            }
        }
    }

    /** To the song that it was made for, whatever plays now. */
    fun addToSong() {
        val step = _uiState.value.step as? SongImageStep.Ready ?: return
        if (_uiState.value.working != null) return
        viewModelScope.launch {
            val track = localSong(step.track.id)
            val image = withContext(Dispatchers.Default) { CoverImages.prepare(step.image) }
            if (track == null || image == null) {
                val message = if (track == null) R.string.song_image_not_local else R.string.cover_failed
                _uiState.update { it.copy(isError = true, message = strings.get(message)) }
                return@launch
            }
            edit(track) {
                _uiState.update { it.copy(working = strings.get(R.string.song_image_adding)) }
                val result = tagRepository.addPicture(track, image)
                if (result.saved > 0) _uiState.update { it.copy(isAdded = true) }
                result to strings.get(R.string.song_image_added)
            }
        }
    }

    private fun edit(track: Track, change: suspend () -> Pair<TagSaveResult, String>) {
        if (_uiState.value.working != null) return
        _uiState.update { it.copy(working = strings.get(R.string.song_image_adding), message = null) }
        viewModelScope.launch {
            val isAllowed = safFolderManager.hasWriteAccessForFolder(track.folderPath, safFolderManager.getSafFoldersOnce())
            val (result, success) = if (isAllowed) change() else {
                TagSaveResult(0, listOf(strings.get(R.string.saf_missing_for_folder, track.folderPath))) to ""
            }
            song?.let { loadPictures(it) }
            _uiState.update {
                it.copy(
                    working = null,
                    isError = result.errors.isNotEmpty(),
                    message = if (result.errors.isEmpty()) success else result.errors.joinToString("\n")
                )
            }
        }
    }

    private companion object {
        const val COVER_WAIT_MS = 1_500L
    }
}
