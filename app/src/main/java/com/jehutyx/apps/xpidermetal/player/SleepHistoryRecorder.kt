package com.jehutyx.apps.xpidermetal.player

import android.util.Log
import com.jehutyx.apps.xpidermetal.data.db.SleepDao
import com.jehutyx.apps.xpidermetal.data.db.SleepSessionEntity
import com.jehutyx.apps.xpidermetal.data.db.SleepSongEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Writes down each time that the sleep timer is used, and what sounds meanwhile. Only for the main thread. */
@Singleton
class SleepHistoryRecorder @Inject constructor(
    private val dao: SleepDao,
    timer: SleepTimerManager
) : SleepTimerManager.Listener {

    private var session: SleepSessionEntity? = null
    private var songCount = 0
    private var currentSong: Long? = null
    private var unsavedMs = 0L

    /** One after the other, also once the player is gone. */
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (write in writes) {
                runCatching { write() }.onFailure { Log.w("SleepHistory", "It could not be saved", it) }
            }
        }
        timer.setListener(this)
    }

    override fun onSleepStarted(state: SleepTimerState) {
        val now = System.currentTimeMillis()
        songCount = 0
        currentSong = null
        session = SleepSessionEntity(
            startedAtMs = now, endedAtMs = now, listenedMs = 0L, plannedMs = state.totalMs, plannedTracks = state.totalTracks,
            finishesSong = state.finishesSong, isComplete = false
        )
        save()
    }

    /** Another song begins, or the same one again. */
    fun onNewSong() {
        currentSong = null
    }

    /** Called often while there is sound, so a song that is skipped right away is not in the history. */
    fun onListening(trackId: Long, elapsedMs: Long) {
        val current = session ?: return
        session = current.copy(listenedMs = current.listenedMs + elapsedMs, endedAtMs = System.currentTimeMillis())
        unsavedMs += elapsedMs
        if (trackId != currentSong) {
            currentSong = trackId
            val song = SleepSongEntity(current.startedAtMs, songCount++, trackId)
            writes.trySend { dao.addSong(song) }
            save()
        } else if (unsavedMs >= SAVE_MS) {
            // Android can end the app without notice
            save()
        }
    }

    override fun onSleepEnded(isComplete: Boolean) {
        session = session?.copy(endedAtMs = System.currentTimeMillis(), isComplete = isComplete)
        save()
        session = null
    }

    private fun save() {
        val saved = session ?: return
        unsavedMs = 0L
        writes.trySend { dao.saveSession(saved) }
    }

    private companion object {
        const val SAVE_MS = 60_000L
    }
}
