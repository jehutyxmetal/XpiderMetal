package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.game.PuzzleSolver
import com.jehutyx.apps.xpidermetal.core.game.SavedPuzzle
import com.jehutyx.apps.xpidermetal.core.game.SlidingPuzzle
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SlidingPuzzleTest {
    private fun solved(size: Int) = SlidingPuzzle(size, List(size * size) { it })

    /** Whether it can be reached from the solved one, looking at all that can. */
    private fun reachable(): Set<List<Int>> {
        val seen = hashSetOf(solved(3).cells)
        val pending = ArrayDeque(seen)
        while (pending.isNotEmpty()) {
            val puzzle = SlidingPuzzle(3, pending.removeFirst())
            for (place in 0 until 9) {
                val next = puzzle.move(place).cells
                if (seen.add(next)) pending += next
            }
        }
        return seen
    }

    @Test
    fun theShuffledOnesAlwaysHaveASolution() {
        val all = reachable()
        assertEquals(181_440, all.size)
        repeat(300) {
            val puzzle = SlidingPuzzle.shuffled(3, Random(it))
            assertTrue(puzzle.cells in all)
            assertFalse(puzzle.isSolved)
        }
        for (size in SlidingPuzzle.SIZES) {
            repeat(100) {
                val puzzle = SlidingPuzzle.shuffled(size, Random(it))
                assertTrue(SlidingPuzzle.isEven(puzzle.cells.dropLast(1)))
                assertEquals(size * size - 1, puzzle.gapPlace)
                assertEquals(0, puzzle.moves)
            }
        }
    }

    @Test
    fun severalPiecesMoveTogether() {
        val puzzle = solved(4)
        // The last row, from its beginning
        val row = puzzle.move(12)
        assertEquals(listOf(15, 12, 13, 14), row.cells.takeLast(4))
        assertEquals(1, row.moves)
        assertEquals(1 to 0, puzzle.directionOf(12))
        // The last column, from the top
        val column = puzzle.move(3)
        assertEquals(listOf(15, 3, 7, 11), listOf(3, 7, 11, 15).map { column.cells[it] })
        assertEquals(0 to 1, puzzle.directionOf(3))
        // Neither in line nor the gap itself
        assertSame(puzzle, puzzle.move(0))
        assertSame(puzzle, puzzle.move(15))
    }

    @Test
    fun undoingGoesBackAndCounts() {
        val start = SlidingPuzzle.shuffled(5, Random(3))
        val moved = start.move(4).move(0).move(20)
        assertEquals(3, moved.moves)
        val back = moved.undo().undo().undo()
        assertEquals(start.cells, back.cells)
        assertEquals(6, back.moves)
        assertSame(back, back.undo())
    }

    @Test
    fun theAppSolvesAnyOfThem() {
        for (size in SlidingPuzzle.SIZES) {
            var longest = 0
            repeat(200) {
                // Also from the middle of a game, with the gap anywhere
                var puzzle = SlidingPuzzle.shuffled(size, Random(it))
                if (it % 2 == 1) puzzle = puzzle.move(size - 1).move(0)
                val steps = PuzzleSolver.solve(puzzle)
                val end = steps.fold(puzzle) { now, place ->
                    now.move(place).also { next -> assertEquals(now.moves + 1, next.moves) }
                }
                assertTrue(end.isSolved)
                longest = maxOf(longest, steps.size)
            }
            assertTrue("$size: $longest", longest < size * size * size * 3)
        }
        assertEquals(emptyList<Int>(), PuzzleSolver.solve(solved(4)))
    }

    @Test
    fun oneThatWasLeftGoesOn() {
        val start = SlidingPuzzle.shuffled(4, Random(1))
        for (puzzle in listOf(start, start.move(3).move(0))) {
            val saved = SavedPuzzle(-7, 12_345, puzzle, isHelped = puzzle.moves > 0)
            assertEquals(saved, SavedPuzzle.decode(saved.encode()))
        }
        listOf("", "1|2|3", "1|2|3|0,1,2|", "1|2|3|0,0,1,2,3,4,5,6,7|").forEach { assertNull(SavedPuzzle.decode(it)) }
    }

    @Test
    fun theBestOfEachThingStays() {
        val first = GameRecordEntity(1, "HARD", 500, 0.9f, 10, 5)
        assertEquals(GameRecordEntity(1, "HARD", 800, 0.9f, 30, 9), GameRecordEntity(1, "HARD", 800, 0.7f, 30, 9).bestWith(first))
        assertEquals(first, first.bestWith(null))
        val slow = PuzzleRecordEntity(1, 3, "B", "A", 90_000, 40, 5)
        assertEquals(PuzzleRecordEntity(1, 3, "B", "A", 60_000, 40, 9), PuzzleRecordEntity(1, 3, "B", "A", 60_000, 55, 9).bestWith(slow))
    }
}
