package com.jehutyx.apps.xpidermetal.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class DynamicArtColors(
    val primary: Color,
    val secondary: Color,
    val container: Color
)

object AlbumArtPaletteExtractor {
    private val lastColors = LruCache<String, List<Color>>(32)

    private val lastDark = LruCache<String, Color>(32)

    /** For a cover whose color is not known. */
    private val noDark = Color(0xFF141418)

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

    /** What [extractAll] found the last time, to have something to show at once. */
    fun lastColorsOf(artworkUri: String?): List<Color> = artworkUri?.let(lastColors::get).orEmpty()

    /** The secondary color, as [extract] gives it, and then the others, those that cover the most first. */
    suspend fun extractAll(context: Context, artworkUri: String?): List<Color> {
        val palette = paletteOf(context, artworkUri) ?: return emptyList()
        val first = palette.secondary ?: palette.vibrantSwatch?.rgb ?: palette.lightVibrantSwatch?.rgb
        return (listOfNotNull(first) + palette.swatches.sortedByDescending { it.population }.map { it.rgb }).distinct().map(::Color)
            .also { if (artworkUri != null) lastColors.put(artworkUri, it) }
    }

    /** The colors that cover the most, as they are written in the web: "#1A2B3C". */
    suspend fun mainColors(context: Context, artworkUri: String?): List<String> =
        paletteOf(context, artworkUri)?.swatches.orEmpty().sortedByDescending { it.population }.take(5)
            .map { String.format(Locale.US, "#%06X", it.rgb and 0xFFFFFF) }

    /** What [extractDark] found the last time, to have something to show at once. */
    fun lastDarkOf(artworkUri: String?): Color = artworkUri?.let(lastDark::get) ?: noDark

    /** The main color of the cover in its dark tone, where light text can always be read. */
    suspend fun extractDark(context: Context, artworkUri: String?): Color {
        val palette = paletteOf(context, artworkUri) ?: return noDark
        val swatch = palette.darkVibrantSwatch ?: palette.darkMutedSwatch ?: palette.dominantSwatch ?: return noDark
        return darkened(swatch.rgb).also { if (artworkUri != null) lastDark.put(artworkUri, it) }
    }

    /** The same hue, neither so light that the text is lost nor so dark that it looks black. */
    internal fun darkened(rgb: Int): Color {
        val hsl = FloatArray(3)
        ColorUtils.RGBToHSL(rgb shr 16 and 0xFF, rgb shr 8 and 0xFF, rgb and 0xFF, hsl)
        return Color.hsl(hsl[0].coerceIn(0f, 360f), hsl[1], hsl[2].coerceIn(0.08f, 0.16f))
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
