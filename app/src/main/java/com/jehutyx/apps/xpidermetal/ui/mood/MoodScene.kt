package com.jehutyx.apps.xpidermetal.ui.mood

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.jehutyx.apps.xpidermetal.core.util.Mood
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

private const val LOOP_MS = 24_000
private const val TAU = (2 * PI).toFloat()

/** Something small that moves around: each scene decides how. All from 0 to 1. */
private class Speck(val x: Float, val y: Float, val size: Float, val cycles: Int, val phase: Float)

private val specks: List<Speck> = Random(11).let { random ->
    List(70) { Speck(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextInt(2, 6), random.nextFloat()) }
}

/** A small landscape for each mood, with its own colors in every theme. It moves slowly and never flashes. */
@Composable
internal fun MoodScene(mood: Mood?, modifier: Modifier = Modifier) {
    // One clock for everything: each motion repeats a whole number of times in it, so the loop has no seam
    val clock by rememberInfiniteTransition(label = "mood").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing)),
        label = "clock"
    )
    Crossfade(targetState = mood, animationSpec = tween(700), label = "scene", modifier = modifier) { shown ->
        val path = remember { Path() }
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            when (shown) {
                Mood.RAGE -> drawRage(clock, path)
                Mood.EPIC -> drawEpic(clock, path)
                Mood.ENERGY -> drawEnergy(clock, path)
                Mood.DARK -> drawDark(clock, path)
                Mood.MELANCHOLY -> drawMelancholy(clock)
                Mood.CALM -> drawCalm(clock, path)
                Mood.PARTY -> drawParty(clock, path)
                null -> drawNeutral(clock)
            }
        }
    }
}

/** From -1 to 1 and back, once per turn. */
private fun swing(turns: Float): Float = sin(turns * TAU)

/** Where something that goes around is: from 0 to 1, and again. */
private fun lap(turns: Float): Float = turns - floor(turns)

private fun DrawScope.sky(top: Long, bottom: Long) = drawRect(Brush.verticalGradient(listOf(Color(top), Color(bottom))))

/** Three rows of flames, the ones in front lower and lighter, and embers that go up. */
private fun DrawScope.drawRage(clock: Float, path: Path) {
    sky(0xFF12030A, 0xFF5A0F0A)
    val glow = 0.5f + 0.08f * swing(clock * 6)
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFFFF5A1F).copy(alpha = glow), Color.Transparent), Offset(size.width / 2, size.height), size.width * 0.7f
        )
    )
    val rows = listOf(Triple(0.62f, Color(0xFFA3160D), 7), Triple(0.45f, Color(0xFFE8431A), 9), Triple(0.27f, Color(0xFFFFB02E), 11))
    rows.forEachIndexed { row, (height, color, count) ->
        val width = size.width / count
        for (index in -1..count) {
            val phase = index * 0.37f + row * 0.21f
            val tall = size.height * height * (0.72f + 0.28f * swing(clock * (10 + row * 3) + phase))
            val x = index * width + width / 2
            val lean = width * 0.35f * swing(clock * (7 + row * 2) + phase * 2)
            path.reset()
            path.moveTo(x - width * 0.75f, size.height)
            path.cubicTo(x - width * 0.8f, size.height - tall * 0.5f, x - width * 0.1f, size.height - tall * 0.5f, x + lean, size.height - tall)
            path.cubicTo(x + width * 0.25f, size.height - tall * 0.55f, x + width * 0.8f, size.height - tall * 0.45f, x + width * 0.75f, size.height)
            path.close()
            drawPath(path, color)
        }
    }
    specks.take(36).forEach { ember ->
        val way = lap(clock * ember.cycles + ember.phase)
        val x = ember.x * size.width + size.width * 0.03f * swing(clock * ember.cycles * 2 + ember.phase)
        drawCircle(
            Color(0xFFFFC46B).copy(alpha = (1f - way) * 0.9f), (0.8f + ember.size * 1.6f) * density, Offset(x, size.height * (1f - way))
        )
    }
}

