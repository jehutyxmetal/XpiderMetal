package com.jehutyx.apps.xpidermetal.core.game

import kotlin.math.abs

/**
 * The time of the song for each frame. The player tells its position in small jumps, and notes that followed them would
 * shake: this goes on by itself and is brought to the player little by little.
 */
class GameClock {
    private var timeMs = 0f
    private var atNs = 0L
    private var startMs = 0f

    /** The player was told to play, but it doesn't sound yet. */
    private var isWaiting = true

    fun start(positionMs: Float, nowNs: Long) {
        startMs = positionMs
        timeMs = positionMs
        atNs = nowNs
        isWaiting = true
    }

    fun update(positionMs: Float, nowNs: Long): Float {
        val elapsed = ((nowNs - atNs) / 1e6f).coerceAtLeast(0f)
        atNs = maxOf(atNs, nowNs)
        if (isWaiting) {
            if (positionMs <= startMs) return timeMs
            isWaiting = false
            timeMs = positionMs
            return timeMs
        }
        val expected = timeMs + elapsed
        val off = positionMs - expected
        // The song was moved, or the phone stopped for a moment
        timeMs = if (abs(off) > JUMP_MS) positionMs else maxOf(timeMs, expected + off * PULL)
        return timeMs
    }

    /** For a touch, which happens between two frames. */
    fun timeAt(ns: Long): Float = if (isWaiting) timeMs else timeMs + ((ns - atNs) / 1e6f).coerceIn(-50f, 50f)

    private companion object {
        const val JUMP_MS = 120f
        const val PULL = 0.06f
    }
}
