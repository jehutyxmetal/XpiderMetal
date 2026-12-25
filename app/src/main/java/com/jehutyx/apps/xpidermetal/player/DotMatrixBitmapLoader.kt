package com.jehutyx.apps.xpidermetal.player

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor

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

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = covers.loadBitmap(CarCovers.originalOf(uri)).toDots()

    /** The session and the notification ask for the same cover again on every change of the player. */
    @Synchronized
    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap> {
        val key: Any = metadata.artworkData?.contentHashCode() ?: metadata.artworkUri ?: NO_COVER
        lastCover?.takeIf { key == lastKey }?.let { return it }
        // Not what the car gets, which is drawn already
        val original = metadata.artworkUri?.takeIf { metadata.artworkData == null }?.let(CarCovers::originalOf)
        val cover = (original?.let(covers::loadBitmap) ?: covers.loadBitmapFromMetadata(metadata))?.toDots()
            ?: Futures.submit<Bitmap>({ drawLogo() }, executor)
        val coverOrLogo = Futures.catching(cover, Exception::class.java, { drawLogo() }, executor)
        lastKey = key
        lastCover = coverOrLogo
        return coverOrLogo
    }

    private fun ListenableFuture<Bitmap>.toDots(): ListenableFuture<Bitmap> =
        Futures.transform(this, { cover -> DotMatrixArt.draw(cover, CELLS, isDimmedForText = true) }, executor)

    private fun drawLogo(): Bitmap = DotMatrixArt.draw(logo(), CELLS, isDimmedForText = true)

    private companion object {
        const val NO_COVER = "no cover"
        const val CELLS = 96
    }
}
