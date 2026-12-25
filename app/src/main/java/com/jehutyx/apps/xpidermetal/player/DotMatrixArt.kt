package com.jehutyx.apps.xpidermetal.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.jehutyx.apps.xpidermetal.core.util.DotMatrix
import kotlin.math.pow
import kotlin.math.sqrt

/** Draws a picture as a monochrome dot matrix, for what Android or the car shows in their own layouts. */
object DotMatrixArt {

    /** A square of [cells] dots on each side. With [isDimmedForText] the left is darker, where Android writes the title. */
    fun draw(cover: Bitmap, cells: Int, isDimmedForText: Boolean): Bitmap {
        val levels = levelsOf(cover, cells)
        val bitmap = createBitmap(cells * PITCH, cells * PITCH)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        levels.forEachIndexed { index, level ->
            val dimming = if (isDimmedForText) {
                (TEXT_LEVEL + (1f - TEXT_LEVEL) * (index % cells) / (cells * TEXT_WIDTH)).coerceAtMost(1f)
            } else {
                1f
            }
            // The area of the dot is its brightness. The ones that are off stay visible, as in a real display
            val radius = MAX_RADIUS * sqrt(level.pow(GAMMA) * dimming)
            val isOff = radius < OFF_RADIUS
            paint.color = if (isOff) OFF_COLOR else ON_COLOR
            canvas.drawCircle(
                (index % cells + 0.5f) * PITCH,
                (index / cells + 0.5f) * PITCH,
                if (isOff) OFF_RADIUS else radius,
                paint
            )
        }
        return bitmap
    }

    private fun levelsOf(cover: Bitmap, cells: Int): FloatArray {
        val crop = minOf(cover.width, cover.height)
        val square = Bitmap.createBitmap(cover, (cover.width - crop) / 2, (cover.height - crop) / 2, crop, crop)
        val side = cells * SAMPLES
        val pixels = IntArray(side * side)
        square.scale(side, side).getPixels(pixels, 0, side, 0, 0, side, side)
        return DotMatrix.levels(pixels, cells, SAMPLES)
    }

    private const val SAMPLES = 4
    private const val PITCH = 8
    private const val MAX_RADIUS = PITCH * 0.48f
    private const val OFF_RADIUS = PITCH * 0.12f

    /** Above 1, the middle tones get darker and the shapes stand out. */
    private const val GAMMA = 1.4f

    /** How much light is left at the left edge, and the part of the width that takes to be back. */
    private const val TEXT_LEVEL = 0.15f
    private const val TEXT_WIDTH = 0.6f
    private const val ON_COLOR = 0xFFE8E8E8.toInt()
    private const val OFF_COLOR = 0xFF333333.toInt()
}