/** A castle on a mountain, with the sun behind and its flags in the wind. */
private fun DrawScope.drawEpic(clock: Float, path: Path) {
    sky(0xFF1B1740, 0xFFE08A3C)
    val sun = Offset(size.width * 0.66f, size.height * 0.52f)
    rotate(clock * 360f / 4, sun) {
        for (ray in 0 until 12) {
            rotate(ray * 30f, sun) {
                path.reset()
                path.moveTo(sun.x, sun.y)
                path.lineTo(sun.x - size.width * 0.07f, sun.y - size.width)
                path.lineTo(sun.x + size.width * 0.07f, sun.y - size.width)
                path.close()
                drawPath(path, Color(0xFFFFE0A0).copy(alpha = 0.13f))
            }
        }
    }
    drawCircle(Color(0xFFFFE9B8), size.height * 0.15f, sun)
    fun mountains(points: List<Pair<Float, Float>>, color: Color) {
        path.reset()
        path.moveTo(0f, size.height)
        points.forEach { (x, y) -> path.lineTo(x * size.width, y * size.height) }
        path.lineTo(size.width, size.height)
        path.close()
        drawPath(path, color)
    }
    mountains(listOf(0f to 0.7f, 0.14f to 0.5f, 0.3f to 0.74f, 0.45f to 0.58f, 0.62f to 0.8f, 0.85f to 0.55f, 1f to 0.68f), Color(0xFF6B3F55))
    mountains(listOf(0f to 0.95f, 0.3f to 0.86f, 0.52f to 0.72f, 0.8f to 0.72f, 1f to 0.92f), Color(0xFF1F1730))
    val stone = Color(0xFF1F1730)
    val unit = size.height / 100f
    val ground = size.height * 0.73f
    listOf(-22f to 26f, 0f to 40f, 22f to 26f).forEachIndexed { index, (at, tall) ->
        val x = sun.x + at * unit
        drawRect(stone, Offset(x - 6 * unit, ground - tall * unit), Size(12 * unit, tall * unit))
        for (tooth in 0..2) drawRect(stone, Offset(x + (-7 + tooth * 5.5f) * unit, ground - (tall + 4) * unit), Size(3 * unit, 5 * unit))
        drawRect(Color(0xFFFFD27A), Offset(x - 1.2f * unit, ground - (tall - 9) * unit), Size(2.4f * unit, 5 * unit))
        val top = ground - (tall + 18) * unit
        drawLine(stone, Offset(x, ground - tall * unit), Offset(x, top), 1.2f * unit)
        path.reset()
        path.moveTo(x, top)
        val wind = swing(clock * 12 + index * 0.3f)
        path.quadraticTo(x + 6 * unit, top + (1 + 2.5f * wind) * unit, x + 13 * unit, top + (3 - 2 * wind) * unit)
        path.quadraticTo(x + 6 * unit, top + (7 + 2.5f * wind) * unit, x, top + 7 * unit)
        path.close()
        drawPath(path, Color(0xFFC8322B))
    }
    drawRect(stone, Offset(sun.x - 22 * unit, ground - 16 * unit), Size(44 * unit, 17 * unit))
}

/** Bars like those of an equalizer, and a bolt that beats. */
private fun DrawScope.drawEnergy(clock: Float, path: Path) {
    sky(0xFF0A1022, 0xFF1D2C6B)
    val count = 28
    val step = size.width / count
    for (index in 0 until count) {
        val beat = (swing(clock * 14 + index * 0.13f) + swing(clock * 9 + index * 0.31f) + 2f) / 4f
        val tall = size.height * (0.1f + 0.42f * beat)
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF4DE1FF), Color(0xFF3355FF)), size.height - tall, size.height),
            Offset(index * step + step * 0.18f, size.height - tall),
            Size(step * 0.64f, tall + step),
            CornerRadius(step * 0.3f)
        )
    }
    val beat = 1f + 0.06f * swing(clock * 16)
    val center = Offset(size.width * 0.76f, size.height * 0.36f)
    val unit = size.height * 0.0062f * beat
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFE14D).copy(alpha = 0.4f), Color.Transparent), center, size.height * 0.42f * beat),
        size.height * 0.42f * beat, center
    )
    path.reset()
    listOf(8f to -44f, -24f to 6f, -3f to 6f, -10f to 44f, 24f to -10f, 3f to -10f).forEachIndexed { index, (x, y) ->
        if (index == 0) path.moveTo(center.x + x * unit, center.y + y * unit) else path.lineTo(center.x + x * unit, center.y + y * unit)
    }
    path.close()
    drawPath(path, Color(0xFFFFE14D))
}

