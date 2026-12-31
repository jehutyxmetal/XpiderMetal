package com.jehutyx.apps.xpidermetal.ui.player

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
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
            // That one has its own
            val color = if (effect == ProgressEffect.NOTHING) Color.Transparent else MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .size(width = 3.dp, height = 28.dp)
                    .background(color)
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
    val signal = LocalXpiderTokens.current.signal
    val moves = effect in MOVING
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
            ProgressEffect.CAPSULE -> capsule(fraction, played, pending)
            ProgressEffect.TICKS -> ticks(fraction, played, pending)
            ProgressEffect.PULSE -> pulse(fraction, phase.value, played, pending)
            ProgressEffect.ZIGZAG -> zigzag(fraction, played, pending)
            ProgressEffect.COMET -> comet(fraction, phase.value, played, pending)
            ProgressEffect.STRING -> string(fraction, phase.value, played, pending)
            ProgressEffect.DIAMONDS -> diamonds(fraction, played, pending)
            ProgressEffect.TAPE -> tape(fraction, phase.value, played, pending)
            ProgressEffect.NOTHING -> matrix(fraction, heights, played, signal)
            ProgressEffect.BEADS -> beads(fraction, pending)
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

private fun DrawScope.capsule(fraction: Float, played: Color, pending: Color) {
    val height = 12.dp.toPx()
    val top = (size.height - height) / 2
    val radius = CornerRadius(height / 2)
    drawRoundRect(pending, Offset(0f, top), Size(size.width, height), radius)
    // Never narrower than its round ends
    if (fraction > 0f) drawRoundRect(played, Offset(0f, top), Size((size.width * fraction).coerceAtLeast(height), height), radius)
}

/** Like a ruler. */
private fun DrawScope.ticks(fraction: Float, played: Color, pending: Color) {
    val stroke = 2.dp.toPx()
    val step = (size.width - stroke) / (TICKS - 1)
    repeat(TICKS) { index ->
        val height = if (index % 5 == 0) 22.dp.toPx() else 10.dp.toPx()
        val x = stroke / 2 + index * step
        drawLine(
            color = if (index <= fraction * (TICKS - 1)) played else pending,
            start = Offset(x, (size.height - height) / 2),
            end = Offset(x, (size.height + height) / 2),
            strokeWidth = stroke
        )
    }
}

