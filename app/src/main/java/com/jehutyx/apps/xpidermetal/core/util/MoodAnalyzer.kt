package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.Track
import kotlin.math.abs
import kotlin.random.Random

enum class Mood { RAGE, EPIC, ENERGY, DARK, MELANCHOLY, CALM, PARTY }

/** How much of each [Mood] there is in something. They add up to 1. */
class MoodProfile private constructor(private val weights: FloatArray) {
    operator fun get(mood: Mood): Float = weights[mood.ordinal]

    val strongest: Mood get() = Mood.entries.maxBy { this[it] }

    fun likeness(other: MoodProfile): Float {
        val product = weights.indices.sumOf { (weights[it] * other.weights[it]).toDouble() }
        val sizes = Math.sqrt(weights.sumOf { (it * it).toDouble() } * other.weights.sumOf { (it * it).toDouble() })
        return if (sizes == 0.0) 0f else (product / sizes).toFloat()
    }

    companion object {
        /** Null if there is nothing in it. */
        fun of(weights: Map<Mood, Float>): MoodProfile? {
            val sum = weights.values.sum()
            if (sum <= 0f) return null
            return MoodProfile(FloatArray(Mood.entries.size) { (weights[Mood.entries[it]] ?: 0f) / sum })
        }

        fun blend(parts: List<Pair<MoodProfile, Float>>): MoodProfile? =
            of(Mood.entries.associateWith { mood -> parts.sumOf { (profile, weight) -> (profile[mood] * weight).toDouble() }.toFloat() })
    }
}

/** Tells the mood of the songs that were heard, and finds more songs with it. */
object MoodAnalyzer {
    /** How many of the last songs count. */
    const val RECENT_SONGS = 30
    const val PLAYLIST_SONGS = 30
    private const val SONGS_PER_ARTIST = 4

    private class Rule(val words: List<String>, vararg weights: Pair<Mood, Float>) {
        val profile = MoodProfile.of(weights.toMap())!!
    }

    private val rules = listOf(
        Rule(listOf("black"), Mood.DARK to .6f, Mood.RAGE to .4f),
        Rule(listOf("death", "grind", "brutal", "slam", "deathcore"), Mood.RAGE to .8f, Mood.DARK to .2f),
        Rule(listOf("thrash", "speed", "hardcore", "punk", "crossover"), Mood.RAGE to .55f, Mood.ENERGY to .45f),
        Rule(listOf("metalcore", "djent", "groove", "nu metal", "industrial"), Mood.RAGE to .5f, Mood.ENERGY to .5f),
        Rule(listOf("doom", "funeral", "sludge", "gothic", "goth", "depressive", "dsbm"), Mood.MELANCHOLY to .6f, Mood.DARK to .4f),
        Rule(listOf("power", "symphonic", "viking", "epic", "folk", "pagan", "celtic"), Mood.EPIC to .8f, Mood.ENERGY to .2f),
        Rule(listOf("progressive", "prog", "post-rock", "post rock"), Mood.EPIC to .5f, Mood.MELANCHOLY to .25f, Mood.CALM to .25f),
        Rule(listOf("melodic"), Mood.EPIC to .6f, Mood.MELANCHOLY to .4f),
        Rule(listOf("heavy", "nwobhm", "glam", "hair", "hard rock", "southern"), Mood.ENERGY to .65f, Mood.EPIC to .35f),
        Rule(listOf("stoner", "psychedelic", "grunge", "alternative"), Mood.ENERGY to .5f, Mood.MELANCHOLY to .3f, Mood.DARK to .2f),
        Rule(listOf("ambient", "acoustic", "classical", "new age", "jazz", "lounge", "chill", "bossa", "lo-fi"), Mood.CALM to 1f),
        Rule(listOf("blues", "ballad", "balada", "soul", "bolero", "shoegaze"), Mood.MELANCHOLY to .6f, Mood.CALM to .4f),
        Rule(listOf("soundtrack", "score", "opera"), Mood.EPIC to .6f, Mood.CALM to .4f),
        Rule(listOf("rap", "hip hop", "hip-hop", "trap"), Mood.PARTY to .5f, Mood.ENERGY to .5f),
        Rule(
            listOf("pop", "dance", "electro", "techno", "house", "disco", "reggaeton", "latin", "cumbia", "salsa", "funk", "ska", "edm"),
            Mood.PARTY to .8f, Mood.ENERGY to .2f
        )
    )

