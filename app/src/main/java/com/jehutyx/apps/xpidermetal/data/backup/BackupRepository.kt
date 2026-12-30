package com.jehutyx.apps.xpidermetal.data.backup

import com.jehutyx.apps.xpidermetal.data.db.PlaylistEntity
import com.jehutyx.apps.xpidermetal.data.db.FavoriteArtistEntity
import com.jehutyx.apps.xpidermetal.data.db.FavoriteAlbumEntity
import com.jehutyx.apps.xpidermetal.data.db.VisCommentEntity
import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadEntity
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.SongSkipEntity
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.room.withTransaction
import com.jehutyx.apps.xpidermetal.data.db.HistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.MonthlyPlaysEntity
import com.jehutyx.apps.xpidermetal.data.db.PlayStatEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepSessionEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepSongEntity
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import com.jehutyx.apps.xpidermetal.data.db.VisSongEntity
import com.jehutyx.apps.xpidermetal.data.db.XpiderDatabase
import com.jehutyx.apps.xpidermetal.core.model.OwnBuild
import com.jehutyx.apps.xpidermetal.data.prefs.OWN_BUILDS_KEY
import com.jehutyx.apps.xpidermetal.data.prefs.Secret
import com.jehutyx.apps.xpidermetal.data.prefs.SecretStore
import com.jehutyx.apps.xpidermetal.data.prefs.settingsDataStore
import com.jehutyx.apps.xpidermetal.data.profile.UserProfileRepository
import com.jehutyx.apps.xpidermetal.data.update.AppUpdater
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What to do with each part of a backup. */
data class BackupParts(
    val settings: Boolean = true,
    val history: Boolean = true,
    val keys: Boolean = false,
    /** The favorites and the playlists. */
    val lists: Boolean = true
) {
    val isEmpty: Boolean get() = !settings && !history && !keys && !lists
}

/**
 * @param missingSongs those that are not in this phone
 * @param needsJellyfin whether some favorites or songs of playlists are only in the server, whose songs are not here yet
 */
data class RestoreResult(val missingSongs: Int, val needsJellyfin: Boolean = false)

