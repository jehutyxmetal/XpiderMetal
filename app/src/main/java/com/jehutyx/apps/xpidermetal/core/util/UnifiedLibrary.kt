package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.core.model.Genre
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch
import com.jehutyx.apps.xpidermetal.core.model.LibrarySource
import com.jehutyx.apps.xpidermetal.core.model.Track

/** Songs of the phone and of Jellyfin as a single library. */
object UnifiedLibrary {

    /** [copies] has, for each song on the phone, the same ones in Jellyfin. A song in both appears once. */
    fun merge(tracks: List<Track>, copies: Map<Long, List<Long>>, removedFolders: Set<String>, newMusic: String? = null): List<Track> {
        val (remote, onPhone) = tracks.partition { it.isRemote }
        val local = if (removedFolders.isEmpty() && newMusic == null) onPhone else {
            onPhone.filterNot { FolderVisibility.isHidden(it.folderPath, removedFolders, newMusic) }
        }
        if (remote.isEmpty()) return local

        val remoteById = remote.associateBy { it.id }
        val hidden = HashSet<Long>()
        // An album that is only partly on the phone is still one album
        val localAlbums = HashMap<Long, Track>()
        for (track in local) {
            for (id in copies[track.id].orEmpty()) {
                val copy = remoteById[id] ?: continue
                hidden += id
                localAlbums.putIfAbsent(copy.albumId, track)
            }
        }
        val visible = tracks.filterTo(ArrayList(tracks.size)) { !it.isRemote || it.id !in hidden }
        val localIds = local.mapTo(HashSet()) { it.id }
        return visible.mapNotNull { track ->
            when {
                !track.isRemote -> track.takeIf { it.id in localIds }
                else -> localAlbums[track.albumId]?.let { track.copy(album = it.album, albumId = it.albumId) } ?: track
            }
        }
    }

    fun matches(track: Track, source: LibrarySource): Boolean = when (source) {
        LibrarySource.ALL -> true
        LibrarySource.LOCAL -> !track.isRemote
        LibrarySource.JELLYFIN -> track.isInJellyfin
    }

    /** The order of an album. */
    val byAlbumOrder: Comparator<Track> = compareBy({ it.trackNumber }, { it.title.lowercase() })

    /** The albums of an artist, one after the other. */
    val byArtistOrder: Comparator<Track> = compareBy({ it.album.lowercase() }, { it.trackNumber })

    fun albums(tracks: List<Track>): List<Album> = tracks.groupBy { it.albumId }
        .map { (albumId, group) ->
            val first = group.firstOrNull { !it.isRemote } ?: group.first()
            Album(
                id = albumId,
                name = first.album,
                artist = first.artist,
                albumArtUri = first.albumArtUri,
                year = group.maxOf { it.year },
                trackCount = group.size,
                syncedCount = group.count { it.lyricsStatus.isSynced },
                jellyfinCount = group.count { it.isInJellyfin },
                remoteCount = group.count { it.isRemote }
            )
        }
        .sortedBy { it.name.lowercase() }

    fun artists(tracks: List<Track>): List<Artist> = tracks.groupBy { it.artist }
        .map { (artistName, group) ->
            Artist(
                name = artistName,
                albumCount = group.distinctBy { it.albumId }.size,
                trackCount = group.size,
                sampleArtUri = group.firstNotNullOfOrNull { it.albumArtUri }
            )
        }
        .sortedBy { it.name.lowercase() }

    fun genres(tracks: List<Track>): List<Genre> = tracks.groupBy { it.genre }
        .map { (genreName, group) -> Genre(name = genreName, trackCount = group.size) }
        .sortedByDescending { it.trackCount }

    /** A song of the server that is also here plays the file on the phone. */
    fun playingLocally(remote: Track, local: Track): Track =
        remote.copy(
            contentUri = local.contentUri,
            albumArtUri = local.albumArtUri,
            folderPath = local.folderPath,
            jellyfin = JellyfinMatch.SAME
        )
}
