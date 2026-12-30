package com.jehutyx.apps.xpidermetal.data.tasks

import androidx.annotation.StringRes
import com.jehutyx.apps.xpidermetal.R
import java.util.concurrent.atomic.AtomicLong

enum class TaskKind(@StringRes val label: Int) {
    LYRICS(R.string.task_lyrics),
    VIDEO(R.string.task_video),
    AUDIO(R.string.task_audio),
    EPISODE(R.string.task_episode),
    SONG_DOWNLOAD(R.string.task_song_download),
    JELLYFIN_SYNC(R.string.task_jellyfin_sync),
    SONG_UPLOAD(R.string.task_song_upload),
    LYRICS_UPLOAD(R.string.task_lyrics_upload),
    AI_SYNC(R.string.task_ai_sync),
    AI_MODEL(R.string.task_ai_model),
    MOOD(R.string.task_mood),
    MERGE(R.string.task_merge),
    ORGANIZE(R.string.task_organize),
    TAGS(R.string.task_tags),
    SCAN(R.string.task_scan),
    ANALYSIS(R.string.task_analysis)
}

enum class TaskStatus { WAITING, RUNNING, DONE, FAILED }

/** Something that takes a while, whoever does it. */
data class BackgroundTask(
    /** Another one each time that it is started. */
    val id: String,
    val kind: TaskKind,
    val title: String,
    val status: TaskStatus,
    /** What it is doing now, or how it ended. */
    val detail: String = "",
    /** From 0 to 1, null while it is not known. */
    val progress: Float? = null,
    /** The user didn't ask for it: it makes no noise. */
    val isAutomatic: Boolean = false,
    /** It failed only because there was nothing to find. */
    val isQuiet: Boolean = false,
    val cancel: (() -> Unit)? = null,
    val retry: (() -> Unit)? = null,
    /** Shows more about it. */
    val open: (() -> Unit)? = null
) {
    /**
     * Whether its notification offers to try again. Of the lyrics, only the automatic sync does: lyrics that were not found
     * would not be found a moment later either. In the list of the app they can all be tried again.
     */
    val isRetriedFromNotification: Boolean
        get() = retry != null && kind != TaskKind.LYRICS && kind != TaskKind.LYRICS_UPLOAD

    /** Whether a notification says that it failed. */
    val isTold: Boolean
        get() = status == TaskStatus.FAILED &&
            // It tells it by itself, and opens its screen
            kind != TaskKind.MOOD &&
            // It is tried again the next time, and without a connection it would fail each time that the app opens
            !isAutomatic && !isQuiet

    val isActive: Boolean get() = status == TaskStatus.WAITING || status == TaskStatus.RUNNING
}

/** The number of each run, so that a second try is not taken for the first one. */
object TaskIds {
    private val last = AtomicLong()

    fun next(): Long = last.incrementAndGet()
}
