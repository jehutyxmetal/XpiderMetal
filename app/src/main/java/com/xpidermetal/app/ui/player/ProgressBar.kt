package com.xpidermetal.app.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.util.DurationFormatter
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Collects the position itself, so that its ticks only recompose the slider. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackProgressBar(
    trackId: Long,
    positionMs: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    effect: ProgressEffect,
    onSeekTo: (Long) -> Unit
) {
    val position by positionMs.collectAsStateWithLifecycle()
    var scrubbingPosition by remember { mutableStateOf<Float?>(null) }
    val totalMs = durationMs.coerceAtLeast(1L)
    val value = scrubbingPosition ?: position.toFloat().coerceIn(0f, totalMs.toFloat())

    Slider(
        value = value,
        onValueChange = { scrubbingPosition = it },
        onValueChangeFinished = {
            scrubbingPosition?.let { onSeekTo(it.toLong()) }
            scrubbingPosition = null
        },
        valueRange = 0f..totalMs.toFloat(),
        thumb = {
            Box(
                Modifier
                    .size(width = 3.dp, height = 28.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        },
        track = {
            ProgressTrack(
                fraction = value / totalMs,
                effect = effect,
                seed = trackId,
                animate = isPlaying,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            )
        },
        modifier = Modifier.fillMaxWidth()
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(DurationFormatter.formatMs(value.toLong()), style = MaterialTheme.typography.labelSmall)
        Text(DurationFormatter.formatMs(totalMs), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun ProgressTrack(
    fraction: Float,
    effect: ProgressEffect,
    seed: Long,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val played = MaterialTheme.colorScheme.primary
    val pending = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val moves = effect == ProgressEffect.WAVE || effect == ProgressEffect.BARS
    val phase = if (animate && moves) rememberPhase() else remember { mutableFloatStateOf(0f) }
    val heights = remember(seed) { Random(seed).let { random -> List(BARS) { 0.25f + 0.6f * random.nextFloat() } } }

    // The phase is only read here, so the animation redraws without recomposing
    Canvas(modifier) {
        when (effect) {
            ProgressEffect.LINE -> {
                val y = size.height / 2
                drawLine(pending, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                drawLine(played, Offset(0f, y), Offset(size.width * fraction, y), 4.dp.toPx())
            }
            ProgressEffect.SEGMENTS -> blocks(SEGMENTS, fraction, played, pending) { 10.dp.toPx() }
            ProgressEffect.BARS -> blocks(BARS, fraction, played, pending) { index ->
                val beat = if (index < fraction * BARS) 0.15f * sin(phase.value * 2 + index * 1.7f) else 0f
                size.height * (heights[index] + beat)
            }
            ProgressEffect.WAVE -> wave(fraction, phase.value, played, pending)
            ProgressEffect.DOTS -> {
                val step = size.width / DOTS
                repeat(DOTS) { index ->
                    val on = index < fraction * DOTS
                    drawCircle(
                        color = if (on) played else pending,
                        radius = if (on) 2.5.dp.toPx() else 1.5.dp.toPx(),
                        center = Offset((index + 0.5f) * step, size.height / 2)
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberPhase(): State<Float> = rememberInfiniteTransition(label = "progress").animateFloat(
    initialValue = 0f,
    targetValue = (2 * PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(durationMillis = 1600, easing = LinearEasing)),
    label = "phase"
)

private fun DrawScope.blocks(count: Int, fraction: Float, played: Color, pending: Color, height: (Int) -> Float) {
    val gap = 2.dp.toPx()
    val width = (size.width - gap * (count - 1)) / count
    repeat(count) { index ->
        val blockHeight = height(index)
        drawRect(
            color = if (index < fraction * count) played else pending,
            topLeft = Offset(index * (width + gap), (size.height - blockHeight) / 2),
            size = Size(width, blockHeight)
        )
    }
}

private fun DrawScope.wave(fraction: Float, phase: Float, played: Color, pending: Color) {
    val y = size.height / 2
    val end = size.width * fraction
    drawLine(pending, Offset(end, y), Offset(size.width, y), 2.dp.toPx())
    if (end <= 0f) return
    val amplitude = 6.dp.toPx()
    val length = 28.dp.toPx()
    val path = Path().apply {
        moveTo(0f, y - amplitude * sin(phase))
        var x = 0f
        while (x < end) {
            x = (x + 2.dp.toPx()).coerceAtMost(end)
            lineTo(x, y + amplitude * sin((x / length * 2 * PI).toFloat() - phase))
        }
    }
    drawPath(path, played, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
}

private const val SEGMENTS = 48
private const val BARS = 56
private const val DOTS = 40
