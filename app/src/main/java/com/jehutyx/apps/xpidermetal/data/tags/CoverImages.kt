package com.jehutyx.apps.xpidermetal.data.tags

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

object CoverImages {
    private const val MAX_SIDE = 1400
    private const val MAX_BYTES = 1_500_000

    /** As it is when any player can show it; otherwise as a smaller JPEG. Null if it isn't an image. */
    fun prepare(bytes: ByteArray): CoverImage? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val mimeType = bounds.outMimeType
        val isFine = (mimeType == "image/jpeg" || mimeType == "image/png") &&
            max(bounds.outWidth, bounds.outHeight) <= MAX_SIDE && bytes.size <= MAX_BYTES && !isTurned(bytes)
        if (isFine) return CoverImage(bytes, mimeType, bounds.outWidth, bounds.outHeight)

        // Also puts the photos of the camera upright
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = MAX_SIDE.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        CoverImage(out.toByteArray(), "image/jpeg", bitmap.width, bitmap.height).also { bitmap.recycle() }
    }.getOrNull()

    private fun isTurned(bytes: ByteArray): Boolean = runCatching {
        ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) >
            ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(false)
}
