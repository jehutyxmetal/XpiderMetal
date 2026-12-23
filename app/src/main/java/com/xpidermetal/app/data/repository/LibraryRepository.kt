package com.xpidermetal.app.data.repository

import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import android.net.Uri
import com.xpidermetal.app.core.model.Album
import com.xpidermetal.app.core.model.Artist
import com.xpidermetal.app.core.model.FolderItem
import com.xpidermetal.app.core.model.Genre
import com.xpidermetal.app.core.model.Playlist
import com.xpidermetal.app.core.model.SafFolder
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.data.db.HistoryDao
import com.xpidermetal.app.data.db.HistoryEntity
import com.xpidermetal.app.data.db.PlaylistDao
import com.xpidermetal.app.data.db.PlaylistEntity
import com.xpidermetal.app.data.db.TrackDao
import com.xpidermetal.app.data.scanner.MediaStoreScanner
import com.xpidermetal.app.data.scanner.SafFolderManager
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.core.util.FolderVisibility
import com.xpidermetal.app.data.scanner.ScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: HistoryDao,
    private val scanner: MediaStoreScanner,
    private val safFolderManager: SafFolderManager,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings
) {
    /** Also the tracks in removed folders, which can still play from a playlist or the queue. */
    val allTracksOnDevice: Flow<List<Track>> =
        trackDao.observeAllTracks().map { list -> list.map { it.toDomain() } }

    val allTracks: Flow<List<Track>> = allTracksOnDevice.withoutRemovedFolders()

    val favorites: Flow<List<Track>> =
        trackDao.observeFavorites().map { list -> list.map { it.toDomain() } }.withoutRemovedFolders()

    val recentHistory: Flow<List<Track>> =
        historyDao.observeRecentTracks(limit = 100).map { list -> list.map { it.toDomain() } }.withoutRemovedFolders()

    val playlists: Flow<List<Playlist>> =
        playlistDao.observePlaylists().map { rows ->
            rows.map { Playlist(it.id, it.name, it.createdAtMs, it.trackCount) }
        }

    val safFolders: Flow<List<SafFolder>> = safFolderManager.observeSafFolders()

    val albums: Flow<List<Album>> = allTracks.map { tracks ->
        tracks.groupBy { it.albumId }
            .map { (albumId, group) ->
                val first = group.first()
                Album(
                    id = albumId,
                    name = first.album,
                    artist = first.artist,
                    albumArtUri = first.albumArtUri,
                    year = group.maxOfOrNull { it.year } ?: 0,
                    trackCount = group.size,
                    syncedCount = group.count { it.lyricsStatus.isSynced }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val artists: Flow<List<Artist>> = allTracks.map { tracks ->
        tracks.groupBy { it.artist }
            .map { (artistName, group) ->
                Artist(
                    name = artistName,
                    albumCount = group.map { it.albumId }.distinct().size,
                    trackCount = group.size,
                    sampleArtUri = group.firstOrNull()?.albumArtUri
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val genres: Flow<List<Genre>> = allTracks.map { tracks ->
        tracks.groupBy { it.genre }
            .map { (genreName, group) ->
                Genre(name = genreName, trackCount = group.size)
            }
            .sortedByDescending { it.trackCount }
    }

    val folders: Flow<List<FolderItem>> = combine(allTracks, safFolders) { tracks, granted ->
        tracks.groupBy { it.folderPath }
            .map { (path, group) -> folderItem(path, group.size, granted) }
            .sortedBy { it.path.lowercase() }
    }

    val removedFolders: Flow<List<FolderItem>> = combine(
        allTracksOnDevice,
        settingsRepository.removedFolders,
        safFolders
    ) { tracks, removed, granted ->
        val counts = tracks.groupingBy { it.folderPath }.eachCount()
        removed.map { path -> folderItem(path, counts[path] ?: 0, granted) }
            .sortedBy { it.path.lowercase() }
    }

    private fun folderItem(path: String, trackCount: Int, granted: List<SafFolder>) = FolderItem(
        path = path,
        displayName = path.substringAfterLast('/').ifBlank { strings.get(R.string.internal_storage) },
        trackCount = trackCount,
        hasSafWriteAccess = safFolderManager.hasWriteAccessForFolder(path, granted)
    )

    private fun Flow<List<Track>>.withoutRemovedFolders(): Flow<List<Track>> =
        combine(settingsRepository.removedFolders) { tracks, removed ->
            if (removed.isEmpty()) tracks else tracks.filterNot { it.folderPath in removed }
        }

    fun observeTracksByAlbum(albumId: Long): Flow<List<Track>> =
        trackDao.observeTracksByAlbum(albumId).map { list -> list.map { it.toDomain() } }

    fun observeTracksByArtist(artist: String): Flow<List<Track>> =
        trackDao.observeTracksByArtist(artist).map { list -> list.map { it.toDomain() } }

    fun observeTracksByGenre(genre: String): Flow<List<Track>> =
        trackDao.observeTracksByGenre(genre).map { list -> list.map { it.toDomain() } }

    fun observeTracksByFolder(folderPath: String): Flow<List<Track>> =
        trackDao.observeTracksByFolder(folderPath).map { list -> list.map { it.toDomain() } }

    fun observeTracksInPlaylist(playlistId: Long): Flow<List<Track>> =
        playlistDao.observeTracksInPlaylist(playlistId).map { list -> list.map { it.toDomain() } }

    suspend fun getAllTracksOnce(): List<Track> =
        allTracks.first()

    suspend fun getTrackById(trackId: Long): Track? =
        trackDao.getTrackById(trackId)?.toDomain()

    suspend fun getTracksInPlaylistOnce(playlistId: Long): List<Track> =
        playlistDao.getTracksInPlaylistOnce(playlistId).map { it.toDomain() }

    suspend fun scanLibrary(): ScanResult = scanner.scanLibrary()

    suspend fun toggleFavorite(trackId: Long, currentlyFavorite: Boolean) {
        trackDao.setFavorite(trackId, !currentlyFavorite)
    }

    suspend fun recordPlay(trackId: Long) {
        historyDao.recordPlay(HistoryEntity(trackId = trackId))
    }

    /**
     * The tracks that already came up in this round of the shuffle. Once that is the whole library, a
     * new round begins.
     */
    suspend fun getHeardInShuffleRound(): Set<Long> {
        val heard = historyDao.getTrackIdsPlayedSince(settingsRepository.getShuffleRoundStart()).toSet()
        if (heard.isEmpty() || allTracks.first().any { it.id !in heard }) return heard
        settingsRepository.setShuffleRoundStart(System.currentTimeMillis())
        return emptySet()
    }

    suspend fun clearHistory() {
        historyDao.clearHistory()
    }

    suspend fun createPlaylist(name: String): Long =
        playlistDao.insertPlaylist(PlaylistEntity(name = name.trim()))

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        playlistDao.addTrackToPlaylist(playlistId, trackId)
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun addSafFolder(treeUri: Uri): SafFolder? =
        safFolderManager.persistTreeGrant(treeUri)?.also { folder ->
            val root = SafFolderManager.normalizePath(folder.relativePathHint)
            settingsRepository.updateRemovedFolders { FolderVisibility.afterAdding(root, it) }
        }

    /** Takes a folder out of the library. The files and the permission to write in it stay as they are. */
    suspend fun removeFolder(path: String) {
        settingsRepository.updateRemovedFolders { it + path }
    }

    suspend fun restoreFolder(path: String) {
        settingsRepository.updateRemovedFolders { it - path }
    }

    suspend fun removeSafFolder(treeUri: String) {
        safFolderManager.revokeTreeGrant(treeUri)
    }
}
