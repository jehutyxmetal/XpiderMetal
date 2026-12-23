package com.xpidermetal.app.core.util

/** Decides when a song counts as played: after half of it, or [ENOUGH_MS] if that comes first. */
class PlayCounter {
    private var listenedMs = 0L
    private var isCounted = false

    /** Another song begins, or the same one again. */
    fun reset() {
        listenedMs = 0L
        isCounted = false
    }

    /** Adds the time that it has sounded. True only once for each song. [durationMs] is negative if unknown. */
    fun listen(elapsedMs: Long, durationMs: Long): Boolean {
        if (isCounted) return false
        listenedMs += elapsedMs
        val enough = if (durationMs > 0L) minOf(durationMs / 2, ENOUGH_MS) else ENOUGH_MS
        isCounted = listenedMs >= enough
        return isCounted
    }

    private companion object {
        const val ENOUGH_MS = 30_000L
    }
}
