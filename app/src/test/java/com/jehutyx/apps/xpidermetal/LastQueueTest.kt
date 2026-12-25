package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.player.LastQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastQueueTest {

    private val queue = LastQueue(
        trackIds = listOf(10, 20, 30, 40), index = 2, positionMs = 5_000L, isShuffled = true, repeatMode = 2,
        shuffleOrder = listOf(2, 0, 3, 1)
    )

    @Test
    fun aWholeQueueStaysTheSame() {
        assertEquals(queue, queue.keeping(setOf(10, 20, 30, 40)))
    }

    @Test
    fun withoutAnEarlierSongItGoesOnInTheSamePlace() {
        val kept = queue.keeping(setOf(20, 30, 40))!!
        assertEquals(listOf(20L, 30L, 40L), kept.trackIds)
        assertEquals(1, kept.index)
        assertEquals(5_000L, kept.positionMs)
        assertEquals(listOf(1, 2, 0), kept.shuffleOrder)
    }

    @Test
    fun withoutTheCurrentSongTheNextOneBegins() {
        val kept = queue.keeping(setOf(10, 40))!!
        assertEquals(1, kept.index)
        assertEquals(0L, kept.positionMs)
        assertEquals(0, queue.keeping(setOf(10))!!.index)
    }

    @Test
    fun anOrderOfAnotherQueueIsNotUsed() {
        assertEquals(emptyList<Int>(), queue.copy(shuffleOrder = listOf(0, 1)).keeping(setOf(10, 20, 30, 40))!!.shuffleOrder)
    }

    @Test
    fun nothingIsLeft() {
        assertNull(queue.keeping(emptySet()))
    }
}
