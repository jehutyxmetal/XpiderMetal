package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.SongSearch
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What Android Auto shows of the library. The app runs on the phone and the car draws these lists.
 */
@Singleton
class AutoMediaTree @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val broadcasts: BroadcastRepository,
    private val broadcastItems: BroadcastItems,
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
        const val MORE_ID = "xpider_more"
        const val RADIO_ID = "xpider_radio"
        const val PODCASTS_ID = "xpider_podcasts"

        const val PREFIX_TRACK = "track:"
        const val PREFIX_ALBUM = "album:"
        const val PREFIX_ARTIST = "artist:"
        const val PREFIX_GENRE = "genre:"
        const val PREFIX_FOLDER = "folder:"
        const val PREFIX_PLAYLIST = "playlist:"
        const val PREFIX_SEARCH = "search:"

        private const val LIST_SEPARATOR = '@'
        private const val MAX_SEARCH_RESULTS = 50

        fun trackToMediaItem(track: Track): MediaItem {
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setGenre(track.genre)
                .setTrackNumber(track.trackNumber)
                .setArtworkUri(CarCovers.uriOf(track.albumArtUri))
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
            mediaId.removePrefix(PREFIX_TRACK).substringBefore(LIST_SEPARATOR).toLongOrNull()

        /** The car only sends back the id of the song that was touched, so it also says in which list it was. */
        fun listedTrackId(trackId: Long, listId: String): String = "$PREFIX_TRACK$trackId$LIST_SEPARATOR$listId"

        fun extractListId(mediaId: String): String? =
            mediaId.takeIf { it.startsWith(PREFIX_TRACK) && LIST_SEPARATOR in it }?.substringAfter(LIST_SEPARATOR)
    }

    fun getRootItem(): MediaItem = browsableItem(
        id = ROOT_ID,
        title = strings.get(R.string.app_name),
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    )

    suspend fun getChildren(parentId: String): List<MediaItem> = withContext(Dispatchers.Default) { childrenOf(parentId) }

    private suspend fun childrenOf(parentId: String): List<MediaItem> = when {
        // The car shows four tabs at most, and drops the rest
        parentId == ROOT_ID -> listOf(
            browsableItem(ALBUMS_ID, strings.get(R.string.tab_albums), MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, isGrid = true),
            browsableItem(ARTISTS_ID, strings.get(R.string.tab_artists), MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS, isGrid = true),
            browsableItem(PLAYLISTS_ID, strings.get(R.string.tab_playlists), MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
            browsableItem(MORE_ID, strings.get(R.string.auto_tab_more), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
        )
        parentId == MORE_ID -> listOf(
            browsableItem(SONGS_ID, strings.get(R.string.tab_songs), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            browsableItem(GENRES_ID, strings.get(R.string.tab_genres), MediaMetadata.MEDIA_TYPE_FOLDER_GENRES),
            browsableItem(FOLDERS_ID, strings.get(R.string.tab_folders), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            browsableItem(RADIO_ID, strings.get(R.string.broadcast_radio), MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS),
            browsableItem(PODCASTS_ID, strings.get(R.string.broadcast_podcasts), MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS)
        )
        // Only those of the user: looking for others is for when the car is parked
        parentId == RADIO_ID -> (broadcasts.favoriteStations.first() + broadcasts.ownStations.first()).distinctBy { it.id }.map(broadcastItems::of)
        parentId == PODCASTS_ID -> (broadcasts.latestEpisodes.first() + broadcasts.downloads.first()).distinctBy { it.episode.id }.map(broadcastItems::of)
        parentId == ALBUMS_ID -> libraryRepository.albums.first().map { album ->
            browsableItem(
                id = "$PREFIX_ALBUM${album.id}",
                title = album.name,
                subtitle = album.artist,
                artworkUri = CarCovers.uriOf(album.albumArtUri),
                mediaType = MediaMetadata.MEDIA_TYPE_ALBUM
            )
        }
        parentId == ARTISTS_ID -> libraryRepository.artists.first().map { artist ->
            browsableItem(
                id = "$PREFIX_ARTIST${artist.name}",
                title = artist.name,
                subtitle = strings.plural(R.plurals.songs, artist.trackCount),
                artworkUri = CarCovers.uriOf(artist.sampleArtUri),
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
        parentId == PLAYLISTS_ID -> listOf(
            browsableItem(FAVORITES_ID, strings.get(R.string.tab_favorites), MediaMetadata.MEDIA_TYPE_PLAYLIST)
        ) + libraryRepository.playlists.first().map { playlist ->
            browsableItem(
                id = "$PREFIX_PLAYLIST${playlist.id}",
                title = playlist.name,
                subtitle = strings.plural(R.plurals.songs, playlist.trackCount),
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST
            )
        }
        else -> tracksOf(parentId).map { listedTrack(it, parentId) }
    }

    private suspend fun tracksOf(listId: String): List<Track> = when {
        listId == SONGS_ID -> libraryRepository.getAllTracksOnce()
        listId == FAVORITES_ID -> libraryRepository.favorites.first()
        listId.startsWith(PREFIX_ALBUM) -> listId.removePrefix(PREFIX_ALBUM).toLongOrNull()
            ?.let { libraryRepository.observeTracksByAlbum(it).first() }.orEmpty()
        listId.startsWith(PREFIX_ARTIST) ->
            libraryRepository.observeTracksByArtist(listId.removePrefix(PREFIX_ARTIST)).first()
        listId.startsWith(PREFIX_GENRE) ->
            libraryRepository.observeTracksByGenre(listId.removePrefix(PREFIX_GENRE)).first()
        listId.startsWith(PREFIX_FOLDER) ->
            libraryRepository.observeTracksByFolder(listId.removePrefix(PREFIX_FOLDER)).first()
        listId.startsWith(PREFIX_PLAYLIST) -> listId.removePrefix(PREFIX_PLAYLIST).toLongOrNull()
            ?.let { libraryRepository.getTracksInPlaylistOnce(it) }.orEmpty()
        listId.startsWith(PREFIX_SEARCH) -> searchTracks(listId.removePrefix(PREFIX_SEARCH))
        else -> emptyList()
    }

    private fun listedTrack(track: Track, listId: String): MediaItem =
        trackToMediaItem(track).buildUpon().setMediaId(listedTrackId(track.id, listId)).build()

    /** Songs to play and the position of the first one. */
    class Queue(val items: List<MediaItem>, val startIndex: Int)

    /**
     * The whole list of the song that was touched in the car, or what was asked for by voice.
     * Null when it is neither, like the queues that the app itself sends.
     */
    suspend fun queueFor(requested: MediaItem): Queue? = withContext(Dispatchers.Default) { findQueue(requested) }

    private suspend fun findQueue(requested: MediaItem): Queue? {
        val spoken = requested.requestMetadata.searchQuery
        if (spoken != null) {
            // "Play music", without saying which
            val tracks = if (spoken.isBlank()) libraryRepository.getAllTracksOnce().shuffled() else searchTracks(spoken)
            return Queue(tracks.map(::trackToMediaItem), 0)
        }
        val listId = extractListId(requested.mediaId) ?: return null
        val trackId = extractTrackId(requested.mediaId)
        val tracks = tracksOf(listId)
        val index = tracks.indexOfFirst { it.id == trackId }
        return if (index < 0) null else Queue(tracks.map(::trackToMediaItem), index)
    }

    suspend fun resolveMediaItems(requested: List<MediaItem>): List<MediaItem> {
        val ids = requested.filter { it.localConfiguration == null }.mapNotNull { trackIdOf(it) }
        val tracks = libraryRepository.getTracksByIds(ids).associateBy { it.id }
        return requested.mapNotNull { item ->
            // Their address is lost on the way here
            if (item.isBroadcast) return@mapNotNull item.takeIf { it.localConfiguration != null } ?: broadcastItems.find(item.mediaId)
            val trackId = trackIdOf(item)
            if (item.localConfiguration != null || trackId == null) item else tracks[trackId]?.let(::trackToMediaItem)
        }
    }

    private fun trackIdOf(item: MediaItem): Long? =
        item.mediaId.takeIf { it.startsWith(PREFIX_TRACK) }?.let(::extractTrackId)

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.Default) {
        searchTracks(query).map { listedTrack(it, "$PREFIX_SEARCH$query") }
    }

    private suspend fun searchTracks(query: String): List<Track> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        val all = libraryRepository.getAllTracksOnce()
        return SongSearch(all).find(text, MAX_SEARCH_RESULTS).ifEmpty {
            all.filter { it.genre.contains(text, ignoreCase = true) }.take(MAX_SEARCH_RESULTS)
        }
    }

    @OptIn(UnstableApi::class)
    private fun browsableItem(
        id: String,
        title: String,
        mediaType: Int,
        subtitle: String? = null,
        artworkUri: Uri? = null,
        /** Whether what is inside is shown as big covers. */
        isGrid: Boolean = false
    ): MediaItem {
        val style = if (isGrid) MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM else MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtworkUri(artworkUri)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .setExtras(bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE to style))
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)
            .build()
    }
}
