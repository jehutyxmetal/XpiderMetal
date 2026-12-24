package com.xpidermetal.app.data.backup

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
import com.xpidermetal.app.data.db.HistoryEntity
import com.xpidermetal.app.data.db.MonthlyPlaysEntity
import com.xpidermetal.app.data.db.PlayStatEntity
import com.xpidermetal.app.data.db.SleepSessionEntity
import com.xpidermetal.app.data.db.SleepSongEntity
import com.xpidermetal.app.data.db.TrackEntity
import com.xpidermetal.app.data.db.XpiderDatabase
import com.xpidermetal.app.data.prefs.Secret
import com.xpidermetal.app.data.prefs.SecretStore
import com.xpidermetal.app.data.prefs.settingsDataStore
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
    val keys: Boolean = false
) {
    val isEmpty: Boolean get() = !settings && !history && !keys
}

/** @param missingSongs those of the history that are not in this phone */
data class RestoreResult(val missingSongs: Int)

/** Saves and brings back the settings, the history and, only if asked for, the keys of the AIs. */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: XpiderDatabase,
    private val secretStore: SecretStore
) {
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
     * The settings become those of [backup]. The history is put together with the one that is here, and doing it twice
     * changes nothing.
     */
    suspend fun restore(backup: BackupContent, parts: BackupParts): RestoreResult {
        val missing = if (parts.history) backup.history?.let { addHistory(it) } ?: 0 else 0
        if (parts.keys) {
            AI_KEYS.forEach { secret -> backup.keys?.get(secret.name)?.let { secretStore.set(secret, it) } }
        }
        // The last one: another language opens the screen again
        if (parts.settings) backup.settings?.let { replaceSettings(it) }
        return RestoreResult(missing)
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
            val saved = settings.filterKeys(::belongsInBackup).mapNotNull { (name, saved) -> saved.value()?.let { name to it } }.toMap()
            // One of another type can't be read, and the app would not open again
            val readable = saved.filter { (name, value) ->
                val old = current.entries.find { it.key.name == name }?.value ?: return@filter true
                BackupValue.of(old)?.type == BackupValue.of(value)?.type
            }
            // What the backup doesn't have was then as it comes
            current.keys.filter { belongsInBackup(it.name) && it.name !in saved }.forEach { prefs.remove(it) }
            readable.forEach { (name, value) -> prefs += pairOf(name, value) ?: return@forEach }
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

        val ids = (plays.map { it.trackId } + stats.map { it.trackId } + months.map { it.trackId } + sleepSongs.map { it.trackId }).distinct()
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
            }
        )
    }

    /** Returns how many songs are not in this phone. */
    private suspend fun addHistory(history: BackupHistory): Int = db.withTransaction {
        val finder = SongFinder(db.trackDao().getLocalTracksOnce().map { it.toBackup() })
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
        ids.count { it == null }
    }

    private fun TrackEntity.toBackup() = BackupSong(id, folderPath, fileName, title, artist, album, durationMs)

    private companion object {
        val AI_KEYS = listOf(Secret.GEMINI_API_KEY, Secret.OPENAI_API_KEY, Secret.WHISPERX_AUTH_TOKEN)
        val ONLY_HERE = setOf("file_access_asked", "shuffle_round_start_ms", "youtube_folder", "ytdlp_checked_ms")
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
