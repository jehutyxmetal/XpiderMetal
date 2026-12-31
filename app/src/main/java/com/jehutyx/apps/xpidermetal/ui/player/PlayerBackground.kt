package com.jehutyx.apps.xpidermetal.ui.player

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.BackgroundEffect
import com.jehutyx.apps.xpidermetal.core.model.BackgroundSettings
import com.jehutyx.apps.xpidermetal.player.DotMatrixArt
import com.jehutyx.apps.xpidermetal.ui.theme.AlbumArtPaletteExtractor
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@get:StringRes
internal val BackgroundEffect.label: Int
    get() = when (this) {
        BackgroundEffect.PICTURE -> R.string.background_picture
        BackgroundEffect.BLUR -> R.string.background_blur
        BackgroundEffect.MONOCHROME -> R.string.background_monochrome
        BackgroundEffect.DOTS -> R.string.visualizer_matrix
        BackgroundEffect.FADE -> R.string.background_fade
        BackgroundEffect.COLOR -> R.string.background_color
        BackgroundEffect.NONE -> R.string.background_none
    }

/** Fills its place with the cover as [settings] say, always calm enough to read on it. */
@Composable
internal fun PlayerBackground(albumArtUri: String?, settings: BackgroundSettings, modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.background
    if (settings.effect == BackgroundEffect.COLOR) {
        val color by animateColorAsState(darkColorOf(albumArtUri), label = "background")
        Box(modifier.fillMaxSize().background(color))
        return
    }
    // Without a picture of its own, what is behind all the screens is seen
    val under = if (settings.effect.showsPicture) base else LocalXpiderTokens.current.screen
    Box(modifier.fillMaxSize().clipToBounds().background(under)) {
        if (!settings.effect.showsPicture) return@Box
        when (settings.effect) {
            BackgroundEffect.BLUR -> BlurredCover(albumArtUri)
            BackgroundEffect.DOTS -> DottedCover(albumArtUri)
            else -> AsyncImage(
                model = albumArtUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = if (settings.effect == BackgroundEffect.MONOCHROME) grayscale else null,
                modifier = Modifier.fillMaxSize()
            )
        }
        val scrim = base.copy(alpha = 1f - settings.visibility)
        // The top has no small text, so more of the cover can be seen there
        val top = base.copy(alpha = (1f - 1.5f * settings.visibility).coerceAtLeast(0f))
        Box(
            Modifier.fillMaxSize().then(
                if (settings.effect == BackgroundEffect.FADE) {
                    Modifier.background(Brush.verticalGradient(0f to top, 0.75f to base))
                } else {
                    Modifier.background(scrim)
                }
            )
        )
    }
}

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Before Android 12 there is no blur, but a tiny picture made this big looks much the same. */
@Composable
private fun BlurredCover(albumArtUri: String?) {
    val context = LocalContext.current
    val request = remember(albumArtUri) {
        ImageRequest.Builder(context).data(albumArtUri).size(32).precision(Precision.EXACT).build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().blur(24.dp)
    )
}

@Composable
private fun DottedCover(albumArtUri: String?) {
    val context = LocalContext.current.applicationContext
    val dots by produceState<ImageBitmap?>(null, albumArtUri) {
        value = withContext(Dispatchers.Default) {
            val request = ImageRequest.Builder(context).data(albumArtUri).allowHardware(false).size(DOTS * 4).build()
            context.imageLoader.execute(request).drawable?.toBitmap()
                ?.let { DotMatrixArt.draw(it, DOTS, isDimmedForText = false).asImageBitmap() }
        }
    }
    dots?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
}

@Composable
private fun darkColorOf(albumArtUri: String?) = LocalContext.current.applicationContext.let { context ->
    val color by produceState(AlbumArtPaletteExtractor.lastDarkOf(albumArtUri), albumArtUri) {
        value = AlbumArtPaletteExtractor.extractDark(context, albumArtUri)
    }
    color
}

private const val DOTS = 64

/** While it is shown, for a dark screen in a light theme. */
@Composable
internal fun LightSystemBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        val wereDark = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = wereDark }
    }
}
