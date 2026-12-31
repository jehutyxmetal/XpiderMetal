package com.jehutyx.apps.xpidermetal.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        HistoryEntity::class,
        SafFolderEntity::class,
        JellyfinSongEntity::class,
        JellyfinCatalogEntity::class,
        PlayStatEntity::class,
        FavoriteAlbumEntity::class,
        FavoriteArtistEntity::class,
        TrackAnalysisEntity::class,
        MonthlyPlaysEntity::class,
        SleepSessionEntity::class,
        SleepSongEntity::class,
        VisSongEntity::class,
        VisCommentEntity::class,
        SongSkipEntity::class,
        YouTubeDownloadEntity::class,
        RadioStationEntity::class,
        PodcastEntity::class,
        PodcastEpisodeEntity::class,
        BroadcastHistoryEntity::class,
        BroadcastSongEntity::class
    ],
    version = 15,
    exportSchema = true
)
abstract class XpiderDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun safFolderDao(): SafFolderDao
    abstract fun jellyfinDao(): JellyfinDao
    abstract fun playStatsDao(): PlayStatsDao
    abstract fun collectionFavoritesDao(): CollectionFavoritesDao
    abstract fun trackAnalysisDao(): TrackAnalysisDao
    abstract fun sleepDao(): SleepDao
    abstract fun visDao(): VisDao
    abstract fun songSkipDao(): SongSkipDao
    abstract fun youTubeDownloadDao(): YouTubeDownloadDao
    abstract fun radioDao(): RadioDao
    abstract fun podcastDao(): PodcastDao
    abstract fun broadcastHistoryDao(): BroadcastHistoryDao

    companion object {
        /** Every schema change needs a migration here: there is no destructive fallback on purpose. */
        val MIGRATIONS: Array<Migration> = arrayOf(
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tracks ADD COLUMN lrcLyrics TEXT NOT NULL DEFAULT 'NONE'")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN embeddedLyrics TEXT NOT NULL DEFAULT 'NONE'")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN lrcModifiedMs INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN dateModifiedSec INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN tagsReadModifiedSec INTEGER NOT NULL DEFAULT -1")
                    db.execSQL("UPDATE tracks SET lrcLyrics = 'SYNCED' WHERE lyricsStatus IN ('SYNCED_LRC', 'BOTH_SYNCED')")
                    db.execSQL("UPDATE tracks SET lrcLyrics = 'PLAIN' WHERE lyricsStatus = 'PLAIN_LRC'")
                    db.execSQL("UPDATE tracks SET embeddedLyrics = 'SYNCED' WHERE lyricsStatus IN ('SYNCED_EMBEDDED', 'BOTH_SYNCED')")
                    db.execSQL("UPDATE tracks SET embeddedLyrics = 'PLAIN' WHERE lyricsStatus = 'PLAIN_EMBEDDED'")
                }
            },
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS jellyfin_songs (id TEXT NOT NULL, title TEXT NOT NULL, " +
                            "artists TEXT NOT NULL, album TEXT NOT NULL, albumId TEXT, trackNumber INTEGER NOT NULL, " +
                            "durationMs INTEGER NOT NULL, PRIMARY KEY(id))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS jellyfin_catalog (id INTEGER NOT NULL, userId TEXT NOT NULL, " +
                            "songCount INTEGER NOT NULL, syncedAtMs INTEGER NOT NULL, PRIMARY KEY(id))"
                    )
                }
            },
            // The songs of Jellyfin are now in `tracks` too: forgetting the catalog reads it again
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DELETE FROM jellyfin_songs")
                    db.execSQL("DELETE FROM jellyfin_catalog")
                }
            },
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS play_stats (trackId INTEGER NOT NULL, playCount INTEGER NOT NULL, " +
                            "lastPlayedAtMs INTEGER NOT NULL, PRIMARY KEY(trackId))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS favorite_albums (albumId INTEGER NOT NULL, name TEXT NOT NULL, " +
                            "artist TEXT NOT NULL, addedAtMs INTEGER NOT NULL, PRIMARY KEY(albumId))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS favorite_artists (name TEXT NOT NULL, addedAtMs INTEGER NOT NULL, " +
                            "PRIMARY KEY(name))"
                    )
                    // The statistics begin with what the history remembers
                    db.execSQL(
                        "INSERT INTO play_stats (trackId, playCount, lastPlayedAtMs) " +
                            "SELECT trackId, COUNT(*), MAX(playedAtMs) FROM playback_history GROUP BY trackId"
                    )
                }
            },
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tracks ADD COLUMN tagTitle TEXT")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN tagArtist TEXT")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN tagAlbum TEXT")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN tagYear INTEGER")
                    // Reads the files of the phone again, now for their names
                    db.execSQL("UPDATE tracks SET tagsReadModifiedSec = -1 WHERE id > 0")
                }
            },
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS track_analysis (trackId INTEGER NOT NULL, durationMs INTEGER NOT NULL, " +
                            "bpm REAL, energy REAL, brightness REAL NOT NULL, audibleStartMs INTEGER NOT NULL, " +
                            "audibleEndMs INTEGER NOT NULL, introBpm REAL, introBeatMs REAL NOT NULL, " +
                            "introConfidence REAL NOT NULL, outroBpm REAL, outroBeatMs REAL NOT NULL, " +
                            "outroConfidence REAL NOT NULL, PRIMARY KEY(trackId))"
                    )
                }
            },
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS monthly_plays (month TEXT NOT NULL, trackId INTEGER NOT NULL, " +
                            "playCount INTEGER NOT NULL, PRIMARY KEY(month, trackId))"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_monthly_plays_trackId ON monthly_plays (trackId)")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS sleep_sessions (startedAtMs INTEGER NOT NULL, endedAtMs INTEGER NOT NULL, " +
                            "listenedMs INTEGER NOT NULL, plannedMs INTEGER NOT NULL, plannedTracks INTEGER NOT NULL, " +
                            "finishesSong INTEGER NOT NULL, isComplete INTEGER NOT NULL, PRIMARY KEY(startedAtMs))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS sleep_songs (sessionMs INTEGER NOT NULL, position INTEGER NOT NULL, " +
                            "trackId INTEGER NOT NULL, PRIMARY KEY(sessionMs, position))"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_sleep_songs_trackId ON sleep_songs (trackId)")
                    // The months begin with what the history remembers
                    db.execSQL(
                        "INSERT INTO monthly_plays (month, trackId, playCount) " +
                            "SELECT strftime('%Y-%m', playedAtMs / 1000, 'unixepoch', 'localtime') AS month, trackId, COUNT(*) " +
                            "FROM playback_history GROUP BY month, trackId"
                    )
                }
            },
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS vis_songs (trackId INTEGER NOT NULL, addedAtMs INTEGER NOT NULL, " +
                            "PRIMARY KEY(trackId))"
                    )
                }
            },
            object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS song_skips (trackId INTEGER NOT NULL, skipCount INTEGER NOT NULL, " +
                            "streak INTEGER NOT NULL, " +
                            "lastSkippedAtMs INTEGER NOT NULL, isKept INTEGER NOT NULL, PRIMARY KEY(trackId))"
                    )
                }
            },
            object : Migration(10, 11) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS youtube_downloads (videoId TEXT NOT NULL, isVideo INTEGER NOT NULL, " +
                            "downloadedAtMs INTEGER NOT NULL, title TEXT NOT NULL, channel TEXT NOT NULL, quality INTEGER NOT NULL, " +
                            "sizeBytes INTEGER NOT NULL, PRIMARY KEY(videoId, isVideo, downloadedAtMs))"
                    )
                }
            },
            object : Migration(11, 12) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS vis_comments (trackId INTEGER NOT NULL, text TEXT NOT NULL, " +
                            "updatedAtMs INTEGER NOT NULL, PRIMARY KEY(trackId))"
                    )
                }
            },
            object : Migration(12, 13) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS game_records (trackId INTEGER NOT NULL, level TEXT NOT NULL, " +
                            "score INTEGER NOT NULL, accuracy REAL NOT NULL, bestCombo INTEGER NOT NULL, " +
                            "playedAtMs INTEGER NOT NULL, PRIMARY KEY(trackId, level))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS puzzle_records (albumId INTEGER NOT NULL, size INTEGER NOT NULL, " +
                            "album TEXT NOT NULL, artist TEXT NOT NULL, timeMs INTEGER NOT NULL, moves INTEGER NOT NULL, " +
                            "playedAtMs INTEGER NOT NULL, PRIMARY KEY(albumId, size))"
                    )
                }
            },
            object : Migration(13, 14) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS radio_stations (id TEXT NOT NULL, name TEXT NOT NULL, streamUrl TEXT NOT NULL, " +
                            "coverUrl TEXT, tags TEXT NOT NULL, country TEXT NOT NULL, countryCode TEXT NOT NULL, codec TEXT NOT NULL, " +
                            "bitrateKbps INTEGER NOT NULL, isHls INTEGER NOT NULL, isOwn INTEGER NOT NULL, isFavorite INTEGER NOT NULL, " +
                            "addedAtMs INTEGER NOT NULL, PRIMARY KEY(id))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS podcasts (feedUrl TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, " +
                            "coverUrl TEXT, description TEXT NOT NULL, isSubscribed INTEGER NOT NULL, addedAtMs INTEGER NOT NULL, " +
                            "refreshedAtMs INTEGER NOT NULL, PRIMARY KEY(feedUrl))"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS podcast_episodes (id TEXT NOT NULL, feedUrl TEXT NOT NULL, title TEXT NOT NULL, " +
                            "description TEXT NOT NULL, audioUrl TEXT NOT NULL, coverUrl TEXT, publishedAtMs INTEGER NOT NULL, " +
                            "durationMs INTEGER NOT NULL, positionMs INTEGER NOT NULL, isPlayed INTEGER NOT NULL, filePath TEXT, " +
                            "PRIMARY KEY(id))"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_podcast_episodes_feedUrl ON podcast_episodes (feedUrl)")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS broadcast_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, itemId TEXT NOT NULL, " +
                            "isPodcast INTEGER NOT NULL, title TEXT NOT NULL, subtitle TEXT NOT NULL, coverUrl TEXT, " +
                            "startedAtMs INTEGER NOT NULL, lastAtMs INTEGER NOT NULL, listenedMs INTEGER NOT NULL)"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_broadcast_history_lastAtMs ON broadcast_history (lastAtMs)")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS broadcast_songs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "historyId INTEGER NOT NULL, title TEXT NOT NULL, heardAtMs INTEGER NOT NULL)"
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_broadcast_songs_historyId ON broadcast_songs (historyId)")
                }
            },
            object : Migration(14, 15) {
                /** The app has no games any more. Their two tables stay as they are, with the records of the user, but nobody reads them. */
                override fun migrate(db: SupportSQLiteDatabase) = Unit
            }
        )
    }
}
