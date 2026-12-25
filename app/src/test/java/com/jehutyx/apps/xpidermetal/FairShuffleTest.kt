package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.FairShuffle
import com.jehutyx.apps.xpidermetal.player.QueueShuffleOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FairShuffleTest {
    private val random = Random(666)

    @Test
    fun playsEverythingOnceStartingWithTheCurrentTrack() {
        val order = FairShuffle.order((0L until 30L).toList(), current = 7, heard = setOf(1L, 2L), random = random)
        assertEquals(7, order.first())
        assertEquals((0 until 30).toList(), order.sorted())
    }

    @Test
    fun whatWasHeardInThisRoundGoesLast() {
        val heard = setOf(0L, 3L, 9L)
        val order = FairShuffle.order((0L until 10L).toList(), current = -1, heard = heard, random = random)
        assertEquals(heard, order.takeLast(3).map { it.toLong() }.toSet())
    }

    /** Many short sessions, each one a new shuffle, as when opening the app every day. */
    @Test
    fun shortSessionsDontRepeatUntilTheWholeLibraryCameUp() {
        val library = (0L until 100L).toList()
        val heard = mutableSetOf<Long>()
        val played = mutableListOf<Long>()
        repeat(20) {
            val first = FairShuffle.firstIndex(library, played.lastOrNull(), heard, random)
            val session = FairShuffle.order(library, first, heard, random).take(5).map { library[it] }
            played += session
            heard += session
        }
        assertEquals(library, played.sorted())
    }

    @Test
    fun everyTrackIsAsLikelyInEveryPosition() {
        val ids = (0L until 10L).toList()
        val runs = 20_000
        val counts = Array(10) { IntArray(10) }
        repeat(runs) {
            FairShuffle.order(ids, -1, emptySet(), random).forEachIndexed { position, index -> counts[index][position]++ }
        }
        counts.forEach { row -> row.forEach { assertEquals(runs / 10.0, it.toDouble(), runs * 0.01) } }
    }

    @Test
    fun doesNotStartWithWhatIsPlayingUnlessItIsAlone() {
        repeat(50) { assertNotEquals(1, FairShuffle.firstIndex(listOf(5L, 6L, 7L), avoid = 6L, heard = setOf(5L, 7L), random = random)) }
        assertEquals(0, FairShuffle.firstIndex(listOf(5L), avoid = 5L, heard = emptySet()))
    }

    @Test
    fun queueEditsKeepTheOrder() {
        // Playing index 2, then 0, then 1
        val order = QueueShuffleOrder(intArrayOf(2, 0, 1))
        assertEquals(listOf(2, 0, 1, 3), order.cloneAndInsert(3, 1).toList()) // add to queue
        assertEquals(listOf(3, 0, 1, 2), order.cloneAndInsert(1, 1).toList()) // after index 0
        assertEquals(listOf(1, 0), order.cloneAndRemove(1, 2).toList())
        assertTrue(order.cloneAndClear().toList().isEmpty())
    }

    private fun androidx.media3.exoplayer.source.ShuffleOrder.toList(): List<Int> =
        generateSequence(firstIndex.takeIf { it >= 0 }) { i -> getNextIndex(i).takeIf { it >= 0 } }.toList()
}
