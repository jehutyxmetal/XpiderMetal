package com.jehutyx.apps.xpidermetal.ui.components

import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update

/** The songs that the user is putting in order, for a mix or for a merge. */
class SongSet {
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    fun set(tracks: List<Track>) {
        _tracks.value = tracks
    }

    fun move(track: Track, by: Int) = _tracks.update { tracks ->
        val from = tracks.indexOf(track)
        val to = from + by
        if (from < 0 || to !in tracks.indices) tracks else tracks.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun remove(track: Track) = _tracks.update { it - track }

    companion object {
        fun choices(repository: LibraryRepository, isAllowed: (Track) -> Boolean = { true }): Flow<SongChoices> =
            combine(repository.allTracks, repository.playlists) { all, playlists ->
                val tracks = all.filter(isAllowed)
                val byAlbum = tracks.groupBy { it.albumId }
                SongChoices(
                    tracks = tracks.sortedBy { it.title.lowercase() },
                    albums = UnifiedLibrary.albums(tracks).map { album ->
                        val songs = byAlbum[album.id].orEmpty().sortedWith(UnifiedLibrary.byAlbumOrder)
                        SongGroup("album:${album.id}", album.name, album.artist, album.albumArtUri, songs)
                    },
                    playlists = playlists.mapNotNull { playlist ->
                        val songs = repository.getTracksInPlaylistOnce(playlist.id).filter(isAllowed)
                        if (songs.isEmpty()) return@mapNotNull null
                        SongGroup("playlist:${playlist.id}", playlist.name, "", songs.firstNotNullOfOrNull { it.albumArtUri }, songs)
                    }
                )
            }.flowOn(Dispatchers.Default)
    }
}
