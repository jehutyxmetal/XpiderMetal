package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery

/** Picks which candidate may be saved without the user reviewing it (album downloads). */
object AlbumLyricsSelector {

    data class Selection(val candidate: LyricsCandidate, val content: String, val isSynced: Boolean)

    private const val IDEAL_TOLERANCE_SEC = 5
    private const val MAX_TOLERANCE_SEC = 15
    private const val DRIFT_STEP_SEC = 2
    private const val MIN_LINES = 4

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
        }.sortedWith(bestFirst(query))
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

    /** Complete ones, that last the same as the song and are of its album. Among equals, the order in which they came. */
    private fun bestFirst(query: NormalizedSearchQuery) = compareByDescending<LyricsCandidate> { hasEnoughLines(it) }
        .thenBy { drift(query, it) }
        .thenByDescending { query.originalAlbum.isNotBlank() && MetalQueryNormalizer.isSameAlbum(it.album, query.originalAlbum) }
        .thenByDescending { it.matchScore }

    /** Some sources only have the credits, or a note that it is instrumental. */
    private fun hasEnoughLines(candidate: LyricsCandidate): Boolean =
        candidate.bestContent.lineSequence().count { line -> line.substringAfterLast(']').isNotBlank() } >= MIN_LINES

    /** In steps, because a second more or less says nothing. One that doesn't tell its length goes after those that fit. */
    private fun drift(query: NormalizedSearchQuery, candidate: LyricsCandidate): Int {
        val length = candidate.durationSec?.takeIf { it > 0 }
        if (query.durationSec <= 0 || length == null) return IDEAL_TOLERANCE_SEC / DRIFT_STEP_SEC + 1
        return kotlin.math.abs(length - query.durationSec) / DRIFT_STEP_SEC
    }

    /** How many lyrics are of this song and say something else than the others. */
    fun countMatches(query: NormalizedSearchQuery, candidates: List<LyricsCandidate>): Int = candidates
        .filter { it.isMatchVerifiable && it.bestContent.isNotBlank() && MetalQueryNormalizer.isSameSong(query, it.title, it.artist) }
        .distinctBy { it.bestContent.trim() }
        .size
}
