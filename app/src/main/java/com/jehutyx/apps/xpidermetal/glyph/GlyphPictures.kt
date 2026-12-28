package com.jehutyx.apps.xpidermetal.glyph

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the Glyph Toys draw: the brightness of each light of the Phone (3), from 0 to 255, row by row. */
object GlyphPictures {
    const val SIZE = 25
    const val FULL = 255
    private const val CENTER = 12
    private const val INNER_ORBIT = 7.4f
    private const val OUTER_ORBIT = 10.8f
    private const val MOST_INNER = 4
    private const val MOST_OUTER = 8

    /** The same diamond as in the rest of the app. */
    private val DIAMOND = listOf("  #####  ", " ####### ", "#########", " ####### ", "  #####  ", "   ###   ", "    #    ")

    /** The matrix is round: the corners have no lights. */
    fun hasLight(x: Int, y: Int): Boolean = hypot((x - CENTER).toFloat(), (y - CENTER).toFloat()) <= 12.5f

    /** One face of a die, turned around its center. */
    fun die(face: Int, degrees: Float): IntArray {
        val angle = -degrees * PI.toFloat() / 180f
        val pips = pipsOf(face)
        return draw { x, y ->
            val across = x * cos(angle) - y * sin(angle)
            val down = x * sin(angle) + y * cos(angle)
            val edge = abs(roundedSquare(across, down, half = 8.5f, corner = 2.5f) + 0.5f) - 0.5f
            max(coverage(edge), pips.maxOf { (px, py) -> coverage(hypot(across - px * 4f, down - py * 4f) - 1.5f) }) * FULL
        }
    }

    private fun pipsOf(face: Int): List<Pair<Int, Int>> {
        val corners = listOf(-1 to -1, 1 to 1, 1 to -1, -1 to 1)
        return when (face) {
            1 -> listOf(0 to 0)
            2 -> corners.take(2)
            3 -> corners.take(2) + (0 to 0)
            4 -> corners
            5 -> corners + (0 to 0)
            6 -> corners + listOf(-1 to 0, 1 to 0)
            else -> throw IllegalArgumentException("A die has no $face")
        }
    }

    /**
     * The diamond, with a glint now and then, and the songs turning around it.
     *
     * @param songs each one is a light, for as many as fit
     */
    fun vis(songs: Int, timeMs: Long): IntArray {
        val inner = min((songs + 2) / 3, MOST_INNER)
        val outer = min(songs - inner, MOST_OUTER)
        val dots = orbit(inner, INNER_ORBIT, -turn(timeMs, 14_000)) + orbit(outer, OUTER_ORBIT, turn(timeMs, 22_000))
        val pulse = 0.72f + 0.16f * sin(turn(timeMs, 2_400))
        // From corner to corner of the diamond, and then a while outside of it
        val glint = (timeMs % 3_600) / 3_600f * 48f - 12f
        return draw { x, y ->
            val isDiamond = DIAMOND.getOrNull(y.toInt() + 3)?.getOrNull(x.toInt() + 4) == '#'
            val diamond = if (isDiamond) min(1f, pulse + 0.6f * (1f - abs(x + y - glint) / 2f).coerceAtLeast(0f)) else 0f
            val far = hypot(x, y)
            val paths = listOfNotNull(INNER_ORBIT.takeIf { inner > 0 }, OUTER_ORBIT.takeIf { outer > 0 })
            val path = paths.maxOfOrNull { 0.1f * coverage(abs(far - it) - 0.3f) } ?: 0f
            val song = dots.maxOfOrNull { (dx, dy) -> coverage(hypot(x - dx, y - dy) - 0.8f) } ?: 0f
            maxOf(diamond, path, song) * FULL
        }
    }

    /** [over] with a ring of light that opens from the center. @param progress from 0 to 1 */
    fun ring(over: IntArray, progress: Float): IntArray {
        val ring = draw { x, y -> coverage(abs(hypot(x, y) - progress * 13f) - 0.8f) * (1f - progress * 0.5f) * FULL }
        return IntArray(over.size) { max(over[it], ring[it]) }
    }

