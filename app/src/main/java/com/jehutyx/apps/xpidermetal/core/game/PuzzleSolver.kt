package com.jehutyx.apps.xpidermetal.core.game

/**
 * Solves a puzzle as a person does: the top row, the left column, and again with the smaller square that is left. It is not
 * the shortest way, but it takes no time with any size.
 */
object PuzzleSolver {
    /** The places to move, one after the other. Each of them is next to the gap. */
    fun solve(puzzle: SlidingPuzzle): List<Int> {
        val size = puzzle.size
        val cells = puzzle.cells.toIntArray()
        val isFixed = BooleanArray(cells.size)
        val steps = ArrayList<Int>()
        fun put(pieces: List<Int>) {
            for (place in route(cells, size, isFixed, pieces)) {
                val gap = cells.indexOf(puzzle.gap)
                cells[gap] = cells[place]
                cells[place] = puzzle.gap
                steps += place
            }
            pieces.forEach { isFixed[it] = true }
        }
        // The last two of a line go together: the first of them would be in the way of the other
        fun putLine(pieces: List<Int>) {
            pieces.dropLast(2).forEach { put(listOf(it)) }
            put(pieces.takeLast(2))
        }
        for (corner in 0 until size - 2) {
            putLine((corner until size).map { corner * size + it })
            putLine((corner + 1 until size).map { it * size + corner })
        }
        put(listOf(cells.size - size - 2, cells.size - size - 1, cells.size - 2))
        return steps
    }

    /** The shortest way to take [pieces] to their places, without moving the fixed ones and whatever happens to the others. */
    private fun route(cells: IntArray, size: Int, isFixed: BooleanArray, pieces: List<Int>): List<Int> {
        val count = cells.size
        // Where the gap is and where each piece is, as the digits of a number
        val places = IntArray(pieces.size + 1) { if (it == 0) cells.indexOf(count - 1) else cells.indexOf(pieces[it - 1]) }
        val start = places.fold(0) { all, place -> all * count + place }
        val goal = pieces.fold(0) { all, piece -> all * count + piece }
        val states = generateSequence(1) { it * count }.elementAt(places.size)
        val ofPieces = states / count
        val before = IntArray(states) { UNSEEN }
        before[start] = start
        val pending = ArrayDeque(listOf(start))
        while (pending.isNotEmpty()) {
            val state = pending.removeFirst()
            if (state % ofPieces == goal) {
                return generateSequence(state) { before[it].takeIf { _ -> it != start } }.takeWhile { it != start }
                    .map { it / ofPieces }.toList().asReversed()
            }
            val gap = state / ofPieces
            for (next in neighbors(gap, size)) {
                if (isFixed[next]) continue
                var moved = next
                var digit = ofPieces
                while (digit > 1) {
                    digit /= count
                    val place = state / digit % count
                    moved = moved * count + if (place == next) gap else place
                }
                if (before[moved] == UNSEEN) {
                    before[moved] = state
                    pending += moved
                }
            }
        }
        error("It has no solution")
    }

    private fun neighbors(place: Int, size: Int): List<Int> = buildList(4) {
        if (place >= size) add(place - size)
        if (place < size * (size - 1)) add(place + size)
        if (place % size > 0) add(place - 1)
        if (place % size < size - 1) add(place + 1)
    }

    private const val UNSEEN = -1
}
