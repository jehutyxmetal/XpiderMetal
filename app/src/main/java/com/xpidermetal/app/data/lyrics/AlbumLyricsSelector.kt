package com.xpidermetal.app.data.lyrics

import com.xpidermetal.app.core.model.LyricsCandidate
import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.core.util.NormalizedSearchQuery

/** Picks which candidate may be saved without the user reviewing it (album downloads). */
object AlbumLyricsSelector {

    data class Selection(val candidate: LyricsCandidate, val content: String, val isSynced: Boolean)

    private const val IDEAL_TOLERANCE_SEC = 5
    private const val MAX_TOLERANCE_SEC = 15

    /**
     * Synced lyrics must also fit the track duration, since timestamps from another version of the
     * song would be off. Plain text has no such limit.
     */
    fun select(
        query: NormalizedSearchQuery,
        candidates: List<LyricsCandidate>,
        syncedOnly: Boolean
    ): Selection? {
        val sameSong = candidates.filter {
            it.isMatchVerifiable && MetalQueryNormalizer.isSameSong(query, it.title, it.artist)
        }
        val synced = sameSong.filter { it.isSynced }
        val bestSynced = listOf(IDEAL_TOLERANCE_SEC, MAX_TOLERANCE_SEC).firstNotNullOfOrNull { tolerance ->
            synced.firstOrNull {
                MetalQueryNormalizer.isWithinDurationTolerance(query.durationSec, it.durationSec, tolerance)
            }
        }
        if (bestSynced != null) return Selection(bestSynced, bestSynced.bestContent, isSynced = true)
        if (syncedOnly) return null

        return sameSong.firstNotNullOfOrNull { candidate ->
            candidate.plainLyrics?.takeIf { it.isNotBlank() }?.let { Selection(candidate, it, isSynced = false) }
        }
    }
}
