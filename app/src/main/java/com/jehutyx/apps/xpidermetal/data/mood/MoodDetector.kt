package com.jehutyx.apps.xpidermetal.data.mood

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.MoodSource
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.ai.MoodAiException
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.repository.MoodPlaylist
import com.jehutyx.apps.xpidermetal.data.repository.MoodRepository
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class MoodDetection(
    val isWorking: Boolean = false,
    /** Of the last songs, how many are already measured. */
    val done: Int = 0,
    /** 0 while it is not known. */
    val total: Int = 0,
    val playlist: MoodPlaylist? = null,
    val error: String? = null,
    /** The name with which it was saved. */
    val savedAs: String? = null
)

/** Finds the mood of the user, also while another screen or another app is in front. [MoodDetectionService] keeps the app alive meanwhile. */
@Singleton
class MoodDetector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val moodRepository: MoodRepository,
    private val libraryRepository: LibraryRepository,
    private val strings: AppStrings
) {
    /** The main thread, so that nothing here happens at the same time as something else. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var isScreenShown = false

    private val _state = MutableStateFlow(MoodDetection())
    val state: StateFlow<MoodDetection> = _state.asStateFlow()

    private val _needsScreen = MutableStateFlow(false)

    /** Whether there is an answer that the user, who left the screen, has not seen. */
    val needsScreen: StateFlow<Boolean> = _needsScreen.asStateFlow()

    /** Of the last one that was started. */
    @Volatile var runId = 0L
        private set

    fun start(source: MoodSource, locale: Locale) {
        if (_state.value.isWorking) return
        clear()
        runId = TaskIds.next()
        _state.value = MoodDetection(isWorking = true)
        ContextCompat.startForegroundService(context, Intent(context, MoodDetectionService::class.java))
        job = scope.launch {
            val result = detect(source, locale)
            _needsScreen.value = !isScreenShown
            _state.value = result
        }
    }

    private suspend fun detect(source: MoodSource, locale: Locale): MoodDetection = try {
        val playlist = moodRepository.createPlaylist(source, locale) { done, total ->
            // From other threads and in whatever order they end: it only goes forward
            _state.update { if (it.isWorking && done > it.done) it.copy(done = done, total = total) else it }
        }
        when {
            playlist == null -> MoodDetection(
                error = strings.get(if (libraryRepository.getLastPlayed() == null) R.string.mood_no_history else R.string.mood_unknown)
            )
            playlist.tracks.isEmpty() -> MoodDetection(playlist = playlist, error = strings.get(R.string.mood_no_songs))
            else -> MoodDetection(playlist = playlist)
        }
    } catch (e: MoodAiException) {
        MoodDetection(error = e.message)
    }

    /** Also stops it. */
    fun clear() {
        job?.cancel()
        _needsScreen.value = false
        _state.value = MoodDetection()
    }

    fun setScreenShown(isShown: Boolean) {
        isScreenShown = isShown
        if (!isShown) return
        _needsScreen.value = false
        context.getSystemService(NotificationManager::class.java).cancel(MoodDetectionService.DONE_ID)
    }

    fun save(name: String) {
        val current = _state.value
        val playlist = current.playlist ?: return
        if (current.savedAs != null) return
        // At once, so that a double tap doesn't save it twice
        _state.value = current.copy(savedAs = name)
        scope.launch {
            val saved = libraryRepository.createPlaylist(name, playlist.tracks)
            if (_state.value.playlist === playlist) _state.value = _state.value.copy(savedAs = saved)
        }
    }
}
