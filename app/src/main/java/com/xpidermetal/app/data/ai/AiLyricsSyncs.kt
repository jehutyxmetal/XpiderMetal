package com.xpidermetal.app.data.ai

import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.core.util.LyricsText
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.tasks.TaskFailure
import com.xpidermetal.app.data.tasks.TaskKind
import com.xpidermetal.app.data.tasks.TaskQueue
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject
import javax.inject.Singleton

/** Asks the AI for the times of the lyrics, with or without somebody waiting for them. */
@Singleton
class AiLyricsSyncs @Inject constructor(
    private val service: AiLyricsSyncService,
    private val lyricsRepository: LyricsRepository,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    inner class Sync internal constructor(track: Track, knownLyrics: String, engine: AiSyncEngine) {
        private var result: Result<AiSyncResult>? = null
        private var mustSave = false

        private val id = queue.start(TaskKind.AI_SYNC, title = track.title) {
            show(strings.get(engine.nameRes))
            val answer = service.autoSync(track, knownLyrics, engine)
            // It returns a failure instead of throwing when it is cancelled
            currentCoroutineContext().ensureActive()
            val synced = answer.getOrElse { error ->
                give(answer)
                throw TaskFailure(error.localizedMessage ?: strings.get(R.string.editor_ai_error))
            }
            if (give(answer)) {
                val lines = LyricsText.fillTimes(synced.lines, track.durationMs)
                when (val saved = lyricsRepository.saveLyrics(track, LrcParser.serialize(lines, synced = true))) {
                    is LyricsSaveResult.Success -> strings.get(R.string.lyrics_saved)
                    is LyricsSaveResult.NeedsSafPermission -> throw TaskFailure(strings.get(R.string.album_needs_saf))
                    is LyricsSaveResult.Error -> throw TaskFailure(saved.message)
                }
            } else {
                strings.get(R.string.editor_ai_done)
            }
        }

        /** Whether it has to be saved here: from a second try on there is nobody waiting. */
        @Synchronized
        private fun give(answer: Result<AiSyncResult>): Boolean {
            if (result != null) mustSave = true
            result = answer
            return mustSave
        }

        /** Null if it was stopped. */
        suspend fun await(): Result<AiSyncResult>? {
            queue.await(id) ?: return null
            return synchronized(this) { result }
        }

        /** For when nobody is going to wait for it. False if it is too late. */
        @Synchronized
        fun saveWhenReady(): Boolean {
            if (result != null) return false
            mustSave = true
            return true
        }

        fun stop() = queue.cancel(id)
    }

    fun start(track: Track, knownLyrics: String, engine: AiSyncEngine) = Sync(track, knownLyrics, engine)
}