/** Saves and brings back the settings, the history, the favorites, the playlists and, only if asked for, the keys of the AIs. */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: XpiderDatabase,
    private val secretStore: SecretStore
) {
    private val broadcasts = BroadcastBackup(db)
    private val profiles = UserProfileRepository(context)

    /** Everything is encrypted with [password]: the history and the settings also tell about the user. */
    @Throws(IOException::class)
    suspend fun write(uri: Uri, parts: BackupParts, password: String) = withContext(Dispatchers.IO) {
        val backup = create(parts, password)
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Nothing to write to")
        output.use { it.write(backup.encode().toByteArray()) }
    }

    suspend fun create(parts: BackupParts, password: String): BackupFile = withContext(Dispatchers.Default) {
        val content = BackupContent(
            settings = if (parts.settings) readSettings() else null,
            history = if (parts.history) readHistory() else null,
            lists = if (parts.lists) readLists() else null,
            removedSongs = if (parts.settings) RemovedFolders.songsToSave(removedFolders(), localSongs()) else emptyList(),
            games = if (parts.settings) readGames() else null,
            photo = if (parts.settings) profiles.photoToSave() else null,
            keys = if (parts.keys) readKeys() else null
        )
        BackupFile.seal(content, password, System.currentTimeMillis())
    }

    suspend fun hasAiKeys(): Boolean = readKeys().isNotEmpty()

    /** Null if the file is not a backup. */
    @Throws(IOException::class)
    suspend fun read(uri: Uri): BackupFile? = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read from")
        val bytes = input.use {
            val all = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                all.write(buffer, 0, count)
                // Any file can be chosen, also a film
                if (all.size() > MAX_BYTES) return@withContext null
            }
            all.toByteArray()
        }
        BackupFile.decode(String(bytes))
    }

    /** What is inside [backup], or null if the [password] is not the right one. */
    suspend fun unlock(backup: BackupFile, password: String): BackupContent? =
        withContext(Dispatchers.Default) { backup.open(password) }

    /**
     * The settings become those of [backup]. The history, the favorites, the playlists and the best of the games are put together with those that
     * are here, and doing it twice changes nothing.
     */
    suspend fun restore(backup: BackupContent, parts: BackupParts): RestoreResult {
        // One can be in both parts
        val missing = HashSet<BackupSong>()
        if (parts.history) backup.history?.let { missing += addHistory(it) }
        if (parts.lists) backup.lists?.let { missing += addLists(it) }
        if (parts.keys) {
            AI_KEYS.forEach { secret -> backup.keys?.get(secret.name)?.let { secretStore.set(secret, it) } }
        }
        if (parts.settings) backup.games?.let { missing += addGames(it) }
        if (parts.settings) backup.games?.autoSolves?.let { saved ->
            val key = intPreferencesKey(PUZZLE_AUTO_SOLVES)
            context.settingsDataStore.edit { it[key] = maxOf(it[key] ?: 0, saved) }
        }
        if (parts.settings) backup.photo?.let { profiles.restorePhoto(it) }
        // The last one: another language opens the screen again
        if (parts.settings) backup.settings?.let { replaceSettings(adaptFolders(it, backup.removedSongs)) }
        return RestoreResult(missing.count { it.id >= 0L }, needsJellyfin = missing.any { it.id < 0L })
    }

    private suspend fun localSongs(): List<BackupSong> = db.trackDao().getLocalTracksOnce().map { it.toBackup() }

    private suspend fun removedFolders(): Set<String> =
        context.settingsDataStore.data.first()[stringSetPreferencesKey(REMOVED_FOLDERS)].orEmpty()

    private suspend fun adaptFolders(settings: Map<String, BackupValue>, songs: List<BackupSong>): Map<String, BackupValue> {
        val removed = settings[REMOVED_FOLDERS]?.texts.orEmpty()
        if (removed.isEmpty()) return settings
        return settings + (REMOVED_FOLDERS to settings.getValue(REMOVED_FOLDERS).copy(texts = RemovedFolders.adapt(removed, songs, localSongs())))
    }

    private suspend fun readKeys(): Map<String, String> {
        val secrets = secretStore.secrets.first()
        return AI_KEYS.mapNotNull { secret -> secrets[secret]?.takeIf { it.isNotBlank() }?.let { secret.name to it } }.toMap()
    }

    private suspend fun readSettings(): Map<String, BackupValue> = buildMap {
        context.settingsDataStore.data.first().asMap().forEach { (key, value) ->
            if (belongsInBackup(key.name)) BackupValue.of(value)?.let { put(key.name, it) }
        }
    }

    private suspend fun replaceSettings(settings: Map<String, BackupValue>) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs.asMap()
            val ownBuilds = stringPreferencesKey(OWN_BUILDS_KEY)
            val buildsHere = OwnBuild.decode(prefs[ownBuilds])
            val saved = settings.filterKeys(::belongsInBackup).mapNotNull { (name, saved) -> saved.value()?.let { name to it } }.toMap()
            // One of another type can't be read, and the app would not open again
            val readable = saved.filter { (name, value) ->
                val old = current.entries.find { it.key.name == name }?.value ?: return@filter true
                BackupValue.of(old)?.type == BackupValue.of(value)?.type
            }
            // What the backup doesn't have was then as it comes
            current.keys.filter { belongsInBackup(it.name) && it.name !in saved }.forEach { prefs.remove(it) }
            readable.forEach { (name, value) -> prefs += pairOf(name, value) ?: return@forEach }
            // Unlike the rest, these took work to make
            if (buildsHere.isNotEmpty()) prefs[ownBuilds] = OwnBuild.encode(OwnBuild.merge(buildsHere, OwnBuild.decode(prefs[ownBuilds])))
        }
    }

    private fun pairOf(name: String, value: Any): Preferences.Pair<*>? = when (value) {
        is Boolean -> booleanPreferencesKey(name) to value
        is Int -> intPreferencesKey(name) to value
        is Long -> longPreferencesKey(name) to value
        is Float -> floatPreferencesKey(name) to value
        is Double -> doublePreferencesKey(name) to value
        is String -> stringPreferencesKey(name) to value
        is Set<*> -> stringSetPreferencesKey(name) to value.filterIsInstance<String>().toSet()
        else -> null
    }

    /** Not what only makes sense in this phone, and never a key as plain text. */
    private fun belongsInBackup(name: String): Boolean =
        name !in ONLY_HERE && !name.startsWith("gemini_usage_") && Secret.entries.none { it.key.name == name }

    private suspend fun readHistory(): BackupHistory = db.withTransaction {
        val plays = db.historyDao().observeAll().first()
        val stats = db.playStatsDao().observeAll().first()
        val months = db.playStatsDao().getAllMonths()
        val sessions = db.sleepDao().observeSessions().first()
        val sleepSongs = db.sleepDao().observeSongs().first()
        val vis = db.visDao().observeAll().first()
        val comments = db.visDao().observeComments().first()
        val skips = db.songSkipDao().observeAll().first()

        val ids = listOf(
            plays.map { it.trackId }, stats.map { it.trackId }, months.map { it.trackId }, sleepSongs.map { it.trackId },
            vis.map { it.trackId }, comments.map { it.trackId }, skips.map { it.trackId }
        ).flatten().distinct()
        val known = ids.chunked(900).flatMap { db.trackDao().getTracksByIds(it) }.associateBy { it.id }
        val songs = ids.mapNotNull { id -> known[id]?.toBackup() ?: BackupSong(id).takeIf { id < 0L } }
        val indexOf = songs.withIndex().associate { (index, song) -> song.id to index }
        val songsOfSleep = sleepSongs.groupBy { it.sessionMs }
        BackupHistory(
            songs = songs,
            plays = plays.mapNotNull { play -> indexOf[play.trackId]?.let { BackupPlay(it, play.playedAtMs) } },
            stats = stats.mapNotNull { stat -> indexOf[stat.trackId]?.let { BackupStat(it, stat.playCount, stat.lastPlayedAtMs) } },
            months = months.mapNotNull { row -> indexOf[row.trackId]?.let { BackupMonth(row.month, it, row.playCount) } },
            sleep = sessions.map { row ->
                BackupSleep(
                    row.startedAtMs, row.endedAtMs, row.listenedMs, row.plannedMs, row.plannedTracks, row.finishesSong, row.isComplete,
                    songsOfSleep[row.startedAtMs].orEmpty().sortedBy { it.position }.mapNotNull { indexOf[it.trackId] }
                )
            },
            vis = vis.mapNotNull { song -> indexOf[song.trackId]?.let { BackupVis(it, song.addedAtMs) } },
            visComments = comments.mapNotNull { row -> indexOf[row.trackId]?.let { BackupVisComment(it, row.text, row.updatedAtMs) } },
            skips = skips.mapNotNull { row -> indexOf[row.trackId]?.let { BackupSkip(it, row.skipCount, row.streak, row.lastSkippedAtMs, row.isKept) } },
            youTube = db.youTubeDownloadDao().observeAll().first().map {
                BackupYouTube(it.videoId, it.isVideo, it.downloadedAtMs, it.title, it.channel, it.quality, it.sizeBytes)
            },
            broadcasts = broadcasts.readHistory()
        )
    }

    private suspend fun readLists(): BackupLists = db.withTransaction {
        val favorites = db.trackDao().observeFavorites().first()
        val playlists = db.playlistDao().observePlaylists().first().map { it to db.playlistDao().getTracksInPlaylistOnce(it.id) }
        val songs = (favorites + playlists.flatMap { it.second }).distinctBy { it.id }
        val indexOf = songs.withIndex().associate { (index, song) -> song.id to index }
        BackupLists(
            songs = songs.map { it.toBackup() },
            favorites = favorites.map { indexOf.getValue(it.id) },
            albums = db.collectionFavoritesDao().observeAlbums().first().map { BackupAlbum(it.albumId, it.name, it.artist, it.addedAtMs) },
            artists = db.collectionFavoritesDao().observeArtists().first().map { BackupArtist(it.name, it.addedAtMs) },
            playlists = playlists.map { (list, tracks) -> BackupPlaylist(list.name, list.createdAtMs, tracks.map { indexOf.getValue(it.id) }) },
            stations = broadcasts.readStations(),
            podcasts = broadcasts.readPodcasts()
        )
    }

    /** Returns the songs that are not in this phone. */
    private suspend fun addLists(lists: BackupLists): List<BackupSong> = db.withTransaction {
        val finder = SongFinder(localSongs())
        val found = lists.songs.map(finder::find)
        // Unlike in the history, a song of Jellyfin has to be here already
        val known = found.filterNotNull().distinct().chunked(900).flatMap { db.trackDao().getTracksByIds(it) }.mapTo(HashSet()) { it.id }
        val ids = found.map { id -> id?.takeIf { it in known } }
        fun idsOf(songs: List<Int>): List<Long> = songs.mapNotNull(ids::getOrNull).distinct()

        idsOf(lists.favorites).forEach { db.trackDao().setFavorite(it, true) }
        addAlbums(lists.albums)
        val favoritesDao = db.collectionFavoritesDao()
        val artists = favoritesDao.observeArtists().first().mapTo(HashSet()) { it.name }
        lists.artists.filter { artists.add(it.name) }.forEach { favoritesDao.addArtist(FavoriteArtistEntity(it.name, it.addedAtMs)) }

        val playlistDao = db.playlistDao()
        // Before looking for it, so that it isn't taken for one of the user with the same name
        if (lists.playlists.any { it.createdAtMs == PlaylistEntity.GAMES_CREATED_MS }) playlistDao.insertIfMissing(PlaylistEntity.ofGames())
        val here = playlistDao.observePlaylists().first().map { BackupPlaylist.Here(it.id, it.name, it.createdAtMs) }
        lists.playlists.zip(BackupPlaylist.match(lists.playlists, here)).forEach { (saved, match) ->
            val id = match ?: playlistDao.insertPlaylist(PlaylistEntity(name = saved.name, createdAtMs = saved.createdAtMs))
            val inside = playlistDao.getTracksInPlaylistOnce(id).mapTo(HashSet()) { it.id }
            idsOf(saved.songs).filter(inside::add).forEach { playlistDao.addTrackToPlaylist(id, it) }
        }
        broadcasts.addStations(lists.stations)
        broadcasts.addPodcasts(lists.podcasts, isSubscribed = true)
        lists.songs.filterIndexed { index, _ -> ids[index] == null }
    }

    /** Android gives the albums other ids in another phone, where the saved one can be that of another album. */
    private suspend fun addAlbums(albums: List<BackupAlbum>) {
        if (albums.isEmpty()) return
        val dao = db.collectionFavoritesDao()
        val marked = dao.observeAlbums().first().mapTo(HashSet()) { albumKey(it.name, it.artist) }
        val finder = albumFinder()
        albums.filter { marked.add(albumKey(it.name, it.artist)) }.forEach { album ->
            dao.addAlbum(FavoriteAlbumEntity(finder.idOf(album.id, album.name, album.artist), album.name, album.artist, album.addedAtMs))
        }
    }

    private fun albumKey(name: String, artist: String) = "${name.lowercase()}\n${artist.lowercase()}"

    private suspend fun albumFinder() = AlbumFinder(
        // With the artist of each song: that of a compilation is the one of its first song, which can be another one here
        db.trackDao().getLocalTracksOnce().associate { albumKey(it.album, it.artist) to it.albumId }
    )

    private inner class AlbumFinder(private val inLibrary: Map<String, Long>) {
        /** Those of Jellyfin are always the same. One that is not here is known by its name if it comes later. */
        fun idOf(savedId: Long, name: String, artist: String): Long {
            val key = albumKey(name, artist)
            return savedId.takeIf { it < 0L } ?: inLibrary[key] ?: ("backup/$key".hashCode().toLong() or Long.MIN_VALUE)
        }
    }

    private suspend fun readGames(): BackupGames = db.withTransaction {
        val scores = db.gameRecordDao().observeGames().first()
        val known = scores.map { it.trackId }.distinct().chunked(900).flatMap { db.trackDao().getTracksByIds(it) }
        val indexOf = known.withIndex().associate { (index, song) -> song.id to index }
        BackupGames(
            songs = known.map { it.toBackup() },
            scores = scores.mapNotNull { row ->
                indexOf[row.trackId]?.let { BackupScore(it, row.level, row.score, row.accuracy, row.bestCombo, row.playedAtMs) }
            },
            puzzles = db.gameRecordDao().observePuzzles().first().map {
                BackupPuzzle(it.albumId, it.album, it.artist, it.size, it.timeMs, it.moves, it.playedAtMs)
            },
            autoSolves = context.settingsDataStore.data.first()[intPreferencesKey(PUZZLE_AUTO_SOLVES)] ?: 0
        )
    }

    /** The best of both stays. Returns the songs that are not in this phone. */
    private suspend fun addGames(games: BackupGames): List<BackupSong> = db.withTransaction {
        val dao = db.gameRecordDao()
        val finder = SongFinder(localSongs())
        val ids = games.songs.map(finder::find)
        games.scores.forEach { row ->
            ids.getOrNull(row.song)?.let { dao.saveGame(GameRecordEntity(it, row.level, row.score, row.accuracy, row.combo, row.atMs)) }
        }
        if (games.puzzles.isNotEmpty()) {
            val albums = albumFinder()
            games.puzzles.forEach { row ->
                val id = albums.idOf(row.albumId, row.album, row.artist)
                dao.savePuzzle(PuzzleRecordEntity(id, row.size, row.album, row.artist, row.timeMs, row.moves, row.atMs))
            }
        }
        games.songs.filterIndexed { index, _ -> ids[index] == null }
    }

    /** Returns the songs that are not in this phone. */
    private suspend fun addHistory(history: BackupHistory): List<BackupSong> = db.withTransaction {
        val finder = SongFinder(localSongs())
        val ids = history.songs.map(finder::find)
        fun idOf(song: Int): Long? = ids.getOrNull(song)

        val historyDao = db.historyDao()
        val known = historyDao.observeAll().first().mapTo(HashSet()) { it.trackId to it.playedAtMs }
        val plays = history.plays.mapNotNull { play -> idOf(play.song)?.let { it to play.atMs } }.filter { known.add(it) }
        historyDao.addPlays(plays.map { (id, atMs) -> HistoryEntity(trackId = id, playedAtMs = atMs) })

        // The highest one of both: adding them would count twice what is in both
        val statsDao = db.playStatsDao()
        val stats = statsDao.observeAll().first().associateBy { it.trackId }
        val savedStats = history.stats.mapNotNull { stat -> idOf(stat.song)?.let { PlayStatEntity(it, stat.count, stat.lastMs) } }
            .groupingBy { it.trackId }
            .reduce { _, all, stat ->
                all.copy(playCount = all.playCount + stat.playCount, lastPlayedAtMs = maxOf(all.lastPlayedAtMs, stat.lastPlayedAtMs))
            }
        statsDao.saveStats(savedStats.values.map { saved ->
            val here = stats[saved.trackId] ?: return@map saved
            saved.copy(
                playCount = maxOf(saved.playCount, here.playCount),
                lastPlayedAtMs = maxOf(saved.lastPlayedAtMs, here.lastPlayedAtMs)
            )
        })
        val months = statsDao.getAllMonths().associateBy { it.month to it.trackId }
        val savedMonths = history.months.mapNotNull { row -> idOf(row.song)?.let { MonthlyPlaysEntity(row.month, it, row.count) } }
            .groupingBy { it.month to it.trackId }
            .reduce { _, all, row -> all.copy(playCount = all.playCount + row.playCount) }
        statsDao.saveMonths(savedMonths.map { (key, saved) ->
            saved.copy(playCount = maxOf(saved.playCount, months[key]?.playCount ?: 0))
        })

        val sleepDao = db.sleepDao()
        val sessions = sleepDao.observeSessions().first().mapTo(HashSet()) { it.startedAtMs }
        history.sleep.filter { sessions.add(it.startedAtMs) }.forEach { row ->
            sleepDao.saveSession(
                SleepSessionEntity(
                    row.startedAtMs, row.endedAtMs, row.listenedMs, row.plannedMs, row.plannedTracks, row.finishesSong, row.isComplete
                )
            )
            sleepDao.addSongs(row.songs.mapNotNull(::idOf).mapIndexed { index, id -> SleepSongEntity(row.startedAtMs, index, id) })
        }
        db.visDao().add(history.vis.mapNotNull { row -> idOf(row.song)?.let { VisSongEntity(it, row.addedAtMs) } })
        // The last one that was written stays
        val commentsHere = db.visDao().observeComments().first().associateBy { it.trackId }
        db.visDao().saveComments(
            history.visComments.mapNotNull { row -> idOf(row.song)?.let { VisCommentEntity(it, row.text, row.atMs) } }
                .groupBy { it.trackId }.values.map { rows -> rows.maxBy { it.updatedAtMs } }
                .filter { it.updatedAtMs > (commentsHere[it.trackId]?.updatedAtMs ?: 0L) }
        )
        // As with the plays, the highest one of both
        val skipDao = db.songSkipDao()
        val skipsHere = skipDao.observeAll().first().associateBy { it.trackId }
        val savedSkips = history.skips.mapNotNull { row -> idOf(row.song)?.let { SongSkipEntity(it, row.count, row.streak, row.lastMs, row.isKept) } }
            .groupingBy { it.trackId }
            .reduce { _, all, row -> all.copy(skipCount = all.skipCount + row.skipCount, isKept = all.isKept || row.isKept) }
        skipDao.save(savedSkips.values.map { saved ->
            val here = skipsHere[saved.trackId] ?: return@map saved
            saved.copy(
                skipCount = maxOf(saved.skipCount, here.skipCount),
                // They can't be put together: the last one knows
                streak = if (here.lastSkippedAtMs >= saved.lastSkippedAtMs) here.streak else saved.streak,
                lastSkippedAtMs = maxOf(saved.lastSkippedAtMs, here.lastSkippedAtMs),
                isKept = saved.isKept || here.isKept
            )
        })
        db.youTubeDownloadDao().add(
            history.youTube.map { YouTubeDownloadEntity(it.id, it.isVideo, it.atMs, it.title, it.channel, it.quality, it.sizeBytes) }
        )
        broadcasts.addHistory(history.broadcasts)
        history.songs.filterIndexed { index, _ -> ids[index] == null }
    }

    private fun TrackEntity.toBackup() = BackupSong(id, folderPath, fileName, title, artist, album, durationMs)

    private companion object {
        val AI_KEYS = listOf(Secret.GEMINI_API_KEY, Secret.OPENAI_API_KEY, Secret.WHISPERX_AUTH_TOKEN, Secret.LOCAL_AI_KEY, Secret.LOCAL_IMAGE_KEY)
        val ONLY_HERE = setOf("file_access_asked", "welcome_seen", "drive_backup_file", "drive_backup_ms", "shuffle_round_start_ms", "youtube_folder", "ytdlp_checked_ms", "puzzle_saved", PUZZLE_AUTO_SOLVES,
            "new_music_place", "new_music_destination",
            // The photo goes apart
            UserProfileRepository.PHOTO_KEY,
            // It depends on the plan of each phone
            "broadcast_data_accepted") + AppUpdater.ONLY_HERE
        /** It goes with the games, so that a lower one never takes its place. */
        const val PUZZLE_AUTO_SOLVES = "puzzle_auto_solves"
        const val REMOVED_FOLDERS = "removed_folders"
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
