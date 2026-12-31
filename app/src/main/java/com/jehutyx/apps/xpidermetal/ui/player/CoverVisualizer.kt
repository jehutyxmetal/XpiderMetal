package com.jehutyx.apps.xpidermetal.ui.player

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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.VisualizerSettings
import com.jehutyx.apps.xpidermetal.core.model.VisualizerStyle
import com.jehutyx.apps.xpidermetal.player.AudioSpectrum
import com.jehutyx.apps.xpidermetal.ui.skin.rhombus
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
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
        VisualizerStyle.LEDS -> R.string.visualizer_leds
        VisualizerStyle.FANGS -> R.string.visualizer_fangs
        VisualizerStyle.BLOB -> R.string.visualizer_blob
        VisualizerStyle.SPIRAL -> R.string.visualizer_spiral
        VisualizerStyle.RINGS -> R.string.frame_rings
        VisualizerStyle.TSIKURI -> R.string.visualizer_tsikuri
    }

/** Moves with what is heard. While paused it falls to rest and stops drawing. */
@Composable
internal fun CoverVisualizer(spectrum: AudioSpectrum, settings: VisualizerSettings, isPlaying: Boolean, modifier: Modifier = Modifier) {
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
                follow(levels, heard, seconds)
                frame = now
            }
        }
    }

    // The frame is only read here, so it redraws without recomposing
    Canvas(modifier.graphicsLayer { alpha = settings.opacity }) {
        if (frame == 0L) return@Canvas
        drawRect(Color.Black.copy(alpha = 0.38f))
        drawSpectrum(settings.style, settings.size, levels, Color.White, signal)
    }
}

/** [levels] go up at once with the beat, and down more slowly. */
internal fun follow(levels: FloatArray, heard: FloatArray, seconds: Float) {
    for (band in levels.indices) {
        levels[band] = if (heard[band] > levels[band]) {
            levels[band] + (heard[band] - levels[band]) * min(1f, seconds * 40f)
        } else {
            (levels[band] - seconds * 1.8f).coerceAtLeast(heard[band])
        }
    }
}

/** With a [scale] below 1 it is narrower and lower, and above 1 it is higher. */
internal fun DrawScope.drawSpectrum(style: VisualizerStyle, scale: Float, levels: FloatArray, color: Color, signal: Color) {
    val width = size.width * 0.88f * min(1f, scale)
    val margin = (size.width - width) / 2
    val bottom = size.height * 0.94f
    val tallest = size.height * 0.5f * scale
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
                val height = (level * size.height * min(0.7f * scale, 0.88f)).coerceAtLeast(step * 0.5f)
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
            val inner = size.minDimension * 0.2f * scale
            // Never out of the cover
            val reach = min(size.minDimension * 0.25f * scale, size.minDimension * 0.47f - inner)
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
        VisualizerStyle.LEDS -> {
            val lightHeight = step * 0.45f
            val rows = (tallest / lightHeight).toInt().coerceAtLeast(4)
            levels.forEachIndexed { band, level ->
                // The lowest one is always on
                val lit = (level * rows).roundToInt().coerceAtLeast(1)
                repeat(lit) { row ->
                    drawRect(
                        color = if (row >= rows * 0.8f) signal else color.copy(alpha = 0.55f + 0.45f * row / rows),
                        topLeft = Offset(margin + band * step + step * 0.12f, bottom - (row + 1) * lightHeight),
                        size = Size(step * 0.76f, lightHeight * 0.62f)
                    )
                }
            }
        }
        VisualizerStyle.FANGS -> {
            val reach = size.height * min(0.42f * scale, 0.48f)
            val teeth = Path()
            levels.forEachIndexed { band, level ->
                val left = margin + band * step
                val length = (level * reach).coerceAtLeast(step * 0.5f)
                teeth.moveTo(left, 0f)
                teeth.lineTo(left + step / 2, length)
                teeth.lineTo(left + step, 0f)
                teeth.close()
                // The lower ones fit between the upper ones
                teeth.moveTo(left - step / 2, size.height)
                teeth.lineTo(left, size.height - length)
                teeth.lineTo(left + step / 2, size.height)
                teeth.close()
            }
            drawPath(teeth, color.copy(alpha = 0.92f))
        }
        VisualizerStyle.BLOB -> {
            val inner = size.minDimension * 0.17f * scale
            val reach = min(size.minDimension * 0.28f * scale, size.minDimension * 0.47f - inner)
            fun shape(share: Float): Path {
                val points = List(levels.size * 2) { index ->
                    val level = levels[if (index < levels.size) index else levels.size * 2 - 1 - index]
                    val angle = (2 * PI * (index + 0.5f) / (levels.size * 2) + PI / 2).toFloat()
                    center + Offset(cos(angle), sin(angle)) * (inner + level * reach) * share
                }
                return smoothPath(points)
            }
            drawPath(shape(1f), color.copy(alpha = 0.25f))
            drawPath(shape(1f), color, style = Stroke(2.5.dp.toPx()))
            drawPath(shape(0.62f), color.copy(alpha = 0.45f), style = Stroke(1.5.dp.toPx()))
        }
        VisualizerStyle.SPIRAL -> {
            val largest = size.minDimension * min(0.44f * scale, 0.46f)
            val dots = levels.size * 5
            repeat(dots) { index ->
                val share = (index + 1f) / dots
                // The bass in the middle
                val level = levels[(share * (levels.size - 1)).toInt()]
                val angle = share * 3.5f * 2 * PI.toFloat()
                drawCircle(
                    color = if (level > 0.85f) signal else color.copy(alpha = 0.35f + 0.65f * level),
                    radius = size.minDimension * (0.005f + 0.02f * level) * min(1f, scale),
                    center = center + Offset(cos(angle), sin(angle)) * (largest * share)
                )
            }
        }
        VisualizerStyle.RINGS -> {
            val rings = 5
            val largest = size.minDimension * min(0.42f * scale, 0.44f)
            val bands = levels.size / rings
            repeat(rings) { ring ->
                val level = (ring * bands until (ring + 1) * bands).maxOf { levels[it] }
                drawCircle(
                    color = color.copy(alpha = 0.25f + 0.75f * level),
                    radius = largest * (ring + 1f) / rings * (0.88f + 0.14f * level),
                    style = Stroke((1.5f + 7f * level).dp.toPx())
                )
            }
        }
        VisualizerStyle.TSIKURI -> {
            val turns = 8
            val largest = size.minDimension * min(0.42f * scale, 0.44f)
            // The two sticks that hold the yarn
            drawLine(color.copy(alpha = 0.5f * color.alpha), center - Offset(largest, 0f), center + Offset(largest, 0f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(color.copy(alpha = 0.5f * color.alpha), center - Offset(0f, largest), center + Offset(0f, largest), 2.dp.toPx(), StrokeCap.Round)
            repeat(turns) { turn ->
                // The bass in the middle
                val from = turn * levels.size / turns
                val level = (from until max(from + 1, (turn + 1) * levels.size / turns)).maxOf { levels[it] }
                drawPath(
                    rhombus(center, largest * (turn + 1f) / turns * (0.86f + 0.14f * level)),
                    Beads.Row[turn % Beads.Row.size].copy(alpha = (0.35f + 0.65f * level) * color.alpha),
                    style = Stroke((1.5f + 6f * level).dp.toPx() * min(1f, scale))
                )
            }
            drawPath(rhombus(center, largest / turns * 0.6f), color)
        }
    }
}
