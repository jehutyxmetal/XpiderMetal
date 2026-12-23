package com.xpidermetal.app.player

import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.repository.LibraryRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds the browsable Media3 / Android Auto catalog hierarchy for XpiderMetal.
 */
@Singleton
class AutoMediaTree @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val strings: AppStrings
) {
    companion object {
        const val ROOT_ID = "xpider_root"
        const val SONGS_ID = "xpider_songs"
        const val ALBUMS_ID = "xpider_albums"
        const val ARTISTS_ID = "xpider_artists"
        const val GENRES_ID = "xpider_genres"
        const val FOLDERS_ID = "xpider_folders"
        const val PLAYLISTS_ID = "xpider_playlists"
        const val FAVORITES_ID = "xpider_favorites"

        const val PREFIX_TRACK = "track:"
        const val PREFIX_ALBUM = "album:"
        const val PREFIX_ARTIST = "artist:"
        const val PREFIX_GENRE = "genre:"
        const val PREFIX_FOLDER = "folder:"
        const val PREFIX_PLAYLIST = "playlist:"

        fun trackToMediaItem(track: Track): MediaItem {
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setGenre(track.genre)
                .setTrackNumber(track.trackNumber)
                .setArtworkUri(track.albumArtUri?.let(Uri::parse))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()

            return MediaItem.Builder()
                .setMediaId("$PREFIX_TRACK${track.id}")
                .setUri(track.contentUri)
                .setMediaMetadata(metadata)
                .build()
        }

        fun extractTrackId(mediaId: String): Long? =
            mediaId.removePrefix(PREFIX_TRACK).toLongOrNull()
    }

    fun getRootItem(): MediaItem = browsableItem(
        id = ROOT_ID,
        title = strings.get(R.string.app_name),
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    )

    suspend fun getChildren(parentId: String): List<MediaItem> = when {
        parentId == ROOT_ID -> listOf(
            browsableItem(SONGS_ID, strings.get(R.string.tab_songs), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            browsableItem(ALBUMS_ID, strings.get(R.string.tab_albums), MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
            browsableItem(ARTISTS_ID, strings.get(R.string.tab_artists), MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            browsableItem(GENRES_ID, strings.get(R.string.tab_genres), MediaMetadata.MEDIA_TYPE_FOLDER_GENRES),
            browsableItem(PLAYLISTS_ID, strings.get(R.string.tab_playlists), MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
            browsableItem(FAVORITES_ID, strings.get(R.string.tab_favorites), MediaMetadata.MEDIA_TYPE_PLAYLIST),
            browsableItem(FOLDERS_ID, strings.get(R.string.tab_folders), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
        )
        parentId == SONGS_ID -> libraryRepository.getAllTracksOnce().map(::trackToMediaItem)
        parentId == FAVORITES_ID -> libraryRepository.favorites.first().map(::trackToMediaItem)
        parentId == ALBUMS_ID -> libraryRepository.albums.first().map { album ->
            browsableItem(
                id = "$PREFIX_ALBUM${album.id}",
                title = album.name,
                subtitle = album.artist,
                artworkUri = album.albumArtUri,
                mediaType = MediaMetadata.MEDIA_TYPE_ALBUM
            )
        }
        parentId == ARTISTS_ID -> libraryRepository.artists.first().map { artist ->
            browsableItem(
                id = "$PREFIX_ARTIST${artist.name}",
                title = artist.name,
                subtitle = strings.plural(R.plurals.songs, artist.trackCount),
                artworkUri = artist.sampleArtUri,
                mediaType = MediaMetadata.MEDIA_TYPE_ARTIST
            )
        }
        parentId == GENRES_ID -> libraryRepository.genres.first().map { genre ->
            browsableItem(
                id = "$PREFIX_GENRE${genre.name}",
                title = genre.name,
                subtitle = strings.plural(R.plurals.songs, genre.trackCount),
                mediaType = MediaMetadata.MEDIA_TYPE_GENRE
            )
        }
        parentId == FOLDERS_ID -> libraryRepository.folders.first().map { folder ->
            browsableItem(
                id = "$PREFIX_FOLDER${folder.path}",
                title = folder.displayName,
                subtitle = strings.plural(R.plurals.songs, folder.trackCount),
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            )
        }
        parentId == PLAYLISTS_ID -> libraryRepository.playlists.first().map { playlist ->
            browsableItem(
                id = "$PREFIX_PLAYLIST${playlist.id}",
                title = playlist.name,
                subtitle = strings.plural(R.plurals.songs, playlist.trackCount),
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST
            )
        }
        parentId.startsWith(PREFIX_ALBUM) -> {
            val albumId = parentId.removePrefix(PREFIX_ALBUM).toLongOrNull() ?: return emptyList()
            libraryRepository.observeTracksByAlbum(albumId).first().map(::trackToMediaItem)
        }
        parentId.startsWith(PREFIX_ARTIST) -> {
            val artist = parentId.removePrefix(PREFIX_ARTIST)
            libraryRepository.observeTracksByArtist(artist).first().map(::trackToMediaItem)
        }
        parentId.startsWith(PREFIX_GENRE) -> {
            val genre = parentId.removePrefix(PREFIX_GENRE)
            libraryRepository.observeTracksByGenre(genre).first().map(::trackToMediaItem)
        }
        parentId.startsWith(PREFIX_FOLDER) -> {
            val folder = parentId.removePrefix(PREFIX_FOLDER)
            libraryRepository.observeTracksByFolder(folder).first().map(::trackToMediaItem)
        }
        parentId.startsWith(PREFIX_PLAYLIST) -> {
            val playlistId = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull() ?: return emptyList()
            libraryRepository.getTracksInPlaylistOnce(playlistId).map(::trackToMediaItem)
        }
        else -> emptyList()
    }

    suspend fun resolveMediaItems(requested: List<MediaItem>): List<MediaItem> {
        val ids = requested.filter { it.localConfiguration == null }.mapNotNull { trackIdOf(it) }
        val tracks = libraryRepository.getTracksByIds(ids).associateBy { it.id }
        return requested.mapNotNull { item ->
            val trackId = trackIdOf(item)
            if (item.localConfiguration != null || trackId == null) item else tracks[trackId]?.let(::trackToMediaItem)
        }
    }

    private fun trackIdOf(item: MediaItem): Long? =
        item.mediaId.takeIf { it.startsWith(PREFIX_TRACK) }?.let(::extractTrackId)

    suspend fun search(query: String): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return libraryRepository.getAllTracksOnce()
            .filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.genre.lowercase().contains(q)
            }
            .take(50)
            .map(::trackToMediaItem)
    }

    private fun browsableItem(
        id: String,
        title: String,
        mediaType: Int,
        subtitle: String? = null,
        artworkUri: String? = null
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtworkUri(artworkUri?.let(Uri::parse))
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }
}
