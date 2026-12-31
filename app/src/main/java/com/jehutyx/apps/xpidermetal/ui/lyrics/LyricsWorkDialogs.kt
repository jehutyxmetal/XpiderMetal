package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.cardBorder
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Time enough to see what the dialog says, for work that takes less. */
internal const val WORK_DIALOG_MS = 800L

/** A magnifying glass goes over the lines of a text. */
@Composable
internal fun SearchingLyricsDialog(song: String, onBackground: (() -> Unit)?, onCancel: () -> Unit) =
    WorkDialog(stringResource(R.string.lyrics_finder_searching), song, onCancel, onBackground) { SearchingAnimation(it) }

/** A pen writes the lines. It can't be cancelled: the file would be left half written. */
@Composable
internal fun SavingLyricsDialog(song: String, isUpload: Boolean = false) = WorkDialog(
    title = stringResource(if (isUpload) R.string.lyrics_upload_uploading else R.string.lyrics_saving),
    detail = song,
    onCancel = null
) { modifier ->
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = ink.copy(alpha = 0.16f)
    val phase = rememberLoop(1_500)
    Canvas(modifier) { writing(phase.value, ink, faint) }
}

/** The label of the song is filled in. It can't be cancelled either, but it can go on by itself. */
@Composable
internal fun SavingTagsDialog(title: String, song: String, onBackground: (() -> Unit)?) = WorkDialog(title, song, onCancel = null, onBackground) { modifier ->
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = ink.copy(alpha = 0.16f)
    val signal = LocalXpiderTokens.current.signal
    val phase = rememberLoop(2_000)
    Canvas(modifier) { labelling(phase.value, ink, faint, signal) }
}

/** The sound comes in, and leaves as lines of text in their place. */
@Composable
internal fun AiSyncDialog(engine: String, onBackground: () -> Unit, onCancel: () -> Unit) =
    WorkDialog(stringResource(R.string.ai_working), engine, onCancel, onBackground) { modifier ->
        val ink = MaterialTheme.colorScheme.onSurface
        val faint = ink.copy(alpha = 0.16f)
        val signal = LocalXpiderTokens.current.signal
        val phase = rememberLoop(4_000)
        Canvas(modifier) { thinking(phase.value, ink, faint, signal) }
    }

/** A brush goes over a canvas and leaves a landscape where there were lines of text. */
@Composable
internal fun PaintingDialog(song: String, onCancel: () -> Unit) =
    WorkDialog(stringResource(R.string.song_image_working), song, onCancel) { modifier ->
        val ink = MaterialTheme.colorScheme.onSurface
        val faint = ink.copy(alpha = 0.16f)
        val signal = LocalXpiderTokens.current.signal
        val phase = rememberLoop(5_000)
        Canvas(modifier) { painting(phase.value, ink, faint, signal) }
    }

private fun DrawScope.painting(phase: Float, ink: Color, faint: Color, signal: Color) {
    val side = size.height
    val left = (size.width - side) / 2
    val line = 2.dp.toPx()
    // Painted during most of the turn, and seen whole for the rest
    val painted = (phase / 0.8f).coerceAtMost(1f)
    val edge = left + side * painted
    repeat(5) { row ->
        val y = side * (0.2f + row * 0.15f)
        val end = left + side * (if (row % 2 == 0) 0.88f else 0.66f)
        val start = maxOf(edge, left + side * 0.12f)
        if (start < end) drawLine(faint, Offset(start, y), Offset(end, y), line * 2, StrokeCap.Round)
    }
    clipRect(left = left, top = 0f, right = edge, bottom = side) {
        drawCircle(signal, radius = side * 0.11f, center = Offset(left + side * 0.7f, side * 0.3f))
        val far = Path().apply {
            moveTo(left, side * 0.72f)
            lineTo(left + side * 0.28f, side * 0.4f)
            lineTo(left + side * 0.5f, side * 0.66f)
            lineTo(left + side * 0.72f, side * 0.48f)
            lineTo(left + side, side * 0.74f)
            lineTo(left + side, side)
            lineTo(left, side)
            close()
        }
        drawPath(far, ink.copy(alpha = 0.4f))
        val near = Path().apply {
            moveTo(left, side * 0.88f)
            lineTo(left + side * 0.42f, side * 0.7f)
            lineTo(left + side, side * 0.92f)
            lineTo(left + side, side)
            lineTo(left, side)
            close()
        }
        drawPath(near, ink)
    }
    drawRect(ink, topLeft = Offset(left, 0f), size = Size(side, side), style = Stroke(line))
    if (painted < 1f) {
        // The hand goes up and down while it moves forward
        val tip = Offset(edge, side * (0.5f + 0.38f * sin(painted * 14 * PI.toFloat())))
        drawLine(ink, tip, tip + Offset(side * 0.2f, -side * 0.26f), line * 2.5f, StrokeCap.Round)
        drawCircle(signal, radius = line * 2.5f, center = tip)
    }
}

