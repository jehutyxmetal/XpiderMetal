package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.core.model.Track

data class SimilarArtist(
    val artist: Artist,
    /** Recommended for this band in particular; otherwise they only share the genre. */
    val isRecommended: Boolean
)

object SimilarArtists {
    private const val MAX = 20

    /**
     * The artists of [library] that are in [recommended], in that order, and then those of the same genre,
     * the ones with more songs first.
     */
    fun find(artist: String, library: List<Track>, recommended: List<String>): List<SimilarArtist> {
        val others = UnifiedLibrary.artists(library).filterNot { MetalQueryNormalizer.isSameArtistName(it.name, artist) }

        val byKey = HashMap<String, MutableList<Artist>>()
        others.forEach { other -> MetalQueryNormalizer.artistKeys(other.name).forEach { byKey.getOrPut(it) { mutableListOf() } += other } }
        val close = recommended.flatMap { name -> MetalQueryNormalizer.artistKeys(name).flatMap { byKey[it].orEmpty() } }
            .distinct()

        val genre = library.filter { it.artist == artist }.groupingBy { it.genre }.eachCount().maxByOrNull { it.value }?.key
        val sameGenre = if (genre == null) emptyList() else {
            val counts = library.filter { it.genre.equals(genre, ignoreCase = true) }.groupingBy { it.artist }.eachCount()
            others.filter { it.name in counts && it !in close }.sortedByDescending { counts[it.name] }
        }
        return (close.map { SimilarArtist(it, true) } + sameGenre.map { SimilarArtist(it, false) }).take(MAX)
    }
}