/** Fog under a full moon, with bats that cross it. */
private fun DrawScope.drawDark(clock: Float, path: Path) {
    sky(0xFF050507, 0xFF22222C)
    val moon = Offset(size.width * 0.72f, size.height * 0.36f)
    val radius = size.height * 0.2f
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFB9BED0).copy(alpha = 0.35f), Color.Transparent), moon, radius * 2.6f), radius * 2.6f, moon
    )
    drawCircle(Color(0xFFCBD0DE), radius, moon)
    listOf(Triple(-0.35f, -0.25f, 0.2f), Triple(0.3f, 0.2f, 0.27f), Triple(-0.1f, 0.5f, 0.13f)).forEach { (x, y, size) ->
        drawCircle(Color(0xFFAEB4C6), radius * size, moon + Offset(x * radius, y * radius))
    }
    for (bat in 0 until 5) {
        val way = lap(clock * (1 + bat % 2) + bat * 0.21f)
        val x = size.width * (1.15f - 1.3f * way)
        val y = size.height * (0.2f + bat * 0.09f) + size.height * 0.05f * swing(clock * 5 + bat * 0.3f)
        val unit = size.height * (0.0045f + 0.0014f * (bat % 3))
        val wing = 7f * swing(clock * 40 + bat * 0.4f)
        path.reset()
        path.moveTo(x, y - 3 * unit)
        path.quadraticTo(x - 7 * unit, y - (4 + wing) * unit, x - 15 * unit, y - wing * unit)
        path.quadraticTo(x - 8 * unit, y + 1 * unit, x, y + 4 * unit)
        path.quadraticTo(x + 8 * unit, y + 1 * unit, x + 15 * unit, y - wing * unit)
        path.quadraticTo(x + 7 * unit, y - (4 + wing) * unit, x, y - 3 * unit)
        drawPath(path, Color(0xFF08080B))
    }
    for (layer in 0 until 4) {
        val x = size.width * (0.5f + 0.35f * swing(clock * (1 + layer % 2) + layer * 0.27f))
        val y = size.height * (0.74f + layer * 0.08f)
        val wide = size.width * 0.75f
        drawOval(
            Brush.radialGradient(listOf(Color(0xFF8C90A4).copy(alpha = 0.3f), Color.Transparent), Offset(x, y), wide),
            Offset(x - wide, y - size.height * 0.16f), Size(wide * 2, size.height * 0.32f)
        )
    }
}

/** Rain on a puddle. */
private fun DrawScope.drawMelancholy(clock: Float) {
    sky(0xFF1B2838, 0xFF4A6178)
    val water = size.height * 0.74f
    drawRect(Color(0xFF22344A), Offset(0f, water), Size(size.width, size.height - water))
    for (cloud in 0 until 3) {
        val x = size.width * (0.2f + cloud * 0.32f + 0.05f * swing(clock + cloud * 0.3f))
        val y = size.height * (0.12f + 0.05f * (cloud % 2))
        for (puff in -2..2) {
            drawCircle(Color(0xFF6E8296), size.height * (0.13f - 0.02f * puff * puff * 0.5f), Offset(x + puff * size.height * 0.11f, y))
        }
    }
    specks.forEach { drop ->
        val way = lap(clock * (drop.cycles + 12) + drop.phase)
        val y = size.height * 0.2f + (water - size.height * 0.2f) * way
        val x = drop.x * size.width
        drawLine(
            Color(0xFFBFD4E6).copy(alpha = 0.25f + 0.4f * drop.size), Offset(x, y), Offset(x, y + size.height * 0.05f),
            density * (0.8f + drop.size * 0.8f), StrokeCap.Round
        )
    }
    specks.take(12).forEach { drop ->
        val way = lap(clock * (drop.cycles + 6) + drop.phase)
        val wide = size.width * 0.09f * way
        val center = Offset(drop.x * size.width, water + (size.height - water) * (0.15f + 0.75f * drop.y))
        drawOval(
            Color(0xFFBFD4E6).copy(alpha = (1f - way) * 0.6f), Offset(center.x - wide, center.y - wide * 0.28f), Size(wide * 2, wide * 0.56f),
            style = Stroke(1.2f * density)
        )
    }
}

