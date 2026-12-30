package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

data class LastQueue(
    val trackIds: List<Long>,
    val index: Int,
    val positionMs: Long,
    val isShuffled: Boolean,
    val repeatMode: Int,
    /** Indices of [trackIds] in the order they play while shuffled. */
    val shuffleOrder: List<Int> = emptyList()
) {
    /** With one more song, at the end or after the current one. */
    fun with(trackId: Long, isNext: Boolean): LastQueue {
        val added = trackIds.size
        // At its end in the list, and in its place in the order. Without shuffling both are the same
        if (!isShuffled || shuffleOrder.size != trackIds.size) {
            val place = if (isNext) (index + 1).coerceAtMost(added) else added
            return copy(trackIds = trackIds.take(place) + trackId + trackIds.drop(place), shuffleOrder = emptyList())
        }
        val place = if (isNext) shuffleOrder.indexOf(index) + 1 else added
        return copy(trackIds = trackIds + trackId, shuffleOrder = shuffleOrder.take(place) + added + shuffleOrder.drop(place))
    }

    /** Without the songs that no longer exist. If that was the current one, the next one takes its place. */
    fun keeping(existing: Set<Long>): LastQueue? {
        val kept = trackIds.indices.filter { trackIds[it] in existing }
        if (kept.isEmpty()) return null
        val newIndexOf = kept.withIndex().associate { (new, old) -> old to new }
        val isWhole = shuffleOrder.size == trackIds.size && shuffleOrder.toSet() == trackIds.indices.toSet()
        return copy(
            trackIds = kept.map { trackIds[it] },
            index = kept.indexOfFirst { it >= index }.takeIf { it >= 0 } ?: kept.lastIndex,
            positionMs = if (index in newIndexOf) positionMs else 0L,
            shuffleOrder = if (isWhole) shuffleOrder.mapNotNull(newIndexOf::get) else emptyList()
        )
    }
}

/** What was playing, to go on with it after the app has been closed. */
@Singleton
class LastQueueStore @Inject constructor(@ApplicationContext context: Context) {
    // Lazy: the first read goes to the disk
    private val prefs by lazy { context.getSharedPreferences("last_queue", Context.MODE_PRIVATE) }

    private val _requests = Channel<Boolean>(Channel.CONFLATED)

    /** To put it in the player again, for the service. With true, also in place of a station or an episode. */
    val requests: Flow<Boolean> = _requests.receiveAsFlow()

    fun requestLast(replacesBroadcast: Boolean = false) {
        _requests.trySend(replacesBroadcast)
    }

    /** For a song that is added while the queue waits for the radio to end. False if there is no queue. */
    fun add(trackId: Long, isNext: Boolean): Boolean {
        val queue = load()?.with(trackId, isNext) ?: return false
        saveTracks(queue.trackIds, queue.shuffleOrder)
        return true
    }

    /** Whether the last pause came from a headset that was disconnected. */
    var wasPausedByDisconnect: Boolean
        get() = prefs.getBoolean(PAUSED_BY_DISCONNECT, false)
        set(value) = prefs.edit { putBoolean(PAUSED_BY_DISCONNECT, value) }

    /** Whether the user closed the player. The queue can still be shown, but it must not play by itself. */
    var isClosed: Boolean
        get() = prefs.getBoolean(CLOSED, false)
        set(value) = prefs.edit { putBoolean(CLOSED, value) }

    fun saveTracks(ids: List<Long>, shuffleOrder: List<Int>) = prefs.edit {
        putString(IDS, ids.joinToString(","))
        putString(ORDER, shuffleOrder.joinToString(","))
    }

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
            repeatMode = prefs.getInt(REPEAT, 0),
            shuffleOrder = prefs.getString(ORDER, null).orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        )
    }

    private companion object {
        const val IDS = "track_ids"
        const val ORDER = "shuffle_order"
        const val INDEX = "index"
        const val POSITION = "position_ms"
        const val SHUFFLED = "shuffled"
        const val REPEAT = "repeat_mode"
        const val CLOSED = "closed"
        const val PAUSED_BY_DISCONNECT = "paused_by_disconnect"
    }
}
