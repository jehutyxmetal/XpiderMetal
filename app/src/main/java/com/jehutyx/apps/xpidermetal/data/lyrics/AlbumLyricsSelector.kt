package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery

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

    /** How many lyrics are of this song and say something else than the others. */
    fun countMatches(query: NormalizedSearchQuery, candidates: List<LyricsCandidate>): Int = candidates
        .filter { it.isMatchVerifiable && it.bestContent.isNotBlank() && MetalQueryNormalizer.isSameSong(query, it.title, it.artist) }
        .distinctBy { it.bestContent.trim() }
        .size
}