/** Heartbeats, up to where the song goes. */
private fun DrawScope.pulse(fraction: Float, phase: Float, played: Color, pending: Color) {
    val y = size.height / 2
    val end = size.width * fraction
    drawLine(pending, Offset(end, y), Offset(size.width, y), 2.dp.toPx())
    if (end <= 0f) return
    val length = 64.dp.toPx()
    val reach = size.height * 0.44f
    val shift = (phase / (2 * PI)).toFloat()
    val path = Path().apply {
        moveTo(0f, y - reach * heartbeat(shift % 1f))
        var x = 0f
        while (x < end) {
            x = (x + 1.dp.toPx()).coerceAtMost(end)
            lineTo(x, y - reach * heartbeat((x / length + shift) % 1f))
        }
    }
    drawPath(path, played, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** From -1 to 1, for [at] from 0 to 1 within one beat. */
private fun heartbeat(at: Float): Float {
    for (i in 1 until BEAT.size) {
        val (toX, toY) = BEAT[i]
        if (at > toX) continue
        val (fromX, fromY) = BEAT[i - 1]
        return fromY + (toY - fromY) * (at - fromX) / (toX - fromX)
    }
    return 0f
}

private val BEAT = listOf(
    0f to 0f, 0.36f to 0f, 0.42f to 0.22f, 0.48f to 0f, 0.52f to -0.25f, 0.57f to 1f, 0.63f to -0.75f, 0.68f to 0f,
    0.78f to 0.3f, 0.86f to 0f, 1f to 0f
)

/** The dots of each column are lit as far from the middle as its height says; the playhead is a whole one. */
private fun DrawScope.matrix(fraction: Float, heights: List<Float>, played: Color, signal: Color) {
    val step = size.width / MATRIX_COLUMNS
    val head = (fraction * MATRIX_COLUMNS).toInt().coerceIn(0, MATRIX_COLUMNS - 1)
    val radius = minOf(step, size.height / MATRIX_ROWS) * 0.36f
    repeat(MATRIX_COLUMNS) { column ->
        val reach = (heights[column] * (MATRIX_ROWS / 2 + 1)).toInt()
        repeat(MATRIX_ROWS) { row ->
            val isLit = abs(row - MATRIX_ROWS / 2) <= reach
            drawCircle(
                color = when {
                    column == head -> signal
                    !isLit -> played.copy(alpha = 0.1f)
                    column < head -> played
                    else -> played.copy(alpha = 0.32f)
                },
                radius = radius,
                center = Offset((column + 0.5f) * step, size.height * (row + 0.5f) / MATRIX_ROWS)
            )
        }
    }
}

private fun DrawScope.zigzag(fraction: Float, played: Color, pending: Color) {
    val step = size.width / ZIGZAGS
    val reach = 7.dp.toPx()
    val path = Path().apply {
        moveTo(0f, size.height / 2)
        repeat(ZIGZAGS) { index ->
            lineTo((index + 0.5f) * step, size.height / 2 + if (index % 2 == 0) -reach else reach)
        }
        lineTo(size.width, size.height / 2)
    }
    val end = size.width * fraction
    clipRect(left = end) { drawPath(path, pending, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Miter)) }
    clipRect(right = end) { drawPath(path, played, style = Stroke(3.dp.toPx(), join = StrokeJoin.Miter)) }
}

private fun DrawScope.comet(fraction: Float, phase: Float, played: Color, pending: Color) {
    val y = size.height / 2
    val end = size.width * fraction
    drawLine(pending, Offset(end, y), Offset(size.width, y), 1.5.dp.toPx())
    if (end <= 0f) return
    val tail = Path().apply {
        moveTo(0f, y)
        lineTo(end, y - 6.dp.toPx())
        lineTo(end, y + 6.dp.toPx())
        close()
    }
    drawPath(tail, Brush.horizontalGradient(listOf(played.copy(alpha = 0.12f), played), startX = 0f, endX = end))
    drawCircle(played.copy(alpha = 0.25f), (10f + 2f * sin(phase)).dp.toPx(), Offset(end, y))
    drawCircle(played, 6.dp.toPx(), Offset(end, y))
}

private fun DrawScope.string(fraction: Float, phase: Float, played: Color, pending: Color) {
    val y = size.height / 2
    val end = size.width * fraction
    drawLine(pending, Offset(end, y), Offset(size.width, y), 1.5.dp.toPx())
    if (end <= 0f) return
    // Still at both ends, with one belly for each stretch
    val bellies = (end / 72.dp.toPx()).roundToInt().coerceAtLeast(1)
    fun line(swing: Float) = Path().apply {
        moveTo(0f, y)
        var x = 0f
        while (x < end) {
            x = (x + 2.dp.toPx()).coerceAtMost(end)
            lineTo(x, y + swing * sin((x / end * bellies * PI).toFloat()))
        }
    }
    val reach = 9.dp.toPx()
    drawPath(line(reach * cos(phase * 2 + 1f)), played.copy(alpha = 0.35f), style = Stroke(1.5.dp.toPx()))
    drawPath(line(reach * cos(phase * 2)), played, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.diamonds(fraction: Float, played: Color, pending: Color) {
    val step = size.width / DIAMONDS
    repeat(DIAMONDS) { index ->
        val isOn = index < fraction * DIAMONDS
        val half = if (isOn) minOf(step * 0.48f, 7.dp.toPx()) else minOf(step * 0.3f, 4.dp.toPx())
        drawDiamond(SolidColor(if (isOn) played else pending), Offset((index + 0.5f) * step, size.height / 2), half, half)
    }
}

internal fun DrawScope.drawDiamond(brush: Brush, center: Offset, halfWidth: Float, halfHeight: Float) = drawPath(
    Path().apply {
        moveTo(center.x, center.y - halfHeight)
        lineTo(center.x + halfWidth, center.y)
        lineTo(center.x, center.y + halfHeight)
        lineTo(center.x - halfWidth, center.y)
        close()
    },
    brush
)

/** The big ones come with the changes of color. */
private fun DrawScope.beads(fraction: Float, pending: Color) {
    val y = size.height / 2
    val step = size.width / BEADS
    drawLine(pending, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    repeat(BEADS) { index ->
        val isOn = index < fraction * BEADS
        val largest = minOf(step * 0.48f, 6.dp.toPx())
        val radius = largest * if (index % 4 == 0) 1f else 0.7f
        val at = Offset((index + 0.5f) * step, y)
        drawCircle(if (isOn) Beads.Row[index / 4 % Beads.Row.size] else pending, if (isOn) radius else radius * 0.6f, at)
        if (isOn) drawCircle(Color.White.copy(alpha = 0.7f), radius * 0.28f, at - Offset(radius, radius) * 0.3f)
    }
}

private fun DrawScope.tape(fraction: Float, phase: Float, played: Color, pending: Color) {
    val y = size.height / 2
    val full = size.height / 2
    val hub = full * 0.42f
    val left = Offset(full, y)
    val right = Offset(size.width - full, y)
    val end = left.x + (right.x - left.x) * fraction
    drawLine(played, left, Offset(end, y), 3.dp.toPx())
    drawLine(pending, Offset(end, y), right, 1.5.dp.toPx())
    listOf(left to 1f - fraction, right to fraction).forEach { (center, share) ->
        // It is the area that goes from one to the other
        val radius = sqrt(hub * hub + (full * full - hub * hub) * share)
        drawCircle(played, (radius + hub * 0.8f) / 2, center, style = Stroke(radius - hub * 0.8f))
        repeat(3) { spoke ->
            val angle = phase + spoke * (2 * PI / 3).toFloat()
            drawLine(played, center, center + Offset(cos(angle), sin(angle)) * (hub * 0.8f), 1.5.dp.toPx())
        }
    }
}

/** Those that are drawn again and again while the song plays. */
private val MOVING = setOf(
    ProgressEffect.WAVE, ProgressEffect.BARS, ProgressEffect.PULSE, ProgressEffect.COMET, ProgressEffect.STRING, ProgressEffect.TAPE
)
private const val ZIGZAGS = 36
private const val DIAMONDS = 26
private const val BEADS = 36
private const val MATRIX_COLUMNS = 52
private const val MATRIX_ROWS = 5
private const val TICKS = 51
private const val SEGMENTS = 48
private const val BARS = 56
private const val DOTS = 40
