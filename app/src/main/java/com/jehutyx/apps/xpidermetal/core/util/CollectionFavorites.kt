package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist

/** Which albums and artists the user marked. [albums] have their id, name and artist. */
class CollectionFavorites(albums: List<Triple<Long, String, String>> = emptyList(), artists: List<String> = emptyList()) {
    private val albumIds = albums.mapTo(HashSet()) { it.first }
    private val albumNames = albums.mapTo(HashSet()) { key(it.second, it.third) }
    private val artistNames = artists.toHashSet()

    fun markAlbums(albums: List<Album>): List<Album> =
        if (albumIds.isEmpty()) albums else albums.map { it.copy(isFavorite = it.id in albumIds || key(it.name, it.artist) in albumNames) }

    fun markArtists(artists: List<Artist>): List<Artist> =
        if (artistNames.isEmpty()) artists else artists.map { it.copy(isFavorite = it.name in artistNames) }

    private fun key(name: String, artist: String) = "${name.lowercase()}\n${artist.lowercase()}"
}
