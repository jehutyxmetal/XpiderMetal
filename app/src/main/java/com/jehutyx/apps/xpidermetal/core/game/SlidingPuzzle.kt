package com.jehutyx.apps.xpidermetal.core.game

import kotlin.random.Random

/**
 * A picture cut in [size] by [size] pieces, one of which is missing so that the others can slide.
 *
 * @property cells which piece is in each place, from the top left. A piece is in order in the place of its own number
 * @property undoable where the gap was before each move, the last one at the end
 */
data class SlidingPuzzle(val size: Int, val cells: List<Int>, val moves: Int = 0, val undoable: List<Int> = emptyList()) {
    init {
        require(size >= 2 && cells.sorted() == List(size * size) { it })
    }

    /** The piece that is missing, which is the last one. */
    val gap: Int get() = cells.size - 1
    val gapPlace: Int get() = cells.indexOf(gap)
    val isSolved: Boolean get() = cells.indices.all { cells[it] == it }

    /** The pieces between [place] and the gap move with it, so it only has to be in line with the gap. */
    fun canMove(place: Int): Boolean =
        place in cells.indices && place != gapPlace && (place / size == gapPlace / size || place % size == gapPlace % size)

    /** Towards where the piece at [place] would go: -1, 0 or 1 to the right and down. */
    fun directionOf(place: Int): Pair<Int, Int> =
        (gapPlace % size).compareTo(place % size) to (gapPlace / size).compareTo(place / size)

    /** The same puzzle if it can't be moved. */
    fun move(place: Int): SlidingPuzzle {
        if (!canMove(place)) return this
        return slide(place).copy(moves = moves + 1, undoable = (undoable + gapPlace).takeLast(MAX_UNDO))
    }

    /** It is one more move. */
    fun undo(): SlidingPuzzle {
        val place = undoable.lastOrNull() ?: return this
        return slide(place).copy(moves = moves + 1, undoable = undoable.dropLast(1))
    }

    private fun slide(place: Int): SlidingPuzzle {
        val step = if (place / size == gapPlace / size) 1 else size
        val towards = if (place > gapPlace) step else -step
        val moved = cells.toMutableList()
        var at = gapPlace
        while (at != place) {
            moved[at] = moved[at + towards]
            at += towards
        }
        moved[place] = gap
        return copy(cells = moved)
    }

    companion object {
        val SIZES = listOf(3, 4, 5)
        private const val MAX_UNDO = 500

        /** With the gap in its place. It always has a solution, and is never solved already. */
        fun shuffled(size: Int, random: Random = Random): SlidingPuzzle {
            while (true) {
                val pieces = (0 until size * size - 1).shuffled(random).toMutableList()
                // With the gap in its place, only half of the orders can be reached
                if (!isEven(pieces)) pieces[0] = pieces[1].also { pieces[1] = pieces[0] }
                val puzzle = SlidingPuzzle(size, pieces + (size * size - 1))
                if (!puzzle.isSolved) return puzzle
            }
        }

        internal fun isEven(pieces: List<Int>): Boolean =
            pieces.indices.sumOf { one -> (one + 1 until pieces.size).count { pieces[it] < pieces[one] } } % 2 == 0
    }
}

/**
 * A puzzle that was left before its end.
 *
 * @property isHelped whether the app moved some of its pieces
 */
data class SavedPuzzle(val albumId: Long, val timeMs: Long, val puzzle: SlidingPuzzle, val isHelped: Boolean = false) {
    fun encode(): String =
        listOf(albumId, timeMs, puzzle.moves, puzzle.cells.joinToString(","), puzzle.undoable.joinToString(","), isHelped).joinToString("|")

    companion object {
        /** Null if it can't be read. */
        fun decode(text: String): SavedPuzzle? = runCatching {
            val parts = text.split("|")
            val (album, time, moves, cells, undoable) = parts
            val pieces = cells.split(",").map(String::toInt)
            val size = SlidingPuzzle.SIZES.first { it * it == pieces.size }
            val places = undoable.split(",").filter { it.isNotEmpty() }.map(String::toInt)
            SavedPuzzle(album.toLong(), time.toLong(), SlidingPuzzle(size, pieces, moves.toInt(), places), parts.getOrNull(5).toBoolean())
        }.getOrNull()
    }
}
