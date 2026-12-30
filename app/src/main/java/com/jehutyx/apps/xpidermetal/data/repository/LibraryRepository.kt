package com.jehutyx.apps.xpidermetal.data.repository

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import android.net.Uri
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.core.model.FolderItem
import com.jehutyx.apps.xpidermetal.core.model.Genre
import com.jehutyx.apps.xpidermetal.core.model.Playlist
import com.jehutyx.apps.xpidermetal.core.model.SafFolder
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.CollectionFavoritesDao
import com.jehutyx.apps.xpidermetal.data.db.FavoriteAlbumEntity
import com.jehutyx.apps.xpidermetal.data.db.FavoriteArtistEntity
import com.jehutyx.apps.xpidermetal.data.db.HistoryDao
import com.jehutyx.apps.xpidermetal.data.db.HistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.PlayStatsDao
import com.jehutyx.apps.xpidermetal.data.db.PlaylistDao
import com.jehutyx.apps.xpidermetal.data.db.PlaylistEntity
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import com.jehutyx.apps.xpidermetal.data.scanner.MediaStoreScanner
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinCatalogRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinLinks
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.core.util.CollectionFavorites
import com.jehutyx.apps.xpidermetal.core.util.FolderVisibility
import com.jehutyx.apps.xpidermetal.core.util.ListeningDays
import com.jehutyx.apps.xpidermetal.core.util.ListeningStats
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.data.scanner.ScanResult
import com.jehutyx.apps.xpidermetal.data.tags.CoverVersions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: HistoryDao,
    private val playStatsDao: PlayStatsDao,
    private val collectionFavoritesDao: CollectionFavoritesDao,
    private val scanner: MediaStoreScanner,
    private val safFolderManager: SafFolderManager,
    private val settingsRepository: AppSettingsRepository,
    private val jellyfinCatalog: JellyfinCatalogRepository,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val newMusicFolder: Flow<String?> get() = settingsRepository.newMusicPlace.map { it?.path }

    /** Also what the library doesn't show, which can still play from a playlist or the queue. */
    val knownTracks: Flow<List<Track>> = readKnownTracks().shared()

    /** The songs of the phone and those that are only in Jellyfin. */
    val allTracks: Flow<List<Track>> = inLibrary(knownTracks).shared()

    private fun readKnownTracks(): Flow<List<Track>> = combine(
        trackDao.observeAllTracks(),
        jellyfinCatalog.links,
        jellyfinCatalog.canPlay,
        // The address of each cover tells its version
        CoverVersions.versions
    ) { rows, links, canPlayRemote, _ ->
        val tracks = rows.mapNotNull { row ->
            if (row.id < 0 && !canPlayRemote) null else row.toDomain().withMatch(links)
        }
        val byId = tracks.associateBy { it.id }
        tracks.map { track -> links.localIds[track.id]?.let(byId::get)?.let { UnifiedLibrary.playingLocally(track, it) } ?: track }
    }.flowOn(Dispatchers.Default)

    private fun inLibrary(known: Flow<List<Track>>): Flow<List<Track>> = combine(
        known,
        jellyfinCatalog.links,
        settingsRepository.removedFolders,
        newMusicFolder
    ) { tracks, links, removed, newMusic -> UnifiedLibrary.merge(tracks, links.copies, removed, newMusic) }
        .flowOn(Dispatchers.Default)

    /**
     * Read once for everybody who looks at it. Only the latest matters, so nobody waits for a slow one, and it is
     * forgotten when nobody looks, so that it doesn't come back out of date.
     */
    private fun <T> Flow<T>.shared(): Flow<T> =
        conflate().shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    val hasJellyfin: Flow<Boolean> = jellyfinCatalog.isConnected

    val favorites: Flow<List<Track>> =
        knownTracks.map { tracks -> tracks.filter { it.isFavorite } }.withoutRemovedFolders()

    val recentHistory: Flow<List<Track>> =
        historyDao.observeRecentTracks(limit = 100).fromKnownTracks().withoutRemovedFolders()

    /** The songs of each day in which something that is still in the library was heard. */
    val historyByDay: Flow<Map<LocalDate, List<Track>>> = combine(
        historyDao.observeAll().conflate(),
        knownTracks,
        settingsRepository.removedFolders
    ) { plays, known, removed ->
        val byId = known.filter { it.isRemote || it.folderPath !in removed }.associateBy { it.id }
        ListeningDays.of(plays.map { it.trackId to it.playedAtMs }, ZoneId.systemDefault())
            .mapValues { (_, ids) -> ids.mapNotNull(byId::get) }
            .filterValues { it.isNotEmpty() }
    }.flowOn(Dispatchers.Default)

    val collectionFavorites: Flow<CollectionFavorites> = combine(
        collectionFavoritesDao.observeAlbums(),
        collectionFavoritesDao.observeArtists()
    ) { albums, artists ->
        CollectionFavorites(albums.map { Triple(it.albumId, it.name, it.artist) }, artists.map { it.name })
    }

    /** How the songs of the library have been listened to. */
    val listeningStats: Flow<ListeningStats> = combine(
        allTracks,
        playStatsDao.observeAll(),
        jellyfinCatalog.links
    ) { tracks, rows, links ->
        ListeningStats.of(tracks, rows.associate { it.trackId to it.playCount }, links.localIds)
    }.flowOn(Dispatchers.Default)

    /** Such as 2026-12. */
    val playedMonths: Flow<List<String>> = playStatsDao.observeMonths()

    /** Like [listeningStats], only of what was heard in that month. */
    fun statsOfMonth(month: String): Flow<ListeningStats> = combine(
        allTracks,
        playStatsDao.observeMonth(month),
        jellyfinCatalog.links
    ) { tracks, rows, links ->
        ListeningStats.of(tracks, rows.associate { it.trackId to it.playCount }, links.localIds)
    }.flowOn(Dispatchers.Default)

    /** How many times each song was heard in that month. */
    fun playsOfMonth(month: String): Flow<List<Pair<Track, Int>>> =
        combine(knownTracks, playStatsDao.observeMonth(month)) { known, rows ->
            val byId = known.associateBy { it.id }
            rows.mapNotNull { row -> byId[row.trackId]?.let { it to row.playCount } }
        }.flowOn(Dispatchers.Default)

    /** For [ids]. A song that is on the phone and in Jellyfin has the plays of both. */
    suspend fun getPlayCounts(ids: List<Long>): Map<Long, Int> {
        val localIds = jellyfinCatalog.links.value.localIds
        val bySong = HashMap<Long, Int>()
        playStatsDao.observeAll().first().forEach { bySong.merge(localIds[it.trackId] ?: it.trackId, it.playCount, Int::plus) }
        return ids.associateWith { bySong[localIds[it] ?: it] ?: 0 }
    }

    val playlists: Flow<List<Playlist>> =
        playlistDao.observePlaylists().map { rows ->
            rows.map { Playlist(it.id, it.name, it.createdAtMs, it.trackCount, isOfGames = it.id == PlaylistEntity.GAMES_ID) }
        }

    val safFolders: Flow<List<SafFolder>> = safFolderManager.observeSafFolders()

    val hasFullFileAccess: StateFlow<Boolean> get() = safFolderManager.hasFullAccess

    fun refreshFullFileAccess() = safFolderManager.refreshFullAccess()

    val albums: Flow<List<Album>> = allTracks.map(UnifiedLibrary::albums).flowOn(Dispatchers.Default)

    val artists: Flow<List<Artist>> = allTracks.map(UnifiedLibrary::artists).flowOn(Dispatchers.Default)

    val genres: Flow<List<Genre>> = allTracks.map(UnifiedLibrary::genres).flowOn(Dispatchers.Default)

    val folders: Flow<List<FolderItem>> = combine(allTracks, safFolders, ::foldersOf).flowOn(Dispatchers.Default)

    fun foldersOf(tracks: List<Track>, granted: List<SafFolder>): List<FolderItem> =
        tracks.filterNot { it.isRemote }.groupBy { it.folderPath }
            .map { (path, group) ->
                folderItem(path, group.size, granted).copy(coverUri = group.firstNotNullOfOrNull { it.albumArtUri })
            }
            .sortedBy { it.path.lowercase() }

    val removedFolders: Flow<List<FolderItem>> = combine(
        knownTracks,
        settingsRepository.removedFolders,
        safFolders
    ) { tracks, removed, granted ->
        val counts = tracks.filterNot { it.isRemote }.groupingBy { it.folderPath }.eachCount()
        removed.map { path -> folderItem(path, counts[path] ?: 0, granted) }
            .sortedBy { it.path.lowercase() }
    }.flowOn(Dispatchers.Default)

    private fun folderItem(path: String, trackCount: Int, granted: List<SafFolder>) = FolderItem(
        path = path,
        displayName = path.substringAfterLast('/').ifBlank { strings.get(R.string.internal_storage) },
        trackCount = trackCount,
        hasSafWriteAccess = safFolderManager.hasWriteAccessForFolder(path, granted)
    )

    private fun Track.withMatch(links: JellyfinLinks): Track =
        links.matches[id]?.let { copy(jellyfin = it) } ?: this

    /** Rows of a query with its own order, as [knownTracks] has them. */
    private fun Flow<List<TrackEntity>>.fromKnownTracks(): Flow<List<Track>> =
        combine(knownTracks) { rows, known ->
            val byId = known.associateBy { it.id }
            rows.mapNotNull { byId[it.id] }
        }.flowOn(Dispatchers.Default)

    private fun Flow<List<Track>>.withoutRemovedFolders(): Flow<List<Track>> =
        combine(this, settingsRepository.removedFolders, newMusicFolder) { tracks, removed, newMusic ->
            if (removed.isEmpty() && newMusic == null) tracks
            else tracks.filterNot { !it.isRemote && FolderVisibility.isHidden(it.folderPath, removed, newMusic) }
        }.flowOn(Dispatchers.Default)

    fun observeTracksByAlbum(albumId: Long): Flow<List<Track>> = allTracks.map { tracks ->
        tracks.filter { it.albumId == albumId }.sortedWith(UnifiedLibrary.byAlbumOrder)
    }.flowOn(Dispatchers.Default)

    fun observeTracksByArtist(artist: String): Flow<List<Track>> = allTracks.map { tracks ->
        tracks.filter { it.artist == artist }.sortedWith(UnifiedLibrary.byArtistOrder)
    }.flowOn(Dispatchers.Default)

    fun observeTracksByGenre(genre: String): Flow<List<Track>> = allTracks.map { tracks ->
        tracks.filter { it.genre == genre }
            .sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.trackNumber }))
    }.flowOn(Dispatchers.Default)

    fun observeTracksByFolder(folderPath: String): Flow<List<Track>> = allTracks.map { tracks ->
        tracks.filter { !it.isRemote && it.folderPath == folderPath }.sortedBy { it.fileName.lowercase() }
    }.flowOn(Dispatchers.Default)

    fun observeTracksInPlaylist(playlistId: Long): Flow<List<Track>> =
        playlistDao.observeTracksInPlaylist(playlistId).fromKnownTracks()

    suspend fun getAllTracksOnce(): List<Track> =
        allTracks.first()

    /** Right after a change, when [allTracks] may not have it yet. */
    suspend fun readAllTracks(): List<Track> =
        inLibrary(readKnownTracks()).first()

    /** The files of the phone, also those of folders that were taken out of the library. */
    suspend fun getLocalTracksOnce(): List<Track> = trackDao.getLocalTracksOnce().map { it.toDomain() }

    /** The files of the phone that the library shows. */
    suspend fun getLibraryFilesOnce(): List<Track> {
        val removed = settingsRepository.removedFolders.first()
        val newMusic = newMusicFolder.first()
        return getLocalTracksOnce().filterNot { FolderVisibility.isHidden(it.folderPath, removed, newMusic) }
    }

    suspend fun getTrackById(trackId: Long): Track? = getTracksByIds(listOf(trackId)).firstOrNull()

    /** In the same order, without those that no longer exist. */
    suspend fun getTracksByIds(ids: List<Long>): List<Track> {
        val links = jellyfinCatalog.links.value
        val wanted = (ids + ids.mapNotNull(links.localIds::get)).distinct()
        val found = wanted.chunked(900) // below the SQLite bind variable limit
            .flatMap { trackDao.getTracksByIds(it) }
            .associate { it.id to it.toDomain().withMatch(links) }
        return ids.mapNotNull { id ->
            val track = found[id] ?: return@mapNotNull null
            links.localIds[id]?.let(found::get)?.let { UnifiedLibrary.playingLocally(track, it) } ?: track
        }
    }

    suspend fun getTracksInPlaylistOnce(playlistId: Long): List<Track> =
        observeTracksInPlaylist(playlistId).first()

    /** With [isThorough] it also looks for songs that Android has not noticed. */
    suspend fun scanLibrary(isThorough: Boolean = false): ScanResult = scanner.scanLibrary(isThorough)

    suspend fun <T> whileMovingFiles(block: suspend () -> T): T = scanner.whileMovingFiles(block)

    suspend fun scanIfChanged() {
        scanner.scanIfChanged()
    }

    suspend fun toggleFavorite(trackId: Long, currentlyFavorite: Boolean) {
        trackDao.setFavorite(trackId, !currentlyFavorite)
    }

    suspend fun toggleFavorite(album: Album) {
        if (album.isFavorite) {
            collectionFavoritesDao.removeAlbum(album.id, album.name, album.artist)
        } else {
            collectionFavoritesDao.addAlbum(FavoriteAlbumEntity(album.id, album.name, album.artist))
        }
    }

    suspend fun toggleFavorite(artist: Artist) {
        if (artist.isFavorite) {
            collectionFavoritesDao.removeArtist(artist.name)
        } else {
            collectionFavoritesDao.addArtist(FavoriteArtistEntity(artist.name))
        }
    }

    /** For the statistics, once it has been listened to for long enough. The history asks for more: see [recordPlay]. */
    suspend fun countPlay(trackId: Long) {
        playStatsDao.countPlay(trackId, System.currentTimeMillis())
    }

    suspend fun getLastPlayed(): Track? = recentHistory.first().firstOrNull()

    /** For the history, once half of it has been heard. */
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

    /** With the songs in that order. The name gets a number if there is another one with it. Returns the name. */
    suspend fun createPlaylist(name: String, tracks: List<Track>): String {
        val taken = playlists.first().mapTo(HashSet()) { it.name.lowercase() }
        val free = generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { it.lowercase() !in taken }
        playlistDao.createPlaylist(free, tracks.map { it.id })
        return free
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        playlistDao.addTrackToPlaylist(playlistId, trackId)
    }

    /** [earlier] are the songs that were played in the game before, for the first time that its playlist is made. */
    suspend fun addPlayedInGame(trackId: Long, earlier: List<Long>) = playlistDao.addPlayedInGame(trackId, earlier)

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
