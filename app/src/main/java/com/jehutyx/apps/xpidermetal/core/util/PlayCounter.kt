package com.jehutyx.apps.xpidermetal.core.util

/** Decides when a song counts as heard: after half of it, or [enoughMs] if there is one and it comes first. */
class PlayCounter(private val enoughMs: Long? = null) {
    private var listenedMs = 0L

    /** Whether the song of now already counts. */
    var isCounted = false
        private set

    /** Another song begins, or the same one again. */
    fun reset() {
        listenedMs = 0L
        isCounted = false
    }

    /** Adds the time that it has sounded. True only once for each song. [durationMs] is negative if unknown. */
    fun listen(elapsedMs: Long, durationMs: Long): Boolean {
        if (isCounted) return false
        listenedMs += elapsedMs
        val isHalf = durationMs > 0L && listenedMs * 2 >= durationMs
        isCounted = isHalf || enoughMs != null && listenedMs >= enoughMs
        return isCounted
    }

    companion object {
        /** For the statistics. */
        const val ENOUGH_MS = 30_000L
    }
}
