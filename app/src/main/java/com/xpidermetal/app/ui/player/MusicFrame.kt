package com.xpidermetal.app.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.LifecycleStartEffect
import com.xpidermetal.app.core.util.BeatDetector
import com.xpidermetal.app.player.AudioSpectrum
import com.xpidermetal.app.ui.theme.AlbumArtPaletteExtractor
import kotlin.math.min

/**
 * The color of the frame around the cover. While [followsMusic] it goes to another color of the cover with
 * each beat; otherwise, and while paused, it stays in the secondary one.
 */
@Composable
internal fun rememberFrameColor(albumArtUri: String?, spectrum: AudioSpectrum, isPlaying: Boolean, followsMusic: Boolean): State<Color> {
    val context = LocalContext.current.applicationContext
    val fallback = MaterialTheme.colorScheme.outline
    val colors by produceState<List<Color>>(emptyList(), albumArtUri) {
        value = AlbumArtPaletteExtractor.extractAll(context, albumArtUri)
    }
    val still = animateColorAsState(colors.firstOrNull()?.visibleAsFrame(0.4f) ?: fallback, tween(300), label = "coverFrame")
    if (!followsMusic) return still

    val steps = remember(colors) { musicColors(colors) }
    val shown = remember { mutableStateOf(still.value) }
    LifecycleStartEffect(spectrum) {
        spectrum.watch()
        onStopOrDispose { spectrum.unwatch() }
    }
    LaunchedEffect(isPlaying, steps) {
        if (!isPlaying || steps.isEmpty()) return@LaunchedEffect
        val beats = BeatDetector()
        val levels = FloatArray(AudioSpectrum.BANDS)
        var step = 0
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val seconds = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                if (!spectrum.read(levels)) levels.fill(0f)
                if (beats.update(levels, seconds)) step = (step + 1) % steps.size
                shown.value = lerp(shown.value, steps[step], min(1f, seconds * 9f))
            }
        }
    }
    LaunchedEffect(isPlaying, still.value) {
        if (isPlaying && steps.isNotEmpty()) return@LaunchedEffect
        repeat(30) { withFrameNanos { shown.value = lerp(shown.value, still.value, 0.15f) } }
        shown.value = still.value
    }
    return shown
}

/** Those of the cover that can be told apart. One with a single color changes between its tones. */
internal fun musicColors(colors: List<Color>): List<Color> {
    val distinct = mutableListOf<Color>()
    for (color in colors.map { it.visibleAsFrame(0.85f) }) {
        if (distinct.all { it.distanceTo(color) > 22.0 }) distinct += color
    }
    if (distinct.size != 1) return distinct.take(6)
    return listOf(distinct.single(), lerp(distinct.single(), Color.White, 0.45f), lerp(distinct.single(), Color.Black, 0.35f))
}

private fun Color.distanceTo(other: Color): Double {
    val a = DoubleArray(3)
    val b = DoubleArray(3)
    ColorUtils.colorToLAB(toArgb(), a)
    ColorUtils.colorToLAB(other.toArgb(), b)
    return ColorUtils.distanceEuclidean(a, b)
}

/** Same hue, but never so dark or so light that the frame blends into the background. */
private fun Color.visibleAsFrame(maxSaturation: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtMost(maxSaturation)
    hsl[2] = hsl[2].coerceIn(0.42f, 0.66f)
    return Color(ColorUtils.HSLToColor(hsl))
}
