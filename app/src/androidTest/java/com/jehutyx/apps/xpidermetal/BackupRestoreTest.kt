package com.jehutyx.apps.xpidermetal

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.core.model.OwnBuild
import com.jehutyx.apps.xpidermetal.core.model.PresetBuild
import com.jehutyx.apps.xpidermetal.data.backup.BackupFile
import com.jehutyx.apps.xpidermetal.data.backup.BackupParts
import com.jehutyx.apps.xpidermetal.data.backup.BackupRepository
import com.jehutyx.apps.xpidermetal.data.backup.RestoreResult
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.BroadcastSongEntity
import com.jehutyx.apps.xpidermetal.data.db.FavoriteAlbumEntity
import com.jehutyx.apps.xpidermetal.data.db.FavoriteArtistEntity
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.HistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.PlaylistEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEpisodeEntity
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepSessionEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepSongEntity
import com.jehutyx.apps.xpidermetal.data.db.SongSkipEntity
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import com.jehutyx.apps.xpidermetal.data.db.VisCommentEntity
import com.jehutyx.apps.xpidermetal.data.db.VisSongEntity
import com.jehutyx.apps.xpidermetal.data.db.XpiderDatabase
import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadEntity
import com.jehutyx.apps.xpidermetal.data.prefs.Secret
import com.jehutyx.apps.xpidermetal.data.prefs.SecretStore
import com.jehutyx.apps.xpidermetal.data.prefs.settingsDataStore
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.profile.UserProfile
import com.jehutyx.apps.xpidermetal.data.profile.UserProfileRepository
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    private companion object {
        const val PASSWORD = "a good password"
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val old = Room.inMemoryDatabaseBuilder(context, XpiderDatabase::class.java).build()
    private val new = Room.inMemoryDatabaseBuilder(context, XpiderDatabase::class.java).build()

    @After
    fun close() {
        old.close()
        new.close()
    }

    private fun track(id: Long, title: String) = TrackEntity(
        id = id, contentUri = "content://$id", title = title, artist = "A", album = "B", albumId = 1,
        albumArtUri = null, genre = "Metal", durationMs = 1000, trackNumber = 1, year = 1990,
        folderPath = "Music", fileName = "$title.mp3", format = "MP3", bitrateKbps = 320, sizeBytes = 1, dateAddedSec = 1
    )

    @Test
    fun theHistoryGoesToAnotherPhoneAndIsNotCountedTwice() = runBlocking {
        old.trackDao().upsertTracks(listOf(track(1, "One"), track(2, "Two")))
        listOf(1L to 10L, 2L to 20L, 1L to 30L).forEach { (id, at) -> old.historyDao().recordPlay(HistoryEntity(trackId = id, playedAtMs = at)) }
        listOf(1L to 10L, 2L to 20L, 1L to 30L).forEach { (id, at) -> old.playStatsDao().countPlay(id, at) }
        old.sleepDao().saveSession(SleepSessionEntity(5, 9, 4, 60_000, 0, finishesSong = true, isComplete = true))
        old.sleepDao().addSongs(listOf(SleepSongEntity(5, 0, 2), SleepSongEntity(5, 1, 1)))

        old.songSkipDao().save(listOf(SongSkipEntity(1, 4, 3, 60), SongSkipEntity(2, 9, 9, 70)))
        new.songSkipDao().save(listOf(SongSkipEntity(70, 2, 1, 80, isKept = true)))
        val video = YouTubeDownloadEntity("abcdefghijk", isVideo = true, 90, "A - One", "A", 720, 1_000)
        old.youTubeDownloadDao().add(listOf(video))
        old.visDao().add(listOf(VisSongEntity(1, 40), VisSongEntity(2, 50)))
        old.visDao().saveComments(listOf(VisCommentEntity(1, "It reminds me of home", 45)))

        val secrets = SecretStore(context)
        val parts = BackupParts(settings = false, history = true, keys = false)
        val backup = BackupFile.decode(BackupRepository(context, old, secrets).create(parts, PASSWORD).encode())!!.open(PASSWORD)!!
        assertNull(backup.settings)

        // The same song has another id and another place, and the other one is not there
        new.trackDao().upsertTracks(listOf(track(70, "One").copy(folderPath = "Card/Albums", fileName = "01 - One.mp3")))
        val target = BackupRepository(context, new, secrets)
        repeat(2) { assertEquals(1, target.restore(backup, parts).missingSongs) }

        assertEquals(listOf(70L to 10L, 70L to 30L), new.historyDao().observeAll().first().map { it.trackId to it.playedAtMs })
        assertEquals(listOf(Triple(70L, 2, 30L)), new.playStatsDao().observeAll().first().map { Triple(it.trackId, it.playCount, it.lastPlayedAtMs) })
        assertEquals(listOf(70L to 2), new.playStatsDao().getAllMonths().map { it.trackId to it.playCount })
        assertEquals(listOf(4L), new.sleepDao().observeSessions().first().map { it.listenedMs })
        assertEquals(listOf(70L), new.sleepDao().observeSongs().first().map { it.trackId })
        assertEquals(listOf(video), new.youTubeDownloadDao().observeAll().first())
        assertEquals(listOf(VisSongEntity(70, 40)), new.visDao().observeAll().first())
        assertEquals(listOf(VisCommentEntity(70, "It reminds me of home", 45)), new.visDao().observeComments().first())
        assertEquals(listOf(SongSkipEntity(70, 4, 1, 80, isKept = true)), new.songSkipDao().observeAll().first())
    }

    @Test
    fun theRadioAndThePodcastsGoToAnotherPhone() = runBlocking {
        old.radioDao().put(RadioStationEntity("s1", "Metal FM", "http://a/1", isFavorite = true))
        old.radioDao().put(RadioStationEntity("s2", "Only heard", "http://a/2"))
        old.podcastDao().put(PodcastEntity("http://feed", "Riffs", isSubscribed = true))
        old.podcastDao().putEpisodes(listOf(
            PodcastEpisodeEntity("e1", "http://feed", "Begun", audioUrl = "http://e/1", durationMs = 9_000, positionMs = 4_000),
            PodcastEpisodeEntity("e2", "http://feed", "Not yet", audioUrl = "http://e/2")
        ))
        val heard = old.broadcastHistoryDao().add(BroadcastHistoryEntity(itemId = "s2", isPodcast = false, title = "Only heard", subtitle = "", coverUrl = null, startedAtMs = 1, lastAtMs = 9, listenedMs = 8))
        old.broadcastHistoryDao().addSong(BroadcastSongEntity(historyId = heard, title = "A - One", heardAtMs = 5))

        val secrets = SecretStore(context)
        val parts = BackupParts(settings = false, history = true, lists = true)
        val backup = BackupRepository(context, old, secrets).create(parts, PASSWORD).open(PASSWORD)!!
        val repository = BackupRepository(context, new, secrets)
        repeat(2) { repository.restore(backup, parts) }

        assertEquals(mapOf("s1" to true, "s2" to false), new.radioDao().getAll().associate { it.id to it.isFavorite })
        assertEquals(listOf("Riffs"), new.podcastDao().getSubscribed().map { it.title })
        assertEquals(listOf("e1" to 4_000L), new.podcastDao().getEpisodes("http://feed").map { it.id to it.positionMs })
        assertEquals(listOf("s2" to 8L), new.broadcastHistoryDao().getAll().map { it.itemId to it.listenedMs })
        assertEquals(listOf("A - One"), new.broadcastHistoryDao().observeSongs().first().map { it.title })
    }

    @Test
    fun aFeedThatIsReadAgainKeepsWhatTheUserDid() = runBlocking {
        val dao = new.podcastDao()
        fun episode(id: String, at: Long) = PodcastEpisodeEntity(id, "f", id, audioUrl = "http://e/$id", publishedAtMs = at)
        dao.saveFeed(PodcastEntity("f", "Riffs"), listOf(episode("a", 1), episode("b", 2)))
        dao.setSubscribed("f", true)
        dao.setPlace("a", 5_000, isPlayed = false)
        dao.setFile("a", "/x.mp3")
        dao.saveFeed(PodcastEntity("f", "Riffs again"), listOf(episode("a", 1).copy(title = "Better"), episode("c", 3)))

        assertEquals("Riffs again" to true, dao.get("f")!!.let { it.title to it.isSubscribed })
        assertEquals(listOf("c", "b", "a"), dao.observeEpisodes("f").first().map { it.id })
        assertEquals(listOf("Better", 5_000L, "/x.mp3"), dao.getEpisode("a")!!.episode.let { listOf(it.title, it.positionMs, it.filePath) })
        assertEquals(listOf("c"), dao.observeLatest().first().map { it.episode.id })
        // Those that were only looked at are forgotten, but not what the user began
        dao.setSubscribed("f", false)
        dao.forgetUnused(Long.MAX_VALUE)
        assertEquals(listOf("a"), dao.getEpisodes("f").map { it.id })
        assertEquals("Riffs again", dao.get("f")?.title)
    }

    @Test
    fun theSongsOfTheGameHaveAPlaylistThatStays() = runBlocking {
        old.trackDao().upsertTracks(listOf(track(1, "One"), track(2, "Two"), track(3, "Three")))
        old.gameRecordDao().saveGame(GameRecordEntity(2, "NORMAL", 10, 1f, 5, playedAtMs = 7))
        val lists = old.playlistDao()
        val id = PlaylistEntity.GAMES_ID
        suspend fun songs() = lists.getTracksInPlaylistOnce(id).map { it.id }

        // The first time, also what was played before. 99 was deleted
        lists.addPlayedInGame(1, earlier = listOf(99, 2))
        assertEquals(listOf(2L, 1L), songs())
        lists.removeTrackFromPlaylist(id, 2)
        lists.addPlayedInGame(1, earlier = listOf(2))
        assertEquals(listOf(1L), songs())
        lists.addPlayedInGame(2, earlier = emptyList())
        assertEquals(listOf(1L, 2L), songs())
        lists.deletePlaylist(id)
        assertEquals(listOf(1L, 2L), songs())

        // In another phone it is the special one too, not one of the user with its name
        val parts = BackupParts(settings = false, history = false, lists = true, keys = false)
        val secrets = SecretStore(context)
        val backup = BackupFile.decode(BackupRepository(context, old, secrets).create(parts, PASSWORD).encode())!!.open(PASSWORD)!!
        new.trackDao().upsertTracks(listOf(track(71, "One"), track(72, "Two")))
        new.playlistDao().insertPlaylist(PlaylistEntity(name = "Xpider Metal Hero", createdAtMs = 50))
        BackupRepository(context, new, secrets).restore(backup, parts)
        assertEquals(listOf(71L, 72L), new.playlistDao().getTracksInPlaylistOnce(id).map { it.id })
        assertEquals(2, new.playlistDao().observePlaylists().first().size)
    }

    @Test
    fun theProfileGoesToTheBackupAndComesBack() = runBlocking {
        val profiles = UserProfileRepository(context)
        // Not over the one of whoever uses this phone
        assumeTrue(profiles.profile.first() == UserProfile())
        val settings = AppSettingsRepository(context, SecretStore(context))
        val source = File(context.cacheDir, "photo_test.png")
        try {
            val photo = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
            source.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertEquals(true, profiles.setPhoto(Uri.fromFile(source)))
            val kept = BitmapFactory.decodeFile(profiles.profile.first().photo!!.path)
            assertEquals(512 to 512, kept.width to kept.height)

            val parts = BackupParts(settings = true, history = false, lists = false, keys = false)
            val birthday = LocalDate.of(1985, 3, 14)
            profiles.setName(" Vic ")
            settings.setBirthday(birthday)
            val backups = BackupRepository(context, old, SecretStore(context))
            val saved = BackupFile.decode(backups.create(parts, PASSWORD).encode())!!.open(PASSWORD)!!
            assertNull(saved.settings!![UserProfileRepository.PHOTO_KEY])
            profiles.removePhoto()
            profiles.setName("")
            settings.setBirthday(null)
            assertEquals(UserProfile(), profiles.profile.first())

            backups.restore(saved, parts)
            val back = profiles.profile.first()
            assertEquals("Vic" to birthday, back.name to back.birthday)
            assertEquals(512, BitmapFactory.decodeFile(back.photo!!.path).width)

            source.writeText("not a photo")
            assertEquals(false, profiles.setPhoto(Uri.fromFile(source)))
            assertEquals(true, profiles.profile.first().photo!!.exists())
        } finally {
            profiles.removePhoto()
            profiles.setName("")
            settings.setBirthday(null)
            source.delete()
        }
    }

    @Test
    fun theFavoritesAndPlaylistsGoToAnotherPhone() = runBlocking {
        old.trackDao().upsertTracks(listOf(track(1, "One"), track(2, "Two"), track(3, "Three"), track(-9, "Server")))
        listOf(1L, 2L, -9L).forEach { old.trackDao().setFavorite(it, true) }
        old.collectionFavoritesDao().addAlbum(FavoriteAlbumEntity(1, "B", "A", 5))
        old.collectionFavoritesDao().addAlbum(FavoriteAlbumEntity(500, "Gone", "A", 6))
        old.collectionFavoritesDao().addArtist(FavoriteArtistEntity("A", 7))
        val lists = old.playlistDao()
        listOf(3L, 1L, -9L).forEach { id -> lists.addTrackToPlaylist(lists.observePlaylists().first().firstOrNull()?.id ?: lists.insertPlaylist(PlaylistEntity(name = "Road", createdAtMs = 40)), id) }
        lists.insertPlaylist(PlaylistEntity(name = "Empty", createdAtMs = 30))

        val secrets = SecretStore(context)
        val parts = BackupParts(settings = false, history = false, lists = true)
        val backup = BackupRepository(context, old, secrets).create(parts, PASSWORD).open(PASSWORD)!!
        assertNull(backup.history)

        // Moved, with other ids, and 500 is another album here
        fun moved(id: Long, title: String) = track(id, title).copy(folderPath = "Card", fileName = "x$id.mp3", albumId = 80)
        new.trackDao().upsertTracks(listOf(moved(71, "One"), moved(73, "Three"), moved(74, "Mine"), moved(75, "Other").copy(album = "Else", albumId = 500)))
        val target = new.playlistDao()
        target.createPlaylist("road", listOf(74, 71))
        val repository = BackupRepository(context, new, secrets)
        repeat(2) { assertEquals(RestoreResult(missingSongs = 1, needsJellyfin = true), repository.restore(backup, parts)) }

        assertEquals(listOf(71L), new.trackDao().observeFavorites().first().map { it.id })
        val all = target.observePlaylists().first()
        assertEquals(listOf("Empty", "road"), all.map { it.name }.sorted())
        // What was here keeps its order, and what it lacked goes after
        assertEquals(listOf(74L, 71L, 73L), target.getTracksInPlaylistOnce(all.single { it.name == "road" }.id).map { it.id })
        val albums = new.collectionFavoritesDao().observeAlbums().first()
        assertEquals(mapOf("B" to 80L), albums.filter { it.albumId >= 0 }.associate { it.name to it.albumId })
        assertEquals(setOf("B", "Gone"), albums.mapTo(HashSet()) { it.name })
        assertEquals(listOf("A"), new.collectionFavoritesDao().observeArtists().first().map { it.name })

        // Once the server is connected, the rest comes with the same backup
        new.trackDao().upsertTracks(listOf(track(-9, "Server")))
        assertEquals(RestoreResult(missingSongs = 1), repository.restore(backup, parts))
        assertEquals(setOf(71L, -9L), new.trackDao().observeFavorites().first().mapTo(HashSet()) { it.id })
        assertEquals(listOf(74L, 71L, 73L, -9L), target.getTracksInPlaylistOnce(all.single { it.name == "road" }.id).map { it.id })
    }

    @Test
    fun theBestOfTheGamesGoesWithTheSettings() = runBlocking {
        val before = context.settingsDataStore.data.first()
        val autoSolves = intPreferencesKey("puzzle_auto_solves")
        old.trackDao().upsertTracks(listOf(track(1, "One"), track(2, "Gone")))
        old.gameRecordDao().saveGame(GameRecordEntity(1, "HARD", 900, 0.5f, 20, 10))
        old.gameRecordDao().saveGame(GameRecordEntity(2, "EASY", 100, 0.5f, 5, 11))
        old.gameRecordDao().savePuzzle(PuzzleRecordEntity(1, 3, "B", "A", 60_000, 80, 12))

        val secrets = SecretStore(context)
        val without = BackupRepository(context, old, secrets).create(BackupParts(settings = false, history = true), PASSWORD)
        assertNull(without.open(PASSWORD)!!.games)
        val parts = BackupParts(settings = true, history = false, lists = false)
        context.settingsDataStore.edit { it[autoSolves] = 7 }
        val backup = BackupFile.decode(BackupRepository(context, old, secrets).create(parts, PASSWORD).encode())!!.open(PASSWORD)!!

        // The song and the album have other ids here, and there are already some records
        new.trackDao().upsertTracks(listOf(track(70, "One").copy(folderPath = "Card", albumId = 80)))
        new.gameRecordDao().saveGame(GameRecordEntity(70, "HARD", 400, 0.8f, 9, 20))
        new.gameRecordDao().savePuzzle(PuzzleRecordEntity(80, 3, "B", "A", 90_000, 50, 5))
        try {
            val target = BackupRepository(context, new, secrets)
            for ((here, after) in listOf(2 to 7, 9 to 9)) {
                context.settingsDataStore.edit { it[autoSolves] = here }
                assertEquals(1, target.restore(backup, parts).missingSongs)
                assertEquals(after, context.settingsDataStore.data.first()[autoSolves])
            }
            assertEquals(listOf(GameRecordEntity(70, "HARD", 900, 0.8f, 20, 20)), new.gameRecordDao().observeGames().first())
            assertEquals(listOf(PuzzleRecordEntity(80, 3, "B", "A", 60_000, 50, 12)), new.gameRecordDao().observePuzzles().first())
        } finally {
            context.settingsDataStore.edit {
                it.clear()
                it += before
            }
        }
    }

    @Test
    fun theBuildsComeBackWithoutLosingThoseOfHere() = runBlocking {
        val before = context.settingsDataStore.data.first()
        val secrets = SecretStore(context)
        val settings = AppSettingsRepository(context, secrets)
        val repository = BackupRepository(context, new, secrets)
        val parts = BackupParts(settings = true, history = false, lists = false)
        val saved = OwnBuild("1", "Saved", PresetBuild.DEMO_TAPE.look)
        val here = OwnBuild("2", "Here", PresetBuild.NEON_NIGHT.look)
        try {
            context.settingsDataStore.edit { it.clear() }
            assertEquals(PresetBuild.XPIDER.look, settings.look.first())
            settings.saveBuild(saved)
            settings.setLook(saved.look)
            val backup = repository.create(parts, PASSWORD).open(PASSWORD)!!

            settings.deleteBuild(saved.id)
            settings.saveBuild(here)
            for (preset in PresetBuild.entries) {
                settings.setLook(preset.look)
                assertEquals(preset.look.normalized(), settings.look.first())
            }
            repeat(2) { repository.restore(backup, parts) }
            assertEquals(listOf(here, saved), settings.ownBuilds.first())
            assertEquals(saved.look.normalized(), settings.look.first())
        } finally {
            context.settingsDataStore.edit {
                it.clear()
                it += before
            }
        }
    }

    @Test
    fun theKeysOnlyGoIfAskedFor() = runBlocking {
        val secrets = SecretStore(context)
        val before = secrets.secrets.first()[Secret.WHISPERX_AUTH_TOKEN].orEmpty()
        val repository = BackupRepository(context, new, secrets)
        try {
            secrets.set(Secret.WHISPERX_AUTH_TOKEN, "sample-for-tests")
            val without = repository.create(BackupParts(settings = true, history = true, keys = false), PASSWORD)
            assertNull(without.open(PASSWORD)!!.keys)
            val parts = BackupParts(settings = false, history = false, keys = true)
            val backup = repository.create(parts, PASSWORD)
            assertNull(repository.unlock(backup, "another password"))

            secrets.set(Secret.WHISPERX_AUTH_TOKEN, "")
            repository.restore(repository.unlock(backup, PASSWORD)!!, parts)
            assertEquals("sample-for-tests", secrets.secrets.first()[Secret.WHISPERX_AUTH_TOKEN])
        } finally {
            secrets.set(Secret.WHISPERX_AUTH_TOKEN, before)
        }
    }

    @Test
    fun settingsGoBackToThoseOfTheBackup() = runBlocking {
        val before = context.settingsDataStore.data.first()
        val kept = stringPreferencesKey("test_backup_kept")
        val later = stringPreferencesKey("test_backup_later")
        val plainKey = stringPreferencesKey("gemini_api_key")
        val repository = BackupRepository(context, new, SecretStore(context))
        val parts = BackupParts(settings = true, history = false, keys = false)
        try {
            context.settingsDataStore.edit {
                it[kept] = "then"
                it[plainKey] = "never-in-a-backup"
            }
            val backup = repository.unlock(repository.create(parts, PASSWORD), PASSWORD)!!
            assertNull(backup.settings!![plainKey.name])
            context.settingsDataStore.edit {
                it[kept] = "now"
                it[later] = "now"
            }
            repository.restore(backup, parts)
            val restored = context.settingsDataStore.data.first()
            assertEquals("then", restored[kept])
            assertNull(restored[later])
        } finally {
            context.settingsDataStore.edit {
                it.clear()
                it += before
            }
        }
    }
}
