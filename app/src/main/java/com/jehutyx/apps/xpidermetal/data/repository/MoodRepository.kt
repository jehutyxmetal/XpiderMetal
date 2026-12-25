package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsage
import com.jehutyx.apps.xpidermetal.core.model.MoodSource
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.MoodAnalyzer
import com.jehutyx.apps.xpidermetal.data.ai.MoodAiService
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class DetectedMood(val mood: Mood, val source: MoodSource)

/** A mood and the songs that go with it. */
data class MoodPlaylist(
    val detected: DetectedMood,
    val songsHeard: Int,
    val tracks: List<Track>,
    val reason: String? = null,
    val usage: GeminiUsage? = null
)

@Singleton
class MoodRepository @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val songAnalysis: SongAnalysisRepository,
    private val settingsRepository: AppSettingsRepository,
    private val ai: MoodAiService
) {
    /**
     * The mood of the user, or null while there is nothing to know it from. With AI it is the last one that it
     * answered: looking at it never sends anything.
     */
    val current: Flow<DetectedMood?> = combine(
        settingsRepository.moodSource.flatMapLatest { source ->
            if (source == null) flowOf(null to null) else settingsRepository.lastAiMood(source).map { source to it }
        },
        libraryRepository.recentHistory,
        songAnalysis.features
    ) { (source, aiMood), recent, features ->
        when {
            source == null || recent.isEmpty() -> null
            source.usesAi -> aiMood?.let { DetectedMood(it, source) }
            else -> MoodAnalyzer.ofRecent(recent, features)?.let { DetectedMood(it.strongest, source) }
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Null if the last songs say nothing. With AI it can fail with a [com.jehutyx.apps.xpidermetal.data.ai.MoodAiException]. */
    suspend fun createPlaylist(
        source: MoodSource,
        locale: Locale,
        /** How many of the last songs are measured, and of how many. */
        onProgress: (Int, Int) -> Unit
    ): MoodPlaylist? {
        val recent = libraryRepository.recentHistory.first().take(MoodAnalyzer.RECENT_SONGS)
        if (recent.isEmpty()) return null
        var reason: String? = null
        var usage: GeminiUsage? = null
        var measured = emptyMap<Long, SongFeatures>()
        val mood = if (source.usesAi) {
            val answer = ai.moodOf(source, recent, locale)
            settingsRepository.setLastAiMood(source, answer.mood)
            reason = answer.reason
            usage = answer.usage
            answer.mood
        } else {
            measured = songAnalysis.quickFeaturesOf(recent, onProgress)
            // Only now: otherwise both would work at the same time
            settingsRepository.setAnalyzesLibrary(true)
            MoodAnalyzer.ofRecent(recent, measured)?.strongest ?: return null
        }
        return withContext(Dispatchers.Default) {
            val tracks = MoodAnalyzer.playlist(mood, libraryRepository.getAllTracksOnce(), recent, songAnalysis.features.first() + measured)
            MoodPlaylist(DetectedMood(mood, source), recent.size, tracks, reason, usage)
        }
    }
}
