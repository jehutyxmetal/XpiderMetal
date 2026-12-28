package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.VisPlay
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.db.GameRecordDao
import com.jehutyx.apps.xpidermetal.data.db.VisCommentEntity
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
    gameRecordDao: GameRecordDao,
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

    /** What the user wrote about each song, also of those that are no longer Very Important. */
    val comments: Flow<Map<Long, String>> =
        visDao.observeComments().map { rows -> rows.associate { it.trackId to it.text } }.distinctUntilChanged()

    /** Null until there are enough songs. */
    val profile: Flow<VisProfile?> =
        combine(songs, songAnalysis.features, settingsRepository.birthday, comments) { songs, features, birthday, comments ->
            VisProfile.of(songs, features, birthday?.year, LocalDate.now().year, comments)
        }.flowOn(Dispatchers.Default)

    /** What the games add to the profile. Null before anything is played. */
    val play: Flow<VisPlay?> =
        combine(gameRecordDao.observeGames(), gameRecordDao.observePuzzles(), settingsRepository.puzzleAutoSolves, VisPlay::of)
            .distinctUntilChanged()

    suspend fun set(trackId: Long, isVis: Boolean) {
        if (isVis) visDao.add(listOf(VisSongEntity(trackId))) else visDao.remove(listOf(trackId))
    }

    /** Without words there is no comment. */
    suspend fun comment(trackId: Long, text: String) {
        val words = text.trim()
        if (words.isEmpty()) visDao.removeComment(trackId) else visDao.saveComments(listOf(VisCommentEntity(trackId, words)))
    }
}
