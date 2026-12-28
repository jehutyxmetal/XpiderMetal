package com.jehutyx.apps.xpidermetal.core.util

import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How the cover can look in Now Playing. It only changes what is seen, never the file. */
enum class CoverEffect {
    MONO, CONTRAST, SEPIA, BLOOD, FROST, NEGATIVE, POSTER, DOTS, PIXELS, SCANLINES, GLITCH, VIGNETTE;

    /** Another picture of the same size. [pixels] stays as it is. */
    fun apply(pixels: IntArray, width: Int, height: Int): IntArray {
        require(pixels.size == width * height) { "Expected ${width * height} pixels, got ${pixels.size}" }
        // In a small preview it looks the same
        val cell = (minOf(width, height) / CELLS).coerceAtLeast(2)
        return when (this) {
            MONO -> each(pixels) { gray(light(it)) }
            CONTRAST -> each(pixels) { gray((light(it) - 0.5f) * 2.2f + 0.45f) }
            SEPIA -> each(pixels) { mix(0xFF1C120A.toInt(), 0xFFF3DDB3.toInt(), light(it)) }
            BLOOD -> each(pixels) { threeTones(0xFF050000.toInt(), 0xFFB80F14.toInt(), 0xFFFFE9E0.toInt(), light(it)) }
            FROST -> each(pixels) { threeTones(0xFF02060F.toInt(), 0xFF2F6FA8.toInt(), 0xFFF0FAFF.toInt(), light(it)) }
            NEGATIVE -> each(pixels) { it.inv() or OPAQUE }
            POSTER -> each(pixels) { color -> rgb(step(red(color)), step(green(color)), step(blue(color))) }
            DOTS -> cells(pixels, width, height, cell) { color, x, y ->
                val radius = cell * 0.62f * sqrt(light(color))
                if (hypot(x - (cell - 1) / 2f, y - (cell - 1) / 2f) <= radius) 0xFFE8E8E8.toInt() else 0xFF080808.toInt()
            }
            PIXELS -> cells(pixels, width, height, cell * 2) { color, _, _ -> color }
            SCANLINES -> at(width, height) { x, y ->
                val color = pixels[y * width + x]
                if (y % cell < cell / 2) scale(color, 1.1f) else scale(color, 0.45f)
            }
            GLITCH -> glitch(pixels, width, height)
            VIGNETTE -> at(width, height) { x, y ->
                val far = hypot(x / (width - 1f).coerceAtLeast(1f) - 0.5f, y / (height - 1f).coerceAtLeast(1f) - 0.5f) * 1.42f
                scale(pixels[y * width + x], 1f - 0.95f * far * far)
            }
        }
    }

    private companion object {
        const val CELLS = 70
        const val OPAQUE = 0xFF shl 24
        const val LEVELS = 4

        fun red(color: Int) = color shr 16 and 0xFF
        fun green(color: Int) = color shr 8 and 0xFF
        fun blue(color: Int) = color and 0xFF

        fun rgb(red: Int, green: Int, blue: Int): Int =
            OPAQUE or (red.coerceIn(0, 255) shl 16) or (green.coerceIn(0, 255) shl 8) or blue.coerceIn(0, 255)

        fun light(color: Int): Float = (0.2126f * red(color) + 0.7152f * green(color) + 0.0722f * blue(color)) / 255f

        fun gray(level: Float): Int = (level * 255f).roundToInt().let { rgb(it, it, it) }

        fun scale(color: Int, by: Float): Int =
            rgb((red(color) * by).roundToInt(), (green(color) * by).roundToInt(), (blue(color) * by).roundToInt())

        fun step(channel: Int): Int = channel * LEVELS / 256 * 255 / (LEVELS - 1)

        fun mix(from: Int, to: Int, part: Float): Int {
            fun one(a: Int, b: Int) = (a + (b - a) * part).roundToInt()
            return rgb(one(red(from), red(to)), one(green(from), green(to)), one(blue(from), blue(to)))
        }

        fun threeTones(dark: Int, middle: Int, bright: Int, light: Float): Int =
            if (light < 0.5f) mix(dark, middle, light * 2f) else mix(middle, bright, light * 2f - 1f)

        inline fun each(pixels: IntArray, change: (Int) -> Int) = IntArray(pixels.size) { change(pixels[it]) }

        inline fun at(width: Int, height: Int, color: (x: Int, y: Int) -> Int) =
            IntArray(width * height) { color(it % width, it / width) }

        /** [draw] gets the mean color of each square, and where in it the pixel is. */
        inline fun cells(pixels: IntArray, width: Int, height: Int, size: Int, draw: (color: Int, x: Int, y: Int) -> Int): IntArray {
            val result = IntArray(pixels.size)
            for (top in 0 until height step size) for (left in 0 until width step size) {
                val bottom = minOf(top + size, height)
                val right = minOf(left + size, width)
                var red = 0
                var green = 0
                var blue = 0
                for (y in top until bottom) for (x in left until right) {
                    val color = pixels[y * width + x]
                    red += red(color)
                    green += green(color)
                    blue += blue(color)
                }
                val count = (bottom - top) * (right - left)
                val mean = rgb(red / count, green / count, blue / count)
                for (y in top until bottom) for (x in left until right) result[y * width + x] = draw(mean, x - left, y - top)
            }
            return result
        }

        /** The colors out of place, and some bands moved aside. Always the same for a picture. */
        fun glitch(pixels: IntArray, width: Int, height: Int): IntArray {
            val shift = (width / 60).coerceAtLeast(1)
            return at(width, height) { x, y ->
                val band = y * 24 / height
                val moved = if (band * 7 % 5 == 0) x + shift * (if (band % 2 == 0) 4 else -3) else x
                fun color(column: Int) = pixels[y * width + column.mod(width)]
                rgb(red(color(moved - shift)), green(color(moved)), blue(color(moved + shift)))
            }
        }
    }
}
