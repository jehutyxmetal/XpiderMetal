package com.jehutyx.apps.xpidermetal.core.audio

import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.core.util.MoodAnalyzer
import kotlin.math.roundToInt

/** The levels are those of the bands of [EqPreset]. */
data class AutoEqCurve(
    val levelsMb: List<Int>,
    /** What it comes from. Null if the genre says nothing. */
    val genre: String? = null
)

/** @param songs how many measured songs it comes from, besides the genre */
data class EqRecommendation(val preset: EqPreset, val knowsGenre: Boolean, val songs: Int)

/** Chooses an equalization with what is known of a song, without AI: its genre and what it sounds like. */
object AutoEqualizer {
    private class Rule(val preset: EqPreset, vararg val words: String)

    private val rules = listOf(
        Rule(EqPreset.BLACK_METAL, "black"),
        Rule(EqPreset.METALCORE_DJENT, "metalcore", "deathcore", "djent", "groove", "nu metal", "industrial"),
        Rule(EqPreset.DEATH_METAL, "death metal", "grind", "brutal", "slam"),
        Rule(EqPreset.THRASH_DEATH, "thrash", "speed", "hardcore", "crossover", "punk"),
        Rule(EqPreset.DOOM_SLUDGE, "doom", "stoner", "sludge", "funeral"),
        Rule(EqPreset.POWER_SYMPHONIC, "power", "symphonic", "viking", "pagan", "celtic", "epic", "folk metal", "gothic metal"),
        Rule(EqPreset.PROGRESSIVE, "progressive", "prog", "post-rock", "post rock"),
        Rule(EqPreset.CLASSIC_METAL, "heavy", "nwobhm", "glam", "hair", "aor"),
        Rule(EqPreset.ACOUSTIC, "acoustic", "classical", "jazz", "ambient", "new age", "soundtrack", "score", "folk", "lounge", "chill"),
        Rule(EqPreset.POP_LATIN, "pop", "latin", "ballad", "balada", "bolero", "soul", "disco", "salsa", "cumbia"),
        Rule(EqPreset.ELECTRONIC, "electro", "techno", "house", "dance", "edm", "trance", "rap", "hip hop", "hip-hop", "trap", "reggaeton", "funk")
    )

    /** Only if there is nothing better: most subgenres also have these words. */
    private val general = listOf(
        Rule(EqPreset.METAL, "metal"),
        Rule(EqPreset.ROCK, "rock", "grunge", "alternative", "indie", "blues", "gothic")
    )

    /** Those that suit a kind of music, and not a way of listening. */
    private val candidates = (rules + general).map { it.preset }.distinct() + EqPreset.FLAT

    private const val MAX_TILT_MB = 200f
    /** About half of the songs of a library of metal are brighter than this. */
    private const val USUAL_BRIGHTNESS = 0.45f

    private fun presetsOf(genre: String): List<EqPreset> {
        val text = genre.lowercase()
        fun find(rules: List<Rule>) = rules.filter { rule -> rule.words.any { MoodAnalyzer.hasWord(text, it) } }.map { it.preset }
        return find(rules).ifEmpty { find(general) }
    }

    /** With what is known: without anything, nothing changes. */
    fun curveOf(genre: String, features: SongFeatures?): AutoEqCurve {
        val presets = presetsOf(genre)
        val base = when {
            presets.isNotEmpty() -> averageOf(presets.map { it.bandLevelsMb })
            features != null -> ofSound(features).bandLevelsMb
            else -> return AutoEqCurve(EqPreset.FLAT.bandLevelsMb)
        }
        val levels = if (features == null) base else base.zip(correctionOf(features)) { level, change -> level + change }
        return AutoEqCurve(levels, genre.takeIf { presets.isNotEmpty() })
    }

    /**
     * The one that is closest to what the songs of [genre] need, or null if nothing is known of them. The sound only
     * chooses among those made for the genre: a dull recording of doom doesn't make it dance music.
     */
    fun recommend(genre: String, songs: List<SongFeatures>): EqRecommendation? {
        val ofGenre = presetsOf(genre).distinct()
        val knowsGenre = ofGenre.isNotEmpty()
        if (ofGenre.size == 1) return EqRecommendation(ofGenre.single(), knowsGenre = true, songs = 0)
        if (!knowsGenre && songs.isEmpty()) return null
        val wanted = if (songs.isEmpty()) curveOf(genre, null).levelsMb else averageOf(songs.map { curveOf(genre, it).levelsMb })
        val preset = ofGenre.ifEmpty { candidates }.minBy { candidate ->
            candidate.bandLevelsMb.zip(wanted) { a, b -> (a - b).toLong() * (a - b) }.sum()
        }
        return EqRecommendation(preset, knowsGenre, songs.size)
    }

    private fun ofSound(features: SongFeatures) = when {
        features.energy > 0.7f -> EqPreset.METAL
        features.energy > 0.5f -> EqPreset.ROCK
        else -> EqPreset.ACOUSTIC
    }

    /** More treble for a dark record and less for a shrill one, and some body for the quiet ones. */
    private fun correctionOf(features: SongFeatures): List<Int> {
        val tilt = ((USUAL_BRIGHTNESS - features.brightness) * 600f).coerceIn(-MAX_TILT_MB, MAX_TILT_MB)
        val body = ((0.5f - features.energy) * 400f).coerceIn(0f, 100f)
        return listOf(body - tilt / 2, body / 2 - tilt / 4, 0f, tilt / 2, tilt).map { it.roundToInt() }
    }

    private fun averageOf(curves: List<List<Int>>): List<Int> =
        curves.first().indices.map { band -> curves.map { it[band] }.average().roundToInt() }
}
