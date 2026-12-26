package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.Track
import kotlin.math.ln

/** What the Very Important Songs measure of who chose them, each one from 0 to 1. */
enum class VisTrait {
    /** How strong the feelings are that are looked for. */
    INTENSITY,

    /** How much is looked for inside. */
    INTROSPECTION,

    /** Big stories, other worlds. */
    IMAGINATION,

    /** How many different kinds of music there are. */
    CURIOSITY,

    /** How much of it is always of the same bands. */
    LOYALTY,

    /** How much of it is from years ago, or from when the user was young. */
    NOSTALGIA
}

/**
 * A portrait made in the phone from the genres, the sound and the years of the songs, and from what the user wrote about them. It is a game and not a diagnosis,
 * and the app says so.
 */
data class VisProfile(
    val songs: Int,
    /** What the most of the songs have, which gives the profile its name. */
    val mood: Mood,
    /** The one that goes with it, if there is enough of it. */
    val second: Mood?,
    val traits: Map<VisTrait, Float>,
    val topGenre: String?,
    /** The band with more than one song. */
    val topArtist: String?,
    /** The decade of most of the songs, such as 1990. */
    val decade: Int?,
    /** Whether those years are the ones of the youth of the user. Null without a birthday. */
    val isOfYouth: Boolean?,
    /** How many of the songs have a comment. */
    val commented: Int = 0,
    /** What the comments are about the most. */
    val themes: List<VisTheme> = emptyList()
) {
    val strongestTraits: List<VisTrait> get() = traits.entries.sortedByDescending { it.value }.take(2).map { it.key }

    /** From 0 to 1: how much there is to go by. */
    val certainty: Float get() = (songs / SONGS_TO_BE_SURE.toFloat()).coerceAtMost(1f)

    companion object {
        const val MIN_SONGS = 3
        const val SONGS_TO_BE_SURE = 25

        /** The years in which the music that is heard stays for life. */
        private val YOUTH = 12..22

        /** What the user says about a song tells more than its genre. */
        private const val COMMENT_WEIGHT = 1.5f

        /**
         * Null with too few songs, or if nothing is known about them.
         * @param comments by the id of the song. Those of other songs don't count
         */
        fun of(
            songs: List<Track>,
            features: Map<Long, SongFeatures>,
            birthYear: Int?,
            thisYear: Int,
            comments: Map<Long, String> = emptyMap()
        ): VisProfile? {
            if (songs.size < MIN_SONGS) return null
            // Unlike what was heard lately, all of them count the same
            val written = VisComments.of(songs.mapNotNull { track -> comments[track.id]?.let { track.id to it } }.toMap())
            val moods = MoodProfile.blend(
                songs.mapNotNull { track ->
                    MoodProfile.blend(
                        listOfNotNull(
                            MoodAnalyzer.of(track, features[track.id])?.let { it to 1f },
                            written.moods[track.id]?.let { it to COMMENT_WEIGHT }
                        )
                    )?.let { it to 1f }
                }
            ) ?: return null
            fun shareOf(count: Int?) = (count ?: 0) / songs.size.toFloat()
            val ranked = Mood.entries.sortedByDescending { moods[it] }
            val genres = songs.map { it.genre.trim().lowercase() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
            val artists = songs.map { it.artist }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
            val years = songs.map { it.year }.filter { it in 1900..thisYear }
            val decade = years.groupingBy { it / 10 * 10 }.eachCount().maxByOrNull { it.value }?.key
            val ofYouth = birthYear?.let { born -> years.count { it - born in YOUTH } }
            val topGenre = genres.maxByOrNull { it.value }?.key
            val topArtist = artists.maxByOrNull { it.value }?.takeIf { it.value > 1 }

            return VisProfile(
                songs = songs.size,
                mood = ranked[0],
                second = ranked[1].takeIf { moods[it] >= moods[ranked[0]] * 0.4f },
                traits = mapOf(
                    VisTrait.INTENSITY to scaled(moods[Mood.RAGE] + moods[Mood.ENERGY] + moods[Mood.PARTY] * 0.5f),
                    VisTrait.INTROSPECTION to scaled(
                        // Writing about them is already looking inside
                        moods[Mood.MELANCHOLY] + moods[Mood.CALM] + moods[Mood.DARK] + 0.2f * shareOf(written.count)
                    ),
                    VisTrait.IMAGINATION to scaled(moods[Mood.EPIC] * 1.5f + moods[Mood.DARK] * 0.5f),
                    VisTrait.CURIOSITY to variety(genres.values),
                    VisTrait.LOYALTY to if (artists.isEmpty()) 0f else 1f - variety(artists.values),
                    VisTrait.NOSTALGIA to (
                        when {
                            years.isEmpty() -> 0f
                            ofYouth != null -> maxOf(ofYouth / years.size.toFloat(), age(years, thisYear))
                            else -> age(years, thisYear)
                        } + 0.5f * shareOf(written.themes[VisTheme.MEMORIES])
                        ).coerceAtMost(1f)
                ),
                topGenre = topGenre?.let { name -> songs.first { it.genre.trim().equals(name, ignoreCase = true) }.genre.trim() },
                topArtist = topArtist?.key,
                decade = decade,
                isOfYouth = ofYouth?.let { years.isNotEmpty() && it * 2 >= years.size },
                commented = written.count,
                themes = written.topThemes
            )
        }

        private fun scaled(share: Float) = (share * 1.25f).coerceIn(0f, 1f)

        /** Forty years or more is all of it. */
        private fun age(years: List<Int>, thisYear: Int) = ((thisYear - years.average()) / 40.0).coerceIn(0.0, 1.0).toFloat()

        /** 0 when all are the same one, and 1 when each one is another. */
        private fun variety(counts: Collection<Int>): Float {
            val total = counts.sum()
            if (total <= 1) return 0f
            val entropy = -counts.sumOf { count -> (count / total.toDouble()).let { it * ln(it) } }
            return (entropy / ln(total.toDouble())).toFloat().coerceIn(0f, 1f)
        }
    }
}
