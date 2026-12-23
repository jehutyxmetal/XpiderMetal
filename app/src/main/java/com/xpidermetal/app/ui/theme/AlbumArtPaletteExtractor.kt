package com.xpidermetal.app.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.imageLoader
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

    suspend fun extract(context: Context, artworkUri: String?): DynamicArtColors? {
        val palette = paletteOf(context, artworkUri) ?: return null
        val vibrant = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: return null
        val darkBg = palette.darkMutedSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: 0xFF141418.toInt()
        return DynamicArtColors(
            primary = Color(vibrant),
            secondary = Color(palette.secondary ?: vibrant),
            container = Color(darkBg)
        )
    }

    /** The secondary color, as [extract] gives it, and then the others, those that cover the most first. */
    suspend fun extractAll(context: Context, artworkUri: String?): List<Color> {
        val palette = paletteOf(context, artworkUri) ?: return emptyList()
        val first = palette.secondary ?: palette.vibrantSwatch?.rgb ?: palette.lightVibrantSwatch?.rgb
        return (listOfNotNull(first) + palette.swatches.sortedByDescending { it.population }.map { it.rgb }).distinct().map(::Color)
    }

    private val Palette.secondary: Int? get() = mutedSwatch?.rgb ?: darkVibrantSwatch?.rgb

    private suspend fun paletteOf(context: Context, artworkUri: String?): Palette? = withContext(Dispatchers.IO) {
        if (artworkUri.isNullOrBlank()) return@withContext null
        val request = ImageRequest.Builder(context)
            .data(artworkUri)
            .allowHardware(false)
            .size(200)
            .build()
        val result = runCatching { context.imageLoader.execute(request) }.getOrNull() as? SuccessResult
        val bitmap: Bitmap = (result?.drawable as? BitmapDrawable)?.bitmap ?: return@withContext null
        Palette.from(bitmap).maximumColorCount(12).generate()
    }
}
