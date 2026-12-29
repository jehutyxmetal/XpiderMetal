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
    private var isFree = false

    /** Until when a difference is made up for slowly, because it is only what the player took to begin. */
    private var settledNs = 0L

    /**
     * @param isFree whether the time already goes on while the player begins to sound, for a moment. The notes that were
     * coming would stop otherwise
     */
    fun start(positionMs: Float, nowNs: Long, isFree: Boolean = false) {
        startMs = positionMs
        timeMs = positionMs
        atNs = nowNs
        settledNs = nowNs
        isWaiting = true
        this.isFree = isFree
    }

    fun update(positionMs: Float, nowNs: Long): Float {
        val elapsed = ((nowNs - atNs) / 1e6f).coerceAtLeast(0f)
        atNs = maxOf(atNs, nowNs)
        if (isWaiting) {
            if (positionMs <= startMs) {
                if (isFree) timeMs = (timeMs + elapsed).coerceAtMost(startMs + LONGEST_WAIT_MS)
                return timeMs
            }
            isWaiting = false
            if (!isFree) {
                timeMs = positionMs
                return timeMs
            }
            settledNs = nowNs + SETTLE_NS
        }
        val expected = timeMs + elapsed
        val off = positionMs - expected
        val isSettling = nowNs < settledNs
        timeMs = when {
            // The song was moved, or the phone stopped for a moment
            abs(off) > (if (isSettling) SETTLE_JUMP_MS else JUMP_MS) -> positionMs
            // Slower or faster, but it never stops
            isSettling -> timeMs + (elapsed + off * PULL).coerceIn(elapsed * 0.5f, elapsed * 2f)
            else -> maxOf(timeMs, expected + off * PULL)
        }
        return timeMs
    }

    /** For a touch, which happens between two frames. */
    fun timeAt(ns: Long): Float = if (isWaiting && !isFree) timeMs else timeMs + ((ns - atNs) / 1e6f).coerceIn(-50f, 50f)

    companion object {
        /** What the notes go on without the song, at most. */
        const val LONGEST_WAIT_MS = 400f
        private const val JUMP_MS = 120f
        private const val SETTLE_JUMP_MS = 600f
        private const val SETTLE_NS = 2_000_000_000L
        private const val PULL = 0.06f
    }
}
