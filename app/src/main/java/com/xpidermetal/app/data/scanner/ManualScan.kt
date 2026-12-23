package com.xpidermetal.app.data.scanner

import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** The scan that the user asks for, which leaves nothing out. */
class ManualScan @Inject constructor(private val libraryRepository: LibraryRepository, private val strings: AppStrings) {
    /** @return how it went, to be shown. */
    suspend fun run(): String = try {
        val result = libraryRepository.scanLibrary(isThorough = true)
        if (result.totalTracks == 0 && libraryRepository.allTracks.first().isNotEmpty()) {
            strings.get(R.string.scan_found_nothing)
        } else {
            strings.get(R.string.scan_result, strings.plural(R.plurals.songs, result.totalTracks), result.withLrcFiles, result.durationMs)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        strings.get(R.string.scan_error, e.localizedMessage.orEmpty())
    }
}