    /** Only if there is nothing better: most subgenres also have these words. */
    private val general = listOf(
        Rule(listOf("metal"), Mood.ENERGY to .4f, Mood.RAGE to .3f, Mood.EPIC to .3f),
        Rule(listOf("rock"), Mood.ENERGY to .7f, Mood.EPIC to .15f, Mood.MELANCHOLY to .15f)
    )

    fun ofGenre(genre: String): MoodProfile? {
        val text = genre.lowercase()
        fun find(rules: List<Rule>) = rules.filter { rule -> rule.words.any { hasWord(text, it) } }
        val found = find(rules).ifEmpty { find(general) }
        return MoodProfile.blend(found.map { it.profile to 1f })
    }

    /** At the beginning of a word, so that "rap" is not in "therapy". */
    internal fun hasWord(text: String, word: String): Boolean {
        var index = text.indexOf(word)
        while (index >= 0) {
            if (index == 0 || !text[index - 1].isLetter()) return true
            index = text.indexOf(word, index + 1)
        }
        return false
    }

    fun ofSound(features: SongFeatures): MoodProfile? {
        val energy = features.energy
        val calm = 1f - energy
        val tempo = features.bpm?.let { ((it - 70f) / 110f).coerceIn(0f, 1f) } ?: 0.5f
        fun near(value: Float) = 1f - abs(tempo - value)
        val dark = 1f - features.brightness
        return MoodProfile.of(
            mapOf(
                Mood.RAGE to energy * energy * tempo * 1.2f,
                Mood.ENERGY to energy * near(0.6f) * 0.8f,
                Mood.EPIC to energy * near(0.5f) * 0.6f,
                Mood.PARTY to energy * near(0.45f) * features.brightness * 0.4f,
                Mood.DARK to dark * (1f - tempo) * 0.7f,
                Mood.MELANCHOLY to calm * (1f - tempo) * 1.2f,
                Mood.CALM to calm * calm * 1.4f
            )
        )
    }

    /** Null if nothing is known about the song. */
    fun of(track: Track, features: SongFeatures?): MoodProfile? = MoodProfile.blend(
        listOfNotNull(ofGenre(track.genre)?.let { it to 0.55f }, features?.let(::ofSound)?.let { it to 0.45f })
    )

    /** Of the last songs, the most recent one first. That one counts twice as much as the last. */
    fun ofRecent(recent: List<Track>, features: Map<Long, SongFeatures>): MoodProfile? =
        ofSongs(recent.take(RECENT_SONGS), features)

    /** Of all of them, also with the most recent one first. */
    fun ofSongs(heard: List<Track>, features: Map<Long, SongFeatures>): MoodProfile? {
        return MoodProfile.blend(
            heard.mapIndexedNotNull { index, track -> of(track, features[track.id])?.let { it to 1f - 0.5f * index / heard.size } }
        )
    }

    /**
     * The songs of [library] that have the most of [mood], with preference for those that are like [recent] and for the
     * artists in it. A bit of chance makes each playlist another one.
     */
    fun playlist(
        mood: Mood,
        library: List<Track>,
        recent: List<Track>,
        features: Map<Long, SongFeatures>,
        random: Random = Random.Default
    ): List<Track> {
        val heard = recent.take(RECENT_SONGS)
        val taste = ofRecent(heard, features)
        val artists = heard.mapTo(HashSet()) { it.artist }
        val ranked = library.mapNotNull { track ->
            val profile = of(track, features[track.id]) ?: return@mapNotNull null
            val score = profile[mood] + 0.2f * (taste?.likeness(profile) ?: 0f) +
                (if (track.artist in artists) 0.05f else 0f) + random.nextFloat() * 0.15f
            track to score
        }.sortedByDescending { it.second }.map { it.first }

        val perArtist = HashMap<String, Int>()
        val (chosen, others) = ranked.partition { perArtist.merge(it.artist, 1, Int::plus)!! <= SONGS_PER_ARTIST }
        // A small library has few artists
        return (chosen + others).take(PLAYLIST_SONGS).shuffled(random)
    }
}
