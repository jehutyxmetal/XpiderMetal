package com.jehutyx.apps.xpidermetal.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder

/**
 * A given play order that survives queue edits: "play next" really is next and "add to queue" goes
 * last, where the default order would drop them at a random place, even among the played songs.
 */
@OptIn(UnstableApi::class)
class QueueShuffleOrder(private val order: IntArray) : ShuffleOrder {
    private val positionOf = IntArray(order.size).also { positions ->
        order.forEachIndexed { position, index -> positions[index] = position }
    }

    override fun getLength(): Int = order.size

    override fun getNextIndex(index: Int): Int = order.getOrElse(positionOf[index] + 1) { C.INDEX_UNSET }

    override fun getPreviousIndex(index: Int): Int = order.getOrElse(positionOf[index] - 1) { C.INDEX_UNSET }

    override fun getFirstIndex(): Int = order.firstOrNull() ?: C.INDEX_UNSET

    override fun getLastIndex(): Int = order.lastOrNull() ?: C.INDEX_UNSET

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        val added = (insertionIndex until insertionIndex + insertionCount).toList()
        // A whole new queue: only until the service sets its order
        if (order.isEmpty()) return QueueShuffleOrder(added.shuffled().toIntArray())
        val position = when {
            insertionIndex >= order.size -> order.size
            insertionIndex == 0 -> 0
            else -> positionOf[insertionIndex - 1] + 1
        }
        val shifted = order.map { if (it >= insertionIndex) it + insertionCount else it }
        return QueueShuffleOrder((shifted.take(position) + added + shifted.drop(position)).toIntArray())
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val count = indexToExclusive - indexFrom
        return QueueShuffleOrder(
            order.filter { it < indexFrom || it >= indexToExclusive }
                .map { if (it >= indexToExclusive) it - count else it }
                .toIntArray()
        )
    }

    override fun cloneAndClear(): ShuffleOrder = QueueShuffleOrder(IntArray(0))
}
