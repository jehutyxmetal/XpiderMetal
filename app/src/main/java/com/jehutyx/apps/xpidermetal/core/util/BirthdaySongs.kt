package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import java.time.LocalDate
import kotlin.random.Random

/** The songs for the birthday of the user: what matters to them, the years they grew up in and something to dance to. */
object BirthdaySongs {
    const val SIZE = 25

    private val WORDS = listOf("birthday", "cumpleaños", "mañanitas", "celebra", "party", "fiesta")

    /** The years in which the music that is heard stays for life. */
    private val YOUTH = 12..22

    /** The same ones during the whole day. */
    fun pick(tracks: List<Track>, vis: Set<Long>, features: Map<Long, SongFeatures>, birthday: LocalDate, today: LocalDate): List<Track> {
        val random = Random(today.toEpochDay())
        return tracks
            .map { track -> track to score(track, vis, features, birthday) + random.nextFloat() }
            .sortedByDescending { it.second }
            .take(SIZE)
            .map { it.first }
            // Not all of the most important ones in a row
            .shuffled(random)
            // Those that talk about it open the party
            .sortedByDescending { isAboutIt(it) }
    }

    private fun score(track: Track, vis: Set<Long>, features: Map<Long, SongFeatures>, birthday: LocalDate): Float {
        val moods = MoodAnalyzer.of(track, features[track.id])
        val joy = if (moods == null) 0f else moods[Mood.PARTY] * 2f + moods[Mood.ENERGY] + moods[Mood.EPIC]
        return joy +
            (if (isAboutIt(track)) 6f else 0f) +
            (if (track.id in vis) 3f else 0f) +
            (if (track.isFavorite) 1.5f else 0f) +
            (if (track.year == birthday.year) 2f else 0f) +
            (if (track.year - birthday.year in YOUTH) 1f else 0f)
    }

    private fun isAboutIt(track: Track): Boolean = WORDS.any { track.title.contains(it, ignoreCase = true) }
}
