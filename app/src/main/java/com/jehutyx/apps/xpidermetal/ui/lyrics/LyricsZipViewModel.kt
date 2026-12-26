package com.jehutyx.apps.xpidermetal.ui.lyrics

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LyricsZip
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

enum class LyricsZipUse { SAVE, SHARE }

data class LyricsZipUiState(
    /** Those that have lyrics on this phone. Null while they are read. */
    val songs: List<Track>? = null,
    val query: String = "",
    /** Only the synced ones, only the others, or null for all. */
    val isSynced: Boolean? = null,
    /** All are chosen until the user leaves some out. */
    val excluded: Set<Long> = emptySet(),
    /** How many songs are done while the file is made, or null. */
    val done: Int? = null,
    /** The file is made, and the screen has to ask where it goes. */
    val ready: Pair<File, LyricsZipUse>? = null,
    val message: String? = null
) {
    /** Also those that the filter hides. */
    val chosen: List<Track> = songs.orEmpty().filter { it.id !in excluded }

    val shown: List<Track> = songs.orEmpty().filter { song ->
        val words = query.trim()
        (isSynced == null || song.lyricsStatus.isSynced == isSynced) &&
            (words.isEmpty() || song.title.contains(words, true) || song.artist.contains(words, true) || song.album.contains(words, true))
    }
}

@HiltViewModel
class LyricsZipViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val strings: AppStrings
) : ViewModel() {

    private val own = MutableStateFlow(LyricsZipUiState())
    private var job: Job? = null

    private val songs = libraryRepository.allTracks.map { tracks ->
        tracks.filter { !it.isRemote && it.lyricsStatus.hasAnyLyrics }.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    }

    val state: StateFlow<LyricsZipUiState> = combine(songs, own) { songs, own -> own.copy(songs = songs) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsZipUiState())

    val query: StateFlow<String> = own.map { it.query }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    fun setQuery(query: String) = own.update { it.copy(query = query) }

    fun setFilter(isSynced: Boolean?) = own.update { it.copy(isSynced = isSynced) }

    fun toggle(id: Long) = own.update { it.copy(excluded = if (id in it.excluded) it.excluded - id else it.excluded + id) }

    /** Only those on the screen: with a filter, the others stay as they are. */
    fun toggleAll() {
        val ids = state.value.shown.map { it.id }.toSet()
        own.update { it.copy(excluded = if (ids.any(it.excluded::contains)) it.excluded - ids else it.excluded + ids) }
    }

    fun create(use: LyricsZipUse) {
        val tracks = state.value.chosen
        if (tracks.isEmpty() || job?.isActive == true) return
        own.update { it.copy(done = 0, message = null) }
        job = viewModelScope.launch {
            var file: File? = null
            var count = 0
            try {
                withContext(Dispatchers.IO) {
                    val target = newFile().also { file = it }
                    LyricsZip(target.outputStream().buffered()).use { zip ->
                        tracks.forEachIndexed { index, track ->
                            ensureActive()
                            // Null for a file that was deleted or changed since the library was read
                            lyricsRepository.loadLyricsForTrack(track)?.takeIf { it.lines.isNotEmpty() }?.let { zip.add(track, it) }
                            own.update { it.copy(done = index + 1) }
                        }
                        count = zip.count
                    }
                }
                val missing = tracks.size - count
                own.update {
                    it.copy(
                        done = null,
                        ready = file?.takeIf { count > 0 }?.to(use),
                        message = if (missing > 0) strings.get(R.string.lyrics_zip_missing, missing) else null
                    )
                }
            } catch (e: CancellationException) {
                file?.delete()
                own.update { it.copy(done = null) }
                throw e
            } catch (_: IOException) {
                file?.delete()
                own.update { it.copy(done = null, message = strings.get(R.string.lyrics_file_not_written)) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** The screen has asked where the file goes. */
    fun onAsked() = own.update { it.copy(ready = null) }

    fun save(file: File, to: Uri) {
        viewModelScope.launch {
            val isSaved = withContext(Dispatchers.IO) {
                try {
                    // Another file may be there, and longer
                    val output = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("No file")
                    output.use { out -> file.inputStream().use { it.copyTo(out) } }
                    true
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            own.update { it.copy(message = strings.get(if (isSaved) R.string.lyrics_zip_saved else R.string.lyrics_file_not_written)) }
        }
    }

    private fun newFile(): File {
        val folder = File(context.cacheDir, FOLDER)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder")
        // Another app may still be reading the last one
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        val name = "XpiderMetal-lyrics-${LocalDate.now()}"
        return generateSequence(1) { it + 1 }.map { File(folder, if (it == 1) "$name.zip" else "$name-$it.zip") }.first { !it.exists() }
    }

    private companion object {
        /** Under the folder that `share_paths` lets other apps read. */
        const val FOLDER = "shared/lyrics_zip"
        const val KEEP_MS = 24 * 60 * 60 * 1000L
    }
}
