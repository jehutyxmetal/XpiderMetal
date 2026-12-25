package com.jehutyx.apps.xpidermetal.core.audio

/** Where a song goes into the next one. Each time is in the time of its song. */
data class MixPlan(
    /** Of the song that ends, when the mix begins. */
    val outMs: Long,
    /** Of the next one, where it begins to play. */
    val inMs: Long,
    val fadeMs: Long,
    val tempo: TempoMatch? = null
) {
    companion object {
        /** Shorter than this is not a mix. */
        const val SHORTEST_MS = 1_500L

        /**
         * Null if there is no room for it. [positionMs] is where the song that ends is now, and [leadMs] how much time
         * it takes to get ready.
         */
        fun of(
            durationMs: Long,
            nextDurationMs: Long,
            ending: SongFeatures?,
            starting: SongFeatures?,
            fadeMs: Long,
            matchesTempo: Boolean,
            positionMs: Long,
            leadMs: Long
        ): MixPlan? {
            if (durationMs <= 0L) return null
            val end = ending?.audibleEndMs?.takeIf { it in 1..durationMs } ?: durationMs
            val inMs = starting?.audibleStartMs ?: 0L
            var fade = minOf(fadeMs, durationMs / 3)
            if (nextDurationMs > 0L) fade = minOf(fade, nextDurationMs / 3)
            val tempo = if (matchesTempo) TempoMatch.of(ending?.outro, starting?.intro) else null
            var outMs = end - fade
            // The user can jump to the very end
            if (outMs < positionMs + leadMs) outMs = positionMs + leadMs
            fade = end - outMs
            if (fade < SHORTEST_MS) return null
            return MixPlan(outMs, inMs, fade, tempo)
        }
    }
}