@Composable
internal fun SearchingAnimation(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = ink.copy(alpha = 0.2f)
    val phase = rememberLoop(3_200)
    Canvas(modifier) { searching(phase.value, ink, faint) }
}

@Composable
private fun WorkDialog(
    title: String,
    detail: String,
    onCancel: (() -> Unit)?,
    /** Leaves it among the tasks. */
    onBackground: (() -> Unit)? = null,
    animation: @Composable (Modifier) -> Unit
) {
    val tokens = LocalXpiderTokens.current
    Dialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = DialogProperties(dismissOnBackPress = onCancel != null, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(tokens.radiusCard),
            color = MaterialTheme.colorScheme.surface,
            border = cardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(tokens.spaceLg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)
            ) {
                animation(Modifier.fillMaxWidth().height(132.dp).padding(bottom = tokens.spaceMd))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onBackground != null) {
                    Button(onClick = onBackground) { Text(stringResource(R.string.upload_hide).uppercase()) }
                }
                if (onCancel != null) {
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel).uppercase()) }
                }
            }
        }
    }
}

/** From 0 to 1, again and again. */
@Composable
private fun rememberLoop(durationMs: Int): State<Float> = rememberInfiniteTransition(label = "work").animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing)),
    label = "phase"
)

private fun DrawScope.searching(phase: Float, ink: Color, faint: Color) {
    val step = 8.dp.toPx()
    val columns = (size.width / step).toInt()
    val rows = (size.height / step).toInt()
    val left = (size.width - (columns - 1) * step) / 2
    val top = (size.height - (rows - 1) * step) / 2
    val angle = (phase * 2 * PI).toFloat()
    val radius = 24.dp.toPx()
    val lens = Offset(
        size.width / 2 + sin(angle) * (size.width / 2 - radius * 1.6f),
        size.height / 2 + sin(angle * 2) * (size.height / 2 - radius * 1.35f)
    )
    repeat(rows) { row ->
        // Rows of text of different lengths, with an empty one between them
        if (row % 2 == 1) return@repeat
        val length = columns - (row * 5 + 3) % 9
        repeat(length) { column ->
            if ((column * 7 + row * 3) % 11 == 0) return@repeat
            val dot = Offset(left + column * step, top + row * step)
            val isSeen = (dot - lens).getDistance() < radius
            drawCircle(if (isSeen) ink else faint, if (isSeen) 3.dp.toPx() else 1.8.dp.toPx(), dot)
        }
    }
    val stroke = 3.dp.toPx()
    drawCircle(ink, radius, lens, style = Stroke(stroke))
    val diagonal = Offset(0.707f, 0.707f)
    drawLine(ink, lens + diagonal * radius, lens + diagonal * (radius + 16.dp.toPx()), stroke * 1.6f, StrokeCap.Round)
}

