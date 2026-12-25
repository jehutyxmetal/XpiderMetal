package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.Track
import java.time.YearMonth

/** What was heard in a month. */
data class MonthRecap(
    val month: YearMonth,
    val stats: ListeningStats,
    /** How much of each one there was, from 0 to 1, with the strongest first. Empty if it can't be known. */
    val moods: List<Pair<Mood, Float>>,
    /** With the sleep timer on and music playing. */
    val sleepMs: Long,
    val sleepTimes: Int
) {
    companion object {
        /** Each song weighs as much as the times that it was played. */
        fun moodsOf(plays: List<Pair<Track, Int>>, features: Map<Long, SongFeatures>): List<Pair<Mood, Float>> {
            val parts = plays.mapNotNull { (track, count) -> MoodAnalyzer.of(track, features[track.id])?.let { it to count.toFloat() } }
            val profile = MoodProfile.blend(parts) ?: return emptyList()
            return Mood.entries.map { it to profile[it] }.sortedByDescending { it.second }
        }
    }
}
