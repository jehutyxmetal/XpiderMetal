package com.jehutyx.apps.xpidermetal.core.game

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class Touch { PERFECT, GOOD, MISS }

enum class NoteState {
    WAITING, HIT, MISSED,

    /** A long one with its finger still on it. */
    HELD,

    /** A long one whose finger was lifted too early: what was held counts. */
    LET_GO
}

/** @property accuracy from 0 to 1 */
data class GameResult(
    val score: Long,
    val accuracy: Float,
    val bestCombo: Int,
    val perfect: Int,
    val good: Int,
    val missed: Int,
    /** How late the notes were touched, or how early if it is negative. Null if there are too few to know. */
    val latenessMs: Int?
)

/**
 * A song being played. All the times are of the song as it is heard. Each lane is on its own: a chord is two notes that
 * come at the same time.
 */
class GameSession(val notes: List<GameNote>, lanes: Int) {
    private val states = Array(notes.size) { NoteState.WAITING }
    private val held = IntArray(lanes) { NONE }

    /** Until when the held note of each lane is already counted. */
    private val countedMs = FloatArray(lanes)

    /** All the notes before it are over. */
    private var firstOpen = 0
    private var lastMs = 0f
    private var points = 0.0
    private var lateness = 0.0

    var combo = 0
        private set
    var bestCombo = 0
        private set
    private var perfect = 0
    private var good = 0
    private var missed = 0

    /** From 0 to 1. It fills with notes in a row, and empties while it is used. */
    var fury = 0f
        private set
    var isFurious = false
        private set

    val canStartFury: Boolean get() = !isFurious && fury >= ENOUGH_FURY
    val score: Long get() = points.roundToLong()
    val multiplier: Int get() = (1 + combo / COMBO_STEP).coerceAtMost(MAX_MULTIPLIER) * if (isFurious) 2 else 1

    fun stateOf(index: Int): NoteState = states[index]

    fun isHeld(lane: Int): Boolean = held[lane] != NONE

    /** A finger comes down. Where there is no note it is a mistake, or touching all the time would always work. */
    fun press(lane: Int, timeMs: Float): Touch {
        var nearest = NONE
        for (index in firstOpen until notes.size) {
            val note = notes[index]
            if (note.timeMs > timeMs + GOOD_MS) break
            if (note.lane != lane || states[index] != NoteState.WAITING || abs(note.timeMs - timeMs) > GOOD_MS) continue
            if (nearest == NONE || abs(note.timeMs - timeMs) < abs(notes[nearest].timeMs - timeMs)) nearest = index
        }
        if (nearest == NONE) {
            combo = 0
            return Touch.MISS
        }
        val note = notes[nearest]
        val off = timeMs - note.timeMs
        val isPerfect = abs(off) <= PERFECT_MS
        if (isPerfect) perfect++ else good++
        lateness += off
        combo++
        bestCombo = maxOf(bestCombo, combo)
        points += (if (isPerfect) PERFECT_POINTS else GOOD_POINTS) * multiplier
        if (!isFurious && combo >= FURY_COMBO) fury = (fury + FURY_STEP).coerceAtMost(1f)
        if (note.isLong) {
            finishHeld(lane)
            states[nearest] = NoteState.HELD
            held[lane] = nearest
            countedMs[lane] = note.timeMs.toFloat()
        } else {
            states[nearest] = NoteState.HIT
        }
        return if (isPerfect) Touch.PERFECT else Touch.GOOD
    }

    /** The last finger of a lane goes up. */
    fun release(lane: Int, timeMs: Float) {
        val index = held[lane]
        if (index == NONE) return
        if (timeMs >= notes[index].endMs - RELEASE_MS) return finishHeld(lane)
        countHeld(lane, timeMs)
        states[index] = NoteState.LET_GO
        held[lane] = NONE
    }

    private fun finishHeld(lane: Int) {
        val index = held[lane]
        if (index == NONE) return
        countHeld(lane, notes[index].endMs.toFloat())
        states[index] = NoteState.HIT
        held[lane] = NONE
    }

    private fun countHeld(lane: Int, timeMs: Float) {
        val until = timeMs.coerceAtMost(notes[held[lane]].endMs.toFloat())
        if (until <= countedMs[lane]) return
        points += (until - countedMs[lane]) * HELD_POINTS_PER_MS * multiplier
        countedMs[lane] = until
    }

    /** Goes on until [timeMs]. Returns how many notes went by without being touched. */
    fun advance(timeMs: Float): Int {
        if (timeMs <= lastMs) return 0
        for (lane in held.indices) {
            val index = held[lane]
            if (index == NONE) continue
            if (timeMs >= notes[index].endMs) finishHeld(lane) else countHeld(lane, timeMs)
        }
        if (isFurious) {
            fury -= (timeMs - lastMs) / FURY_LASTS_MS
            if (fury <= 0f) {
                fury = 0f
                isFurious = false
            }
        }
        lastMs = timeMs
        var lost = 0
        for (index in firstOpen until notes.size) {
            if (notes[index].timeMs + GOOD_MS >= timeMs) break
            if (states[index] == NoteState.WAITING) {
                states[index] = NoteState.MISSED
                lost++
            }
        }
        while (firstOpen < notes.size && states[firstOpen] != NoteState.WAITING) firstOpen++
        if (lost > 0) {
            missed += lost
            combo = 0
        }
        return lost
    }

    fun startFury(): Boolean {
        if (!canStartFury) return false
        isFurious = true
        return true
    }

    fun result(): GameResult {
        val touched = perfect + good
        val all = touched + missed
        return GameResult(
            score = score,
            accuracy = if (all == 0) 0f else (perfect + good * 0.5f) / all,
            bestCombo = bestCombo,
            perfect = perfect,
            good = good,
            missed = missed,
            latenessMs = if (touched < ENOUGH_TOUCHES) null else (lateness / touched).roundToInt()
        )
    }

    companion object {
        const val PERFECT_MS = 50f
        const val GOOD_MS = 110f

        /** Nobody lifts the finger exactly at the end. */
        private const val RELEASE_MS = 150f

        private const val PERFECT_POINTS = 100
        private const val GOOD_POINTS = 50
        private const val HELD_POINTS_PER_MS = 0.1
        private const val COMBO_STEP = 10
        private const val MAX_MULTIPLIER = 4

        private const val FURY_COMBO = 5
        private const val FURY_STEP = 1f / 50
        const val ENOUGH_FURY = 0.5f
        private const val FURY_LASTS_MS = 12_000f

        private const val ENOUGH_TOUCHES = 20
        private const val NONE = -1
    }
}
