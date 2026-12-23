package com.xpidermetal.app.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.xpidermetal.app.core.util.DotMatrix
import java.util.concurrent.Executor
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The covers of the media notification, as a monochrome dot matrix.
 *
 * Android draws that notification and takes its colors from the cover, so a cover in black and
 * white is what makes the whole card follow the Nothing design.
 */
@OptIn(UnstableApi::class)
class DotMatrixBitmapLoader(
    private val covers: BitmapLoader,
    private val executor: Executor,
    /** For the songs without a cover. */
    private val logo: () -> Bitmap
) : BitmapLoader {

    private var lastKey: Any? = null
    private var lastCover: ListenableFuture<Bitmap>? = null

    override fun supportsMimeType(mimeType: String): Boolean = covers.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = covers.decodeBitmap(data).toDots()

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = covers.loadBitmap(uri).toDots()

    /** The session and the notification ask for the same cover again on every change of the player. */
    @Synchronized
    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap> {
        val key: Any = metadata.artworkData?.contentHashCode() ?: metadata.artworkUri ?: NO_COVER
        lastCover?.takeIf { key == lastKey }?.let { return it }
        val cover = covers.loadBitmapFromMetadata(metadata)?.toDots()
            ?: Futures.submit<Bitmap>({ drawLogo() }, executor)
        val coverOrLogo = Futures.catching(cover, Exception::class.java, { drawLogo() }, executor)
        lastKey = key
        lastCover = coverOrLogo
        return coverOrLogo
    }

    private fun ListenableFuture<Bitmap>.toDots(): ListenableFuture<Bitmap> =
        Futures.transform(this, { cover -> draw(levelsOf(cover)) }, executor)

    private fun levelsOf(cover: Bitmap): FloatArray {
        val crop = minOf(cover.width, cover.height)
        val square = Bitmap.createBitmap(cover, (cover.width - crop) / 2, (cover.height - crop) / 2, crop, crop)
        val side = CELLS * SAMPLES
        val pixels = IntArray(side * side)
        square.scale(side, side).getPixels(pixels, 0, side, 0, 0, side, side)
        return DotMatrix.levels(pixels, CELLS, SAMPLES)
    }

    private fun drawLogo(): Bitmap = draw(levelsOf(logo()))

    private fun draw(levels: FloatArray): Bitmap {
        val bitmap = createBitmap(CELLS * PITCH, CELLS * PITCH)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        levels.forEachIndexed { index, level ->
            // Android writes the title on the left, over the cover
            val dimming = (TEXT_LEVEL + (1f - TEXT_LEVEL) * (index % CELLS) / (CELLS * TEXT_WIDTH)).coerceAtMost(1f)
            // The area of the dot is its brightness. The ones that are off stay visible, as in a real display
            val radius = MAX_RADIUS * sqrt(level.pow(GAMMA) * dimming)
            val isOff = radius < OFF_RADIUS
            paint.color = if (isOff) OFF_COLOR else ON_COLOR
            canvas.drawCircle(
                (index % CELLS + 0.5f) * PITCH,
                (index / CELLS + 0.5f) * PITCH,
                if (isOff) OFF_RADIUS else radius,
                paint
            )
        }
        return bitmap
    }

    private companion object {
        const val NO_COVER = "no cover"
        const val CELLS = 96
        const val SAMPLES = 4
        const val PITCH = 8
        const val MAX_RADIUS = PITCH * 0.48f
        const val OFF_RADIUS = PITCH * 0.12f

        /** Above 1, the middle tones get darker and the shapes stand out. */
        const val GAMMA = 1.4f

        /** How much light is left at the left edge, and the part of the width that takes to be back. */
        const val TEXT_LEVEL = 0.15f
        const val TEXT_WIDTH = 0.6f
        const val ON_COLOR = 0xFFE8E8E8.toInt()
        const val OFF_COLOR = 0xFF333333.toInt()
    }
}