/** The sun over a sea that hardly moves. */
private fun DrawScope.drawCalm(clock: Float, path: Path) {
    sky(0xFF8ED1C6, 0xFFFBE3BE)
    val horizon = size.height * 0.58f
    val sun = Offset(size.width * 0.7f, horizon - size.height * (0.12f + 0.015f * swing(clock * 2)))
    for (ring in 3 downTo 1) {
        drawCircle(Color.White.copy(alpha = 0.14f), size.height * (0.13f + ring * (0.055f + 0.012f * swing(clock * 3 + ring * 0.1f))), sun)
    }
    drawCircle(Color(0xFFFFF4D6), size.height * 0.14f, sun)
    listOf(Color(0xFF5FB4AE), Color(0xFF3F9696), Color(0xFF2A7580), Color(0xFF1B5566)).forEachIndexed { row, color ->
        val top = horizon + row * size.height * 0.1f
        path.reset()
        path.moveTo(0f, size.height)
        for (point in 0..40) {
            val x = point / 40f
            path.lineTo(x * size.width, top + size.height * 0.018f * swing(x * (1.5f + row * 0.4f) + clock * (2 + row) + row * 0.3f))
        }
        path.lineTo(size.width, size.height)
        path.close()
        drawPath(path, color)
    }
    for (glint in 0 until 6) {
        val wide = size.width * (0.05f + 0.02f * swing(clock * 5 + glint * 0.23f))
        val y = horizon + size.height * (0.05f + glint * 0.055f)
        drawLine(Color(0xFFFFF4D6).copy(alpha = 0.6f - glint * 0.08f), Offset(sun.x - wide, y), Offset(sun.x + wide, y), 2f * density, StrokeCap.Round)
    }
}

/** A mirror ball, its beams and confetti. */
private fun DrawScope.drawParty(clock: Float, path: Path) {
    sky(0xFF1A0B33, 0xFF5B1A6B)
    val radius = size.height * 0.19f
    val ball = Offset(size.width * 0.72f, size.height * 0.33f)
    val colors = listOf(Color(0xFFFF4FA3), Color(0xFF4DE1FF), Color(0xFFFFE14D), Color(0xFF8CFF6B))
    for (beam in 0 until 8) {
        rotate(beam * 45f + 22f * swing(clock * 2), ball) {
            path.reset()
            path.moveTo(ball.x, ball.y)
            path.lineTo(ball.x - size.width * 0.12f, ball.y + size.width)
            path.lineTo(ball.x + size.width * 0.12f, ball.y + size.width)
            path.close()
            drawPath(path, colors[beam % colors.size].copy(alpha = 0.14f))
        }
    }
    drawLine(Color(0xFFD8D3E8), Offset(ball.x, 0f), Offset(ball.x, ball.y - radius), 1.5f * density)
    drawCircle(Color(0xFF8E86A8), radius, ball)
    for (row in -3..3) {
        val y = row / 3.6f
        val half = cos(y * PI.toFloat() / 2)
        for (column in 0 until 10) {
            // It turns: those that are behind are not seen
            val angle = lap(clock * 3 + column / 10f) * TAU
            if (cos(angle) <= 0.05f) continue
            val tile = radius * 0.19f
            val x = sin(angle) * half
            val color = colors[(column + row + 8) % colors.size]
            drawRect(
                if ((column + row + 8) % 3 == 0) color else Color(0xFFE9E4F5),
                ball + Offset(x * radius - tile * cos(angle) / 2, y * radius - tile / 2), Size(tile * cos(angle), tile), alpha = 0.35f + 0.6f * cos(angle)
            )
        }
    }
    specks.forEachIndexed { index, piece ->
        val way = lap(clock * piece.cycles + piece.phase)
        val at = Offset(piece.x * size.width + size.width * 0.02f * swing(clock * piece.cycles * 3 + piece.phase), size.height * (1.1f * way - 0.05f))
        val side = density * (3f + 3f * piece.size)
        rotate(360f * lap(clock * piece.cycles * 3 + piece.phase), at) {
            drawRect(colors[index % colors.size], at - Offset(side / 2, side / 4), Size(side, side / 2))
        }
    }
}

/** Dots that breathe, while there is no mood. */
private fun DrawScope.drawNeutral(clock: Float) {
    sky(0xFF16161A, 0xFF2C2C33)
    val step = 16f * density
    val columns = (size.width / step).toInt()
    val rows = (size.height / step).toInt()
    for (column in 0..columns) {
        for (row in 0..rows) {
            val beat = (swing(clock * 3 + column * 0.05f + row * 0.08f) + 1f) / 2f
            drawCircle(Color.White.copy(alpha = 0.08f + 0.3f * beat), density * (1f + 1.6f * beat), Offset((column + 0.5f) * step, (row + 0.5f) * step))
        }
    }
}