    /**
     * Any picture in the few lights that there are. The darkest part is turned off and the brightest one fully on, since
     * most covers would be a gray stain otherwise.
     */
    fun cover(pixels: IntArray, width: Int, height: Int): IntArray {
        require(pixels.size == width * height && width > 0 && height > 0) { "Not a picture of $width x $height" }
        val side = min(width, height)
        val left = (width - side) / 2
        val top = (height - side) / 2
        val light = FloatArray(SIZE * SIZE) { index ->
            val columns = part(index % SIZE, side)
            val rows = part(index / SIZE, side)
            var sum = 0f
            for (y in rows) for (x in columns) sum += lightOf(pixels[(top + y) * width + left + x])
            sum / (columns.count() * rows.count())
        }
        val seen = light.filterIndexed { index, _ -> hasLight(index % SIZE, index / SIZE) }.sorted()
        val dark = seen[seen.size * 4 / 100]
        val bright = seen[seen.size * 96 / 100]
        val range = bright - dark
        return IntArray(light.size) { index ->
            if (!hasLight(index % SIZE, index / SIZE)) return@IntArray 0
            // One of a single color has nothing to bring out
            val level = if (range < 0.03f) light[index] else (light[index] - dark) / range
            (level.coerceIn(0f, 1f) * FULL).roundToInt()
        }
    }

    /** The cover almost off, behind the sign of the pause. */
    fun paused(cover: IntArray): IntArray = IntArray(cover.size) { index ->
        val x = abs(index % SIZE - CENTER)
        val y = abs(index / SIZE - CENTER)
        when {
            x in 2..3 && y <= 4 -> FULL
            // So that it can be read over any cover
            x <= 4 && y <= 5 -> 0
            else -> cover[index] * 3 / 10
        }
    }

    /** For when it could not be done. */
    fun cross(): IntArray = draw { x, y -> if (abs(x) <= 5f) coverage(abs(abs(x) - abs(y)) - 0.8f) * FULL else 0f }

    /** @param part how much of [to] there is, from 0 to 1 */
    fun mix(from: IntArray, to: IntArray, part: Float): IntArray =
        IntArray(to.size) { (from[it] + (to[it] - from[it]) * part).roundToInt() }

    /** The pixels of the picture that fall on one light. At least one, for one that is smaller than the matrix. */
    private fun part(light: Int, side: Int): IntRange {
        val first = light * side / SIZE
        return first..max(first, (light + 1) * side / SIZE - 1)
    }

    private fun lightOf(color: Int): Float =
        (0.2126f * (color shr 16 and 0xFF) + 0.7152f * (color shr 8 and 0xFF) + 0.0722f * (color and 0xFF)) / FULL

    private fun turn(timeMs: Long, everyMs: Long): Float = (timeMs % everyMs) / everyMs.toFloat() * 2f * PI.toFloat()

    private fun orbit(dots: Int, radius: Float, from: Float): List<Pair<Float, Float>> = List(max(dots, 0)) {
        val angle = from + it * 2f * PI.toFloat() / dots
        radius * cos(angle) to radius * sin(angle)
    }

    /** How much of a light a shape covers, by how far its edge is: negative inside. */
    private fun coverage(distance: Float): Float = (0.5f - distance).coerceIn(0f, 1f)

    private fun roundedSquare(x: Float, y: Float, half: Float, corner: Float): Float {
        val across = abs(x) - half + corner
        val down = abs(y) - half + corner
        return hypot(max(across, 0f), max(down, 0f)) + min(max(across, down), 0f) - corner
    }

    /** @param brightness of a light, by its place from the center */
    private inline fun draw(brightness: (x: Float, y: Float) -> Float): IntArray = IntArray(SIZE * SIZE) { index ->
        val x = index % SIZE
        val y = index / SIZE
        if (hasLight(x, y)) floor(brightness((x - CENTER).toFloat(), (y - CENTER).toFloat())).toInt().coerceIn(0, FULL) else 0
    }
}
