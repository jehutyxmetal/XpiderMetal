package com.xpidermetal.app.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DynamicArtColors(
    val primary: Color,
    val secondary: Color,
    val container: Color
)

object AlbumArtPaletteExtractor {

    suspend fun extract(context: Context, artworkUri: String?): DynamicArtColors? =
        withContext(Dispatchers.IO) {
            if (artworkUri.isNullOrBlank()) return@withContext null
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(artworkUri)
                .allowHardware(false)
                .size(200)
                .build()

            val result = runCatching { loader.execute(request) }.getOrNull() as? SuccessResult
                ?: return@withContext null
            val bitmap: Bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@withContext null

            val palette = Palette.from(bitmap).maximumColorCount(12).generate()
            val vibrant = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: return@withContext null
            val muted = palette.mutedSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: vibrant
            val darkBg = palette.darkMutedSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: 0xFF141418.toInt()

            DynamicArtColors(
                primary = Color(vibrant),
                secondary = Color(muted),
                container = Color(darkBg)
            )
        }
}
