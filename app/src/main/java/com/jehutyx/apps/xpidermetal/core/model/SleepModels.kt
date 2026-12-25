package com.jehutyx.apps.xpidermetal.core.model

/** What was chosen the last time in the sleep timer, for the time and for the songs apart. */
data class SleepSettings(
    val bySongs: Boolean = false,
    val minutes: Int = 30,
    val songs: Int = 5,
    /** When the time is over, whether the song that is playing goes on until its end. */
    val finishesSong: Boolean = false,
    val changesVolume: Boolean = false,
    /** Of the volume of the phone, while the timer runs. */
    val volumePercent: Int = 30
) {
    companion object {
        const val MINUTE_STEP = 5
        const val MAX_MINUTES = 12 * 60 + 55
        const val MAX_SONGS = 99
        val VOLUMES = 5..100
    }
}

/** One time that the sleep timer was used. */
data class SleepSession(
    val startedAtMs: Long,
    val endedAtMs: Long,
    /** Only while there was music. */
    val listenedMs: Long,
    /** One of these two is zero. */
    val plannedMs: Long,
    val plannedTracks: Int,
    val finishesSong: Boolean,
    /** Whether it reached its end, instead of being closed before. */
    val isComplete: Boolean,
    /** In the order in which they played, without those that are no longer in the library. */
    val tracks: List<Track>
)
