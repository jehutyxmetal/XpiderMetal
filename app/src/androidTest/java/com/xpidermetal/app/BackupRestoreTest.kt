package com.xpidermetal.app

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xpidermetal.app.data.backup.BackupFile
import com.xpidermetal.app.data.backup.BackupParts
import com.xpidermetal.app.data.backup.BackupRepository
import com.xpidermetal.app.data.db.HistoryEntity
import com.xpidermetal.app.data.db.SleepSessionEntity
import com.xpidermetal.app.data.db.SleepSongEntity
import com.xpidermetal.app.data.db.TrackEntity
import com.xpidermetal.app.data.db.XpiderDatabase
import com.xpidermetal.app.data.prefs.Secret
import com.xpidermetal.app.data.prefs.SecretStore
import com.xpidermetal.app.data.prefs.settingsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

        val secrets = SecretStore(context)
        val parts = BackupParts(settings = false, history = true, keys = false)
        val backup = BackupFile.decode(BackupRepository(context, old, secrets).create(parts, PASSWORD).encode())!!.open(PASSWORD)!!
        assertNull(backup.settings)

        // The same song has another id, and the other one is not there
        new.trackDao().upsertTracks(listOf(track(70, "One")))
        val target = BackupRepository(context, new, secrets)
        repeat(2) { assertEquals(1, target.restore(backup, parts).missingSongs) }

        assertEquals(listOf(70L to 10L, 70L to 30L), new.historyDao().observeAll().first().map { it.trackId to it.playedAtMs })
        assertEquals(listOf(Triple(70L, 2, 30L)), new.playStatsDao().observeAll().first().map { Triple(it.trackId, it.playCount, it.lastPlayedAtMs) })
        assertEquals(listOf(70L to 2), new.playStatsDao().getAllMonths().map { it.trackId to it.playCount })
        assertEquals(listOf(4L), new.sleepDao().observeSessions().first().map { it.listenedMs })
        assertEquals(listOf(70L), new.sleepDao().observeSongs().first().map { it.trackId })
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
