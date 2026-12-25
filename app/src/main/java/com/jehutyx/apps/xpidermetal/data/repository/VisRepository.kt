package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.db.VisDao
import com.jehutyx.apps.xpidermetal.data.db.VisSongEntity
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** The Very Important Songs, and what they tell about who chose them. Nothing of it leaves the phone. */
@Singleton
class VisRepository @Inject constructor(
    private val visDao: VisDao,
    libraryRepository: LibraryRepository,
    songAnalysis: SongAnalysisRepository,
    settingsRepository: AppSettingsRepository
) {
    val ids: Flow<Set<Long>> = visDao.observeAll().map { rows -> rows.mapTo(HashSet()) { it.trackId } as Set<Long> }.distinctUntilChanged()

    /** The last one that was added goes first. */
    val songs: Flow<List<Track>> = combine(visDao.observeAll(), libraryRepository.knownTracks) { rows, known ->
        val byId = known.associateBy { it.id }
        rows.mapNotNull { byId[it.trackId] }
    }.flowOn(Dispatchers.Default)

    /** Null until there are enough songs. */
    val profile: Flow<VisProfile?> = combine(songs, songAnalysis.features, settingsRepository.birthday) { songs, features, birthday ->
        VisProfile.of(songs, features, birthday?.year, LocalDate.now().year)
    }.flowOn(Dispatchers.Default)

    suspend fun set(trackId: Long, isVis: Boolean) {
        if (isVis) visDao.add(listOf(VisSongEntity(trackId))) else visDao.remove(listOf(trackId))
    }
}
