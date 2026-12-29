package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity

/** What the games measure of who plays them, each one from 0 to 1. */
enum class PlayTrait {
    /** How many notes are hit. */
    PRECISION,

    /** How long without a mistake. */
    FOCUS,

    /** How hard the levels are that are chosen. */
    DARING,

    /** How few moves a puzzle needs. */
    STRATEGY,

    /** How many puzzles are solved without asking the app to do it. */
    AUTONOMY
}

/**
 * The part of the profile that comes from the best of the games. As the rest of it, it is only for fun.
 *
 * @property traits only those that the games that were played can tell
 */
data class VisPlay(val traits: Map<PlayTrait, Float>, val songs: Int, val puzzles: Int, val autoSolves: Int) {
    /** What the user stands out for. Null if it is nothing yet. */
    val strongest: PlayTrait? get() = traits.entries.maxByOrNull { it.value }?.takeIf { it.value > 0f }?.key

    companion object {
        /** The moves with which each size is solved well by a person. */
        private val GOOD_MOVES = mapOf(3 to 35, 4 to 120, 5 to 260)

        /** The combo that is half of the focus. */
        private const val HALF_FOCUS = 50f

        /** Null before anything is played. */
        fun of(songs: List<GameRecordEntity>, puzzles: List<PuzzleRecordEntity>, autoSolves: Int): VisPlay? {
            if (songs.isEmpty() && puzzles.isEmpty() && autoSolves == 0) return null
            val levels = songs.mapNotNull { row -> GameInstrument.ofRecord(row.level)?.first?.ordinal } + puzzles.map { it.size - 3 }
            val hardest = GameLevel.entries.lastIndex.toFloat()
            val traits = buildMap {
                if (songs.isNotEmpty()) {
                    put(PlayTrait.PRECISION, songs.map { it.accuracy }.average().toFloat())
                    val combo = songs.maxOf { it.bestCombo }
                    put(PlayTrait.FOCUS, combo / (combo + HALF_FOCUS))
                }
                if (levels.isNotEmpty()) put(PlayTrait.DARING, levels.average().toFloat() / hardest)
                if (puzzles.isNotEmpty()) {
                    put(PlayTrait.STRATEGY, puzzles.map { (GOOD_MOVES[it.size] ?: it.moves) / it.moves.coerceAtLeast(1).toFloat() }.map { it.coerceAtMost(1f) }.average().toFloat())
                }
                if (puzzles.isNotEmpty() || autoSolves > 0) put(PlayTrait.AUTONOMY, puzzles.size / (puzzles.size + autoSolves).toFloat())
            }
            return VisPlay(traits.mapValues { it.value.coerceIn(0f, 1f) }, songs.size, puzzles.size, autoSolves)
        }
    }
}
