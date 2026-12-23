package com.xpidermetal.app.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.VisualizerStyle
import com.xpidermetal.app.player.AudioSpectrum
import com.xpidermetal.app.ui.theme.LocalXpiderTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@get:StringRes
internal val VisualizerStyle.label: Int
    get() = when (this) {
        VisualizerStyle.MATRIX -> R.string.visualizer_matrix
        VisualizerStyle.BARS -> R.string.effect_bars
        VisualizerStyle.MIRROR -> R.string.visualizer_mirror
        VisualizerStyle.WAVE -> R.string.effect_wave
        VisualizerStyle.RADIAL -> R.string.visualizer_radial
    }

/** Moves with what is heard. While paused it falls to rest and stops drawing. */
@Composable
internal fun CoverVisualizer(spectrum: AudioSpectrum, style: VisualizerStyle, isPlaying: Boolean, modifier: Modifier = Modifier) {
    val levels = remember { FloatArray(AudioSpectrum.BANDS) }
    var frame by remember { mutableLongStateOf(0L) }
    val plays by rememberUpdatedState(isPlaying)
    val signal = LocalXpiderTokens.current.signal

    LifecycleStartEffect(spectrum) {
        spectrum.watch()
        onStopOrDispose { spectrum.unwatch() }
    }
    LaunchedEffect(isPlaying) {
        val heard = FloatArray(AudioSpectrum.BANDS)
        var last = withFrameNanos { it }
        while (plays || levels.any { it > 0f }) {
            withFrameNanos { now ->
                val seconds = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                if (!plays || !spectrum.read(heard)) heard.fill(0f)
                for (band in levels.indices) {
                    // Up at once with the beat, and down more slowly
                    levels[band] = if (heard[band] > levels[band]) {
                        levels[band] + (heard[band] - levels[band]) * min(1f, seconds * 40f)
                    } else {
                        (levels[band] - seconds * 1.8f).coerceAtLeast(heard[band])
                    }
                }
                frame = now
            }
        }
    }

    // The frame is only read here, so it redraws without recomposing
    Canvas(modifier) {
        if (frame == 0L) return@Canvas
        drawRect(Color.Black.copy(alpha = 0.38f))
        drawSpectrum(style, levels, Color.White, signal)
    }
}

internal fun DrawScope.drawSpectrum(style: VisualizerStyle, levels: FloatArray, color: Color, signal: Color) {
    val margin = size.width * 0.06f
    val width = size.width - 2 * margin
    val bottom = size.height - margin
    val tallest = size.height * 0.5f
    val step = width / levels.size
    when (style) {
        VisualizerStyle.MATRIX -> {
            val rows = (tallest / step).toInt().coerceAtLeast(3)
            levels.forEachIndexed { band, level ->
                val lit = (level * rows).roundToInt()
                repeat(rows) { row ->
                    drawCircle(
                        color = when {
                            row >= lit -> color.copy(alpha = 0.14f)
                            row == rows - 1 -> signal
                            else -> color
                        },
                        radius = step * 0.32f,
                        center = Offset(margin + (band + 0.5f) * step, bottom - (row + 0.5f) * step)
                    )
                }
            }
        }
        VisualizerStyle.BARS -> levels.forEachIndexed { band, level ->
            val height = (level * tallest).coerceAtLeast(step * 0.6f)
            drawRoundRect(
                color = color,
                topLeft = Offset(margin + band * step + step * 0.2f, bottom - height),
                size = Size(step * 0.6f, height),
                cornerRadius = CornerRadius(step * 0.3f)
            )
        }
        VisualizerStyle.MIRROR -> {
            // Low in the middle and high towards both sides
            val bars = levels.size
            repeat(bars) { index ->
                val fromCenter = abs(index - (bars - 1) / 2f)
                val level = levels[(fromCenter * 2).toInt().coerceAtMost(bars - 1)]
                val height = (level * size.height * 0.7f).coerceAtLeast(step * 0.5f)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(margin + index * step + step * 0.25f, (size.height - height) / 2),
                    size = Size(step * 0.5f, height),
                    cornerRadius = CornerRadius(step * 0.25f)
                )
            }
        }
        VisualizerStyle.WAVE -> {
            fun x(band: Int) = size.width * band / (levels.size - 1)
            fun y(band: Int) = bottom - levels[band] * tallest
            val line = Path().apply {
                moveTo(0f, y(0))
                for (band in 1 until levels.size) {
                    val middle = (x(band - 1) + x(band)) / 2
                    cubicTo(middle, y(band - 1), middle, y(band), x(band), y(band))
                }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, color.copy(alpha = 0.22f))
            drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        VisualizerStyle.RADIAL -> {
            val inner = size.minDimension * 0.2f
            val reach = size.minDimension * 0.25f
            val rays = levels.size * 2
            val stroke = (2 * PI * inner / rays * 0.5f).toFloat()
            repeat(rays) { ray ->
                // Both halves are the same, so that the circle closes
                val level = levels[if (ray < levels.size) ray else rays - 1 - ray]
                val angle = (2 * PI * (ray + 0.5f) / rays + PI / 2).toFloat()
                val direction = Offset(cos(angle), sin(angle))
                drawLine(
                    color = color,
                    start = center + direction * inner,
                    end = center + direction * (inner + stroke + level * reach),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
