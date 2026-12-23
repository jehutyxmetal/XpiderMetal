package com.xpidermetal.app.player

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class LastQueue(
    val trackIds: List<Long>,
    val index: Int,
    val positionMs: Long,
    val isShuffled: Boolean,
    val repeatMode: Int
)

/** What was playing, to go on with it when a headset is connected after Android closed the app. */
@Singleton
class LastQueueStore @Inject constructor(@ApplicationContext context: Context) {
    // Lazy: the first read goes to the disk
    private val prefs by lazy { context.getSharedPreferences("last_queue", Context.MODE_PRIVATE) }

    /** Whether the last pause came from a headset that was disconnected. */
    var wasPausedByDisconnect: Boolean
        get() = prefs.getBoolean(PAUSED_BY_DISCONNECT, false)
        set(value) = prefs.edit { putBoolean(PAUSED_BY_DISCONNECT, value) }

    fun saveTracks(ids: List<Long>) = prefs.edit { putString(IDS, ids.joinToString(",")) }

    fun savePlace(index: Int, positionMs: Long, isShuffled: Boolean, repeatMode: Int) = prefs.edit {
        putInt(INDEX, index)
        putLong(POSITION, positionMs)
        putBoolean(SHUFFLED, isShuffled)
        putInt(REPEAT, repeatMode)
    }

    fun load(): LastQueue? {
        val ids = prefs.getString(IDS, null).orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        if (ids.isEmpty()) return null
        return LastQueue(
            trackIds = ids,
            index = prefs.getInt(INDEX, 0).coerceIn(ids.indices),
            positionMs = prefs.getLong(POSITION, 0L).coerceAtLeast(0L),
            isShuffled = prefs.getBoolean(SHUFFLED, false),
            repeatMode = prefs.getInt(REPEAT, 0)
        )
    }

    private companion object {
        const val IDS = "track_ids"
        const val INDEX = "index"
        const val POSITION = "position_ms"
        const val SHUFFLED = "shuffled"
        const val REPEAT = "repeat_mode"
        const val PAUSED_BY_DISCONNECT = "paused_by_disconnect"
    }
}
