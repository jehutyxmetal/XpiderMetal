package com.xpidermetal.app.data.db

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
        SafFolderEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class XpiderDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun safFolderDao(): SafFolderDao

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
            }
        )
    }
}
