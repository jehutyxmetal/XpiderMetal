package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.core.model.SleepSession
import com.jehutyx.apps.xpidermetal.data.db.SleepDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SleepRepository @Inject constructor(private val dao: SleepDao, libraryRepository: LibraryRepository) {

    /** The most recent one first. */
    val sessions: Flow<List<SleepSession>> = combine(
        dao.observeSessions(),
        dao.observeSongs(),
        libraryRepository.knownTracks
    ) { sessions, songs, known ->
        val byId = known.associateBy { it.id }
        val bySession = songs.groupBy { it.sessionMs }
        sessions.map { row ->
            SleepSession(
                startedAtMs = row.startedAtMs,
                endedAtMs = row.endedAtMs,
                listenedMs = row.listenedMs,
                plannedMs = row.plannedMs,
                plannedTracks = row.plannedTracks,
                finishesSong = row.finishesSong,
                isComplete = row.isComplete,
                tracks = bySession[row.startedAtMs].orEmpty().sortedBy { it.position }.mapNotNull { byId[it.trackId] }
            )
        }
    }.flowOn(Dispatchers.Default)

    suspend fun clear() = dao.clear()
}
