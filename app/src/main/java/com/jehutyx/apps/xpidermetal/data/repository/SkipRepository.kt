package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.SongSkipDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * @property streak how many of them in a row, without hearing it in between
 * @property isKept whether the user already decided that it stays
 */
data class SkippedSong(val track: Track, val count: Int, val streak: Int, val isKept: Boolean)

/** How many times each song was skipped at its beginning, and what the user decided about it. */
@Singleton
class SkipRepository @Inject constructor(
    private val dao: SongSkipDao,
    libraryRepository: LibraryRepository,
    settingsRepository: AppSettingsRepository
) {

    /** Only those that were skipped enough times in a row, or are already kept. The most skipped ones go first. */
    val songs: Flow<List<SkippedSong>> = combine(
        dao.observeAll(), libraryRepository.allTracks, settingsRepository.skipLimit
    ) { rows, known, limit ->
        val byId = known.associateBy { it.id }
        rows.filter { it.isKept || it.streak >= limit }
            .mapNotNull { row -> byId[row.trackId]?.let { SkippedSong(it, row.skipCount, row.streak, row.isKept) } }
    }.flowOn(Dispatchers.Default)

    suspend fun count(trackId: Long) = dao.count(trackId, System.currentTimeMillis())

    /** It was listened to: the skips in a row begin again. The total stays. */
    suspend fun onHeard(trackId: Long) = dao.endStreak(trackId)

    suspend fun setKept(trackIds: Collection<Long>, isKept: Boolean) = trackIds.chunked(MAX_IDS).forEach { dao.setKept(it, isKept) }

    suspend fun forget(trackIds: Collection<Long>) = trackIds.chunked(MAX_IDS).forEach { dao.remove(it) }

    private companion object {
        /** SQLite doesn't take more than 999 in a single query. */
        const val MAX_IDS = 900
    }
}
