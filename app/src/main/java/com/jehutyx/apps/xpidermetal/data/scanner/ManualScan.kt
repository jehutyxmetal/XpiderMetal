package com.jehutyx.apps.xpidermetal.data.scanner

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** The scan that the user asks for, which leaves nothing out. */
class ManualScan @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    /** Goes on if the caller leaves. @return how it went, to be shown, or null if it was stopped. */
    suspend fun run(): String? =
        queue.await(queue.start(TaskKind.SCAN, strings.get(R.string.scan_library), key = "library") { scan() })?.detail

    private suspend fun scan(): String = try {
        val result = libraryRepository.scanLibrary(isThorough = true)
        if (result.totalTracks == 0 && libraryRepository.allTracks.first().isNotEmpty()) {
            throw TaskFailure(strings.get(R.string.scan_found_nothing))
        } else {
            strings.get(R.string.scan_result, strings.plural(R.plurals.songs, result.totalTracks), result.withLrcFiles, result.durationMs)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TaskFailure) {
        throw e
    } catch (e: Exception) {
        throw TaskFailure(strings.get(R.string.scan_error, e.localizedMessage.orEmpty()))
    }
}