private fun DrawScope.writing(phase: Float, ink: Color, faint: Color) {
    val lengths = floatArrayOf(0.86f, 0.68f, 0.78f)
    val left = size.width * 0.06f
    val gap = size.height / 3.4f
    val stroke = 3.dp.toPx()
    // The page is left complete for a moment before it begins again
    val written = (phase * 1.12f).coerceAtMost(1f) * lengths.size
    var pen = Offset(left, gap)
    lengths.forEachIndexed { line, length ->
        val y = gap * (line + 0.9f)
        val end = left + size.width * 0.88f * length
        drawLine(faint, Offset(left, y + 8.dp.toPx()), Offset(left + size.width * 0.88f, y + 8.dp.toPx()), 1.dp.toPx())
        val done = (written - line).coerceIn(0f, 1f)
        if (done <= 0f) return@forEachIndexed
        val until = left + (end - left) * done
        val path = Path().apply {
            var x = left
            moveTo(x, handwriting(x, y, line))
            while (x < until) {
                x = (x + 2.dp.toPx()).coerceAtMost(until)
                lineTo(x, handwriting(x, y, line))
            }
        }
        drawPath(path, ink, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        pen = Offset(until, handwriting(until, y, line))
    }
    // A pencil, with its tip on the paper
    rotate(degrees = 40f + 5f * sin(phase * 60f), pivot = pen) {
        val half = 5.dp.toPx()
        val tip = 11.dp.toPx()
        val length = 44.dp.toPx()
        drawPath(
            Path().apply {
                moveTo(pen.x, pen.y)
                lineTo(pen.x - half, pen.y - tip)
                lineTo(pen.x + half, pen.y - tip)
                close()
            },
            ink
        )
        drawRoundRect(
            color = ink,
            topLeft = Offset(pen.x - half, pen.y - length),
            size = Size(half * 2, length - tip - 2.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(2.dp.toPx())
        )
    }
}

private fun DrawScope.handwriting(x: Float, y: Float, line: Int): Float {
    val at = x / 6.dp.toPx() + line * 2
    return y + 4.dp.toPx() * sin(at) * (0.55f + 0.45f * sin(at * 0.37f))
}

private fun DrawScope.labelling(phase: Float, ink: Color, faint: Color, signal: Color) {
    val height = size.height * 0.78f
    val width = height * 1.7f
    val left = center.x - width / 2
    val top = center.y - height / 2
    val point = height * 0.32f
    val corner = 8.dp.toPx()

    // A tag, with its corner cut on the side of the hole
    val outline = Path().apply {
        moveTo(left + point, top)
        lineTo(left + width - corner, top)
        quadraticBezierTo(left + width, top, left + width, top + corner)
        lineTo(left + width, top + height - corner)
        quadraticBezierTo(left + width, top + height, left + width - corner, top + height)
        lineTo(left + point, top + height)
        lineTo(left, top + height - point)
        lineTo(left, top + point)
        close()
    }
    drawPath(outline, ink, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    val hole = Offset(left + point * 0.75f, center.y)
    drawCircle(ink, 5.dp.toPx(), hole, style = Stroke(2.dp.toPx()))

    // Its fields, one after the other, and a moment to see them all
    val lengths = floatArrayOf(1f, 0.62f, 0.82f, 0.4f)
    val start = left + point * 1.5f
    val room = left + width - 16.dp.toPx() - start
    val gap = height / (lengths.size + 1)
    val stroke = 4.dp.toPx()
    lengths.forEachIndexed { line, length ->
        val y = top + gap * (line + 1)
        val end = start + room * length
        val done = (phase * (lengths.size + 1) - line).coerceIn(0f, 1f)
        drawLine(faint, Offset(start, y), Offset(end, y), stroke, StrokeCap.Round)
        if (done > 0f) {
            val tip = Offset(start + (end - start) * done, y)
            drawLine(ink, Offset(start, y), tip, stroke, StrokeCap.Round)
            if (done < 1f) drawCircle(signal, stroke, tip)
        }
    }
}

private fun DrawScope.thinking(phase: Float, ink: Color, faint: Color, signal: Color) {
    val middle = size.height / 2
    val core = size.height * 0.3f
    val coreLeft = center.x - core * 1.25f
    val coreRight = center.x + core * 1.25f
    val turn = (phase * 2 * PI).toFloat()

    // The sound, moving into the core
    val step = 7.dp.toPx()
    val bars = (coreLeft / step).toInt()
    repeat(bars) { index ->
        val x = coreLeft - (index + 1 - (phase * 8) % 1f) * step
        val wave = abs(sin((index + 1 + (phase * 8).toInt()) * 1.9f)) * abs(sin((index + 1 + (phase * 8).toInt()) * 0.6f + 1f))
        val height = size.height * (0.08f + 0.5f * wave)
        val nearness = 1f - index / bars.toFloat()
        drawLine(ink.copy(alpha = 0.25f + 0.6f * nearness), Offset(x, middle - height / 2), Offset(x, middle + height / 2), 3.dp.toPx(), StrokeCap.Round)
    }

    // The core: dots that turn in rings, some of them awake
    repeat(3) { ring ->
        val radius = core * (ring + 1) / 3f
        val dots = 6 * (ring + 1)
        val direction = if (ring % 2 == 0) 1 else -1
        repeat(dots) { dot ->
            val angle = (2 * PI * dot / dots).toFloat() + direction * turn
            val glow = 0.5f + 0.5f * sin(turn * 3 + dot * 1.3f + ring)
            drawCircle(
                color = ink.copy(alpha = 0.2f + 0.8f * glow),
                radius = 1.4.dp.toPx() + 1.4.dp.toPx() * glow,
                center = Offset(center.x + cos(angle) * radius, middle + sin(angle) * radius)
            )
        }
    }
    drawCircle(signal, 3.5.dp.toPx() + 1.dp.toPx() * sin(turn * 4), Offset(center.x, middle))

    // The lines, which are put in their place one after the other
    val lengths = floatArrayOf(0.9f, 0.6f, 0.8f, 0.5f, 0.7f)
    val gap = size.height / (lengths.size + 1)
    val room = size.width - coreRight
    lengths.forEachIndexed { line, length ->
        val y = gap * (line + 1)
        val done = (phase * (lengths.size + 1) - line).coerceIn(0f, 1f)
        drawCircle(if (done > 0f) ink else faint, 2.dp.toPx(), Offset(coreRight, y))
        val start = coreRight + 8.dp.toPx()
        val end = start + (room - 8.dp.toPx()) * length
        drawLine(faint, Offset(start, y), Offset(end, y), 3.dp.toPx(), StrokeCap.Round)
        if (done > 0f) drawLine(ink, Offset(start, y), Offset(start + (end - start) * done, y), 3.dp.toPx(), StrokeCap.Round)
    }
}
