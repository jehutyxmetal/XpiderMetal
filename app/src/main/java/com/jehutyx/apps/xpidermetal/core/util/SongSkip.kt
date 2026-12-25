package com.jehutyx.apps.xpidermetal.core.util

/** Tells when going on to the next song means that this one was not wanted. */
object SongSkip {
    const val LIMIT_MS = 30_000L

    /** How many skips in a row it takes until the app asks about a song. */
    const val DEFAULT_TIMES = 5
    val TIMES = 1..20

    /**
     * @param isHeard whether it already counts as a play, also if the user went back to its beginning
     * @param isNext not when another one is chosen from the queue, or the one before
     */
    fun isSkip(positionMs: Long, isHeard: Boolean, isPlaying: Boolean, isNext: Boolean): Boolean =
        isPlaying && isNext && !isHeard && positionMs <= LIMIT_MS
}
