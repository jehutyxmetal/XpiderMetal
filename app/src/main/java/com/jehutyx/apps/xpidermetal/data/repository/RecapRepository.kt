package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.core.util.MonthRecap
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.db.MonthlyPlaysEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepDao
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** The summary of each month. */
@Singleton
class RecapRepository @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val songAnalysis: SongAnalysisRepository,
    private val sleepDao: SleepDao
) {
    /** Those with something to tell, from the oldest one. */
    val months: Flow<List<YearMonth>> = combine(libraryRepository.playedMonths, sleepDao.observeSessions()) { played, sessions ->
        val slept = sessions.filter { it.listenedMs > 0L }.map { MonthlyPlaysEntity.monthOf(it.startedAtMs) }
        (played + slept).distinct().mapNotNull { runCatching { YearMonth.parse(it) }.getOrNull() }.sorted()
    }

    /** The month that has just ended, until the user closes its notice. Null if there is nothing to tell. */
    val toAnnounce: Flow<YearMonth?> = combine(months, settingsRepository.closedRecap) { months, closed ->
        YearMonth.now().minusMonths(1).takeIf { it in months && it.toString() != closed }
    }

    suspend fun close(month: YearMonth) = settingsRepository.setClosedRecap(month.toString())

    fun recapOf(month: YearMonth): Flow<MonthRecap> = combine(
        libraryRepository.statsOfMonth(month.toString()),
        libraryRepository.playsOfMonth(month.toString()),
        songAnalysis.features,
        sleepDao.observeSessions()
    ) { stats, plays, features, sessions ->
        val sleep = sessions.filter { it.listenedMs > 0L && MonthlyPlaysEntity.monthOf(it.startedAtMs) == month.toString() }
        MonthRecap(month, stats, MonthRecap.moodsOf(plays, features), sleep.sumOf { it.listenedMs }, sleep.size)
    }.flowOn(Dispatchers.Default)
}
