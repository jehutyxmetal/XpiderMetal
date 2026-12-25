package com.jehutyx.apps.xpidermetal.core.util

/** Tells the beats of a song by its bass, never so many that something flashing with them could bother. */
class BeatDetector {
    private var average = 0f
    private var sinceLast = MAX_GAP_SECONDS

    /** With the [levels] of the spectrum, low ones first, [seconds] after the previous call. True on a beat. */
    fun update(levels: FloatArray, seconds: Float): Boolean {
        val bands = (levels.size / 6).coerceAtLeast(1)
        var bass = 0f
        for (band in 0 until bands) bass += levels[band]
        bass /= bands
        sinceLast += seconds
        val isBeat = bass > AUDIBLE && sinceLast >= MIN_GAP_SECONDS &&
            // Without a clear beat it goes on slowly, so that calm songs also move
            (bass > average * 1.12f + 0.02f || sinceLast >= MAX_GAP_SECONDS)
        average += (bass - average) * (seconds * 3f).coerceAtMost(1f)
        if (isBeat) sinceLast = 0f
        return isBeat
    }

    companion object {
        /** At most two a second. */
        const val MIN_GAP_SECONDS = 0.5f
        const val MAX_GAP_SECONDS = 4f
        private const val AUDIBLE = 0.05f
    }
}
