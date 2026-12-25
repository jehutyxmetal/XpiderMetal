package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil.imageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future

/** Covers no bigger than [size], from the same cache as the rest of the app. [inMemory] is for those that come as bytes. */
@OptIn(UnstableApi::class)
internal class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
    private val inMemory: BitmapLoader,
    private val size: Int
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = inMemory.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = inMemory.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = scope.future {
        // Its pixels are read later, which a hardware bitmap doesn't allow
        val request = ImageRequest.Builder(context).data(uri).size(size).allowHardware(false).build()
        when (val result = context.imageLoader.execute(request)) {
            is SuccessResult -> result.drawable.toBitmap()
            is ErrorResult -> throw result.throwable
        }
    }
}
