package com.jehutyx.apps.xpidermetal

import org.junit.Assert.assertTrue
import com.jehutyx.apps.xpidermetal.data.db.SongSkipEntity
import com.jehutyx.apps.xpidermetal.data.db.VisCommentEntity
import com.jehutyx.apps.xpidermetal.data.db.VisSongEntity
import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.model.LyricsStatus
import com.jehutyx.apps.xpidermetal.data.db.FavoriteAlbumEntity
import com.jehutyx.apps.xpidermetal.data.db.FavoriteArtistEntity
import com.jehutyx.apps.xpidermetal.data.db.JellyfinCatalogEntity
import com.jehutyx.apps.xpidermetal.data.db.JellyfinSongEntity
import com.jehutyx.apps.xpidermetal.data.db.MonthlyPlaysEntity
import com.jehutyx.apps.xpidermetal.data.db.PlayStatEntity
import com.jehutyx.apps.xpidermetal.data.db.PlaylistEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepSongEntity
import com.jehutyx.apps.xpidermetal.data.db.TagRead
import com.jehutyx.apps.xpidermetal.data.db.TrackEntity
import com.jehutyx.apps.xpidermetal.data.db.XpiderDatabase
import com.jehutyx.apps.xpidermetal.data.lyrics.TagNames
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibrarySyncTest {

    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        XpiderDatabase::class.java
    ).build()

    @After
    fun close() = db.close()

    private fun track(id: Long, title: String = "Track $id") = TrackEntity(
        id = id, contentUri = "content://$id", title = title, artist = "A", album = "B", albumId = 1,
        albumArtUri = null, genre = "Metal", durationMs = 1000, trackNumber = 1, year = 1990,
        folderPath = "Music", fileName = "$id.mp3", format = "MP3", bitrateKbps = 320, sizeBytes = 1, dateAddedSec = 1
    )

    @Test
    fun namesOfTheFileLastUntilItChanges() = runBlocking {
        val dao = db.trackDao()
        val scanned = track(1, "SvÄ›cenÃ½").copy(artist = "MotÃ¶rhead", year = 0, dateModifiedSec = 5)
        dao.syncWithScan(listOf(scanned))
        db.collectionFavoritesDao().addArtist(FavoriteArtistEntity("MotÃ¶rhead", 1))
        dao.applyTagReads(listOf(TagRead(1, 5, LyricsKind.NONE, null, null, TagNames("Svěcený", "Motörhead", null, 1987))))
        dao.syncWithScan(listOf(scanned))
        val row = dao.getTrackById(1)!!
        assertEquals(listOf("Svěcený", "Motörhead", "B", 1987), listOf(row.title, row.artist, row.album, row.year))
        assertEquals(listOf("Motörhead"), db.collectionFavoritesDao().observeArtists().first().map { it.name })

        dao.syncWithScan(listOf(scanned.copy(title = "New", dateModifiedSec = 6)))
        assertEquals("New", dao.getTrackById(1)!!.title)
        assertEquals(1, dao.getTracksWithUnreadTags().size)
    }

    @Test
    fun aFileWithAnotherIdKeepsWhatIsKnownAboutTheSong() = runBlocking {
        val tracks = db.trackDao()
        val original = track(1).copy(isFavorite = true)
        tracks.upsertTracks(listOf(original))
        val playlist = db.playlistDao().insertPlaylist(PlaylistEntity(name = "P"))
        db.playlistDao().addTrackToPlaylist(playlist, 1)
        db.playStatsDao().countPlay(1, 10)
        db.sleepDao().addSong(SleepSongEntity(5, 0, 1))
        tracks.changeId(1, 50, "content://media/50")

        assertEquals(null, tracks.getTrackById(1))
        assertEquals(true, tracks.getTrackById(50)?.isFavorite)
        assertEquals(listOf(50L), db.playlistDao().getTracksInPlaylistOnce(playlist).map { it.id })
        assertEquals(listOf(50L to 1), db.playStatsDao().observeAll().first().map { it.trackId to it.playCount })
        assertEquals(listOf(50L to 1), db.playStatsDao().getAllMonths().map { it.trackId to it.playCount })
        assertEquals(listOf(50L), db.sleepDao().observeSongs().first().map { it.trackId })
    }

    @Test
    fun rescanKeepsPlaylistsAndUpdatesTracks() = runBlocking {
        db.trackDao().syncWithScan(listOf(track(1), track(2)))
        val playlist = db.playlistDao().insertPlaylist(PlaylistEntity(name = "P"))
        db.playlistDao().addTrackToPlaylist(playlist, 2)
        db.playlistDao().addTrackToPlaylist(playlist, 1)

        db.trackDao().syncWithScan(listOf(track(1, "Renamed"), track(2)))

        assertEquals(listOf("Track 2", "Renamed"), db.playlistDao().getTracksInPlaylistOnce(playlist).map { it.title })
    }

    @Test
    fun largeLibraryOnlyLosesDeletedFiles() = runBlocking {
        db.trackDao().syncWithScan((1L..3000L).map { track(it) })
        val playlist = db.playlistDao().insertPlaylist(PlaylistEntity(name = "P"))
        listOf(1L, 2500L, 3000L).forEach { db.playlistDao().addTrackToPlaylist(playlist, it) }

        db.trackDao().syncWithScan((1001L..2999L).map { track(it) })

        assertEquals(1999, db.trackDao().getLocalTracksOnce().map { it.id }.size)
        assertEquals(listOf(2500L), db.playlistDao().getTracksInPlaylistOnce(playlist).map { it.id })
    }

    @Test
    fun emptyScanKeepsTheLibrary() = runBlocking {
        db.trackDao().syncWithScan(listOf(track(1)))
        db.trackDao().syncWithScan(emptyList())
        assertEquals(listOf(1L), db.trackDao().getLocalTracksOnce().map { it.id })
    }

    @Test
    fun rescanKeepsFavoritesAndTagsReadMeanwhile() = runBlocking {
        val dao = db.trackDao()
        dao.syncWithScan(listOf(track(1).copy(dateModifiedSec = 5)))
        assertEquals(1, dao.getTracksWithUnreadTags().size)
        dao.setFavorite(1, true)
        dao.applyTagReads(listOf(TagRead(1, 5, LyricsKind.SYNCED, -7.3f, -6f)))

        // The scanner builds its rows without knowing any of the above
        dao.syncWithScan(listOf(track(1).copy(dateModifiedSec = 5, lrcLyrics = LyricsKind.PLAIN)))

        val row = dao.getTrackById(1)!!
        assertEquals(true, row.isFavorite)
        assertEquals(-7.3f, row.replayGainTrackDb)
        assertEquals(LyricsStatus.SYNCED_EMBEDDED.name, row.lyricsStatus)
        assertEquals(0, dao.getTracksWithUnreadTags().size)

        // A modified file has to be read again
        dao.syncWithScan(listOf(track(1).copy(dateModifiedSec = 6)))
        assertEquals(1, dao.getTracksWithUnreadTags().size)
    }

    @Test
    fun jellyfinCatalogIsReplacedAsAWhole() = runBlocking {
        val dao = db.jellyfinDao()
        fun songs(ids: IntRange) = ids.map { JellyfinSongEntity("s$it", "T$it", "A\nB", "Al", null, it, 1000) }
        fun remote(ids: IntRange) = ids.map { track(-it.toLong()).copy(tagsReadModifiedSec = 0) }
        suspend fun remoteIds() = dao.getRemoteTracks().map { it.id }.sortedDescending()
        db.trackDao().syncWithScan(listOf(track(1)))
        dao.replace(JellyfinCatalogEntity(userId = "u", songCount = 3000, syncedAtMs = 1), songs(1..3000), remote(1..3000))
        val playlist = db.playlistDao().insertPlaylist(PlaylistEntity(name = "P"))
        db.playlistDao().addTrackToPlaylist(playlist, -2)
        db.playlistDao().addTrackToPlaylist(playlist, -9)
        db.trackDao().setFavorite(-3, true)
        db.trackDao().setFavorite(-8, true)

        // A scan of the phone and the reading of tags leave them alone
        db.trackDao().syncWithScan(listOf(track(1)))
        assertEquals(3000, remoteIds().size)
        assertEquals(listOf(1L), db.trackDao().getTracksWithUnreadTags().map { it.id })

        dao.replace(JellyfinCatalogEntity(userId = "u", songCount = 2, syncedAtMs = 2), songs(2..3), remote(2..3))
        assertEquals(listOf("s2", "s3"), dao.getSongs().map { it.id }.sorted())
        assertEquals(listOf("A", "B"), dao.getSongs().first().toIdentity().artists)
        assertEquals(2L, dao.observeCatalog().first()?.syncedAtMs)
        // -8 and -9 are no longer there, but the user marked them
        assertEquals(listOf(-2L, -3L, -8L, -9L), remoteIds())
        assertEquals(listOf(-3L, -8L), db.trackDao().observeFavorites().first().map { it.id }.sortedDescending())
        assertEquals(listOf(-2L, -9L), db.playlistDao().getTracksInPlaylistOnce(playlist).map { it.id })

        dao.clear()
        assertEquals(null, dao.observeCatalog().first())
        assertEquals(emptyList<Long>(), remoteIds())
        assertEquals(1, db.trackDao().getLocalTracksOnce().size)
    }

    @Test
    fun migrationFromVersion1KeepsData() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration_test.db"
        context.deleteDatabase(name)
        val schema = instrumentation.context.assets.open("${XpiderDatabase::class.java.name}/1.json")
            .bufferedReader().use { JSONObject(it.readText()) }.getJSONObject("database")
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            listOf("BOTH_SYNCED", "PLAIN_EMBEDDED", "NONE").forEachIndexed { i, status ->
                old.execSQL(
                    "INSERT INTO tracks (id, contentUri, title, artist, album, albumId, genre, durationMs, trackNumber, " +
                        "year, folderPath, fileName, format, bitrateKbps, sizeBytes, dateAddedSec, lyricsStatus, isFavorite) " +
                        "VALUES (${i + 1}, 'c', 't', 'a', 'b', 1, 'g', 1, 1, 1990, 'Music', 'f.mp3', 'MP3', 320, 1, 1, '$status', 1)"
                )
            }
            listOf(1 to 10, 1 to 30, 2 to 20).forEach { (trackId, playedAt) ->
                old.execSQL("INSERT INTO playback_history (trackId, playedAtMs) VALUES ($trackId, $playedAt)")
            }
            old.version = 1
        }

        val migrated = Room.databaseBuilder(context, XpiderDatabase::class.java, name)
            .addMigrations(*XpiderDatabase.MIGRATIONS).build()
        try {
            val rows = migrated.trackDao().getLocalTracksOnce().sortedBy { it.id }
            assertEquals(listOf("BOTH_SYNCED", "PLAIN_EMBEDDED", "NONE"), rows.map { it.lyricsStatus })
            assertEquals(rows.map { it.lyricsStatus }, rows.map { it.withDerivedStatus().lyricsStatus })
            assertEquals(listOf(true, true, true), rows.map { it.isFavorite })
            assertEquals(3, migrated.trackDao().getTracksWithUnreadTags().size)
            assertEquals(null, migrated.jellyfinDao().observeCatalog().first())
            val stats = migrated.playStatsDao()
            stats.countPlay(2, 40)
            stats.countPlay(3, 50)
            assertEquals(
                listOf(PlayStatEntity(1, 2, 30), PlayStatEntity(2, 2, 40), PlayStatEntity(3, 1, 50)),
                stats.observeAll().first().sortedBy { it.trackId }
            )
            // What the history remembers, all of it of the same month, and the two plays of now
            assertEquals(
                listOf(1L to 2, 2L to 2, 3L to 1),
                stats.getAllMonths().map { it.trackId to it.playCount }.sortedBy { it.first }
            )
            assertEquals(listOf(MonthlyPlaysEntity.monthOf(10)), stats.observeMonths().first())
            assertTrue(migrated.youTubeDownloadDao().observeAll().first().isEmpty())
            assertTrue(migrated.gameRecordDao().observeGames().first().isEmpty())
            assertTrue(migrated.gameRecordDao().observePuzzles().first().isEmpty())
            assertTrue(migrated.radioDao().getAll().isEmpty())
            assertTrue(migrated.podcastDao().getSubscribed().isEmpty())
            assertTrue(migrated.broadcastHistoryDao().getAll().isEmpty())
            val skips = migrated.songSkipDao()
            skips.count(1, 40)
            skips.count(1, 50)
            skips.endStreak(1)
            skips.count(1, 90)
            assertEquals(listOf(SongSkipEntity(1, 3, 1, 90)), skips.observeAll().first())
            skips.setKept(listOf(1), isKept = true)
            skips.endStreak(1)
            assertEquals(listOf(SongSkipEntity(1, 3, 1, 90, isKept = true)), skips.observeAll().first())
            val vis = migrated.visDao()
            vis.add(listOf(VisSongEntity(1, 40)))
            vis.add(listOf(VisSongEntity(1, 90)))
            assertEquals(listOf(VisSongEntity(1, 40)), vis.observeAll().first())
            vis.saveComments(listOf(VisCommentEntity(1, "First", 50)))
            vis.saveComments(listOf(VisCommentEntity(1, "Second", 60)))
            assertEquals(listOf(VisCommentEntity(1, "Second", 60)), vis.observeComments().first())
            vis.removeComment(1)
            assertTrue(vis.observeComments().first().isEmpty())
            val favorites = migrated.collectionFavoritesDao()
            favorites.addAlbum(FavoriteAlbumEntity(7, "One", "A"))
            // The same album after its id changed
            favorites.removeAlbum(8, "one", "a")
            assertEquals(0, favorites.observeAlbums().first().size)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
