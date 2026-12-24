package com.xpidermetal.app.ui.sleep

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The night has its own colors, the same ones in every theme. */
internal object NightColors {
    val skyTop = Color(0xFF070B1A)
    val skyBottom = Color(0xFF232E57)
    val farHill = Color(0xFF18213F)
    val ground = Color(0xFF0E1529)
    val moon = Color(0xFFF4E9C8)
    val text = Color(0xFFF1F3FA)
    val textSecondary = Color(0xFFB4BDD8)
}

private val Fur = Color(0xFFC98F56)
private val FurDark = Color(0xFF87552F)
private val FurLight = Color(0xFFF0D9B8)
private val PandaWhite = Color(0xFFE9ECF2)
private val PandaBlack = Color(0xFF262A38)
private val Ink = Color(0xFF1B1720)

private const val LOOP_MS = 24_000
private const val TAU = (2 * PI).toFloat()

/** Width of the two animals together, in their own drawing units. */
private const val PAIR_WIDTH = 350f

private class Star(val x: Float, val y: Float, val radius: Float, val cycles: Int, val phase: Float)

/**
 * A dog and a panda asleep under the moon, which crosses the sky as the timer runs out.
 * @param progress from 0, just started, to 1, about to end
 * @param wide puts the animals on the left half, leaving the other one free
 */
@Composable
internal fun SleepScene(progress: () -> Float, wide: Boolean, modifier: Modifier = Modifier) {
    // One clock for everything: each motion repeats a whole number of times in it, so the loop has no seam
    val clock by rememberInfiniteTransition(label = "night").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing)),
        label = "clock"
    )
    val stars = remember {
        val random = Random(7)
        List(80) {
            Star(
                x = random.nextFloat(),
                y = random.nextFloat(),
                radius = 0.6f + random.nextFloat() * 1.1f,
                cycles = random.nextInt(3, 9),
                phase = random.nextFloat()
            )
        }
    }

    Canvas(modifier) {
        val groundY = size.height * if (wide) 0.84f else 0.75f
        drawRect(Brush.verticalGradient(listOf(NightColors.skyTop, NightColors.skyBottom), endY = groundY))
        val moon = moonDisc(progress().coerceIn(0f, 1f), wide)
        // No stars behind the countdown and the song, where they would look like part of the dotted digits
        val texts = if (wide) {
            Rect(size.width * 0.52f, size.height * 0.1f, size.width, size.height * 0.65f)
        } else {
            Rect(size.width * 0.05f, size.height * 0.25f, size.width * 0.95f, size.height * 0.45f)
        }
        drawStars(stars, clock, groundY, clear = listOf(moon, texts))
        drawShootingStar(clock, groundY)
        drawMoon(moon)
        drawHills(groundY)

        val room = if (wide) size.width / 2 else size.width
        val unit = min(room * 0.9f / PAIR_WIDTH, size.height * 0.45f / 150f)
        withTransform({
            translate(room / 2, groundY + 10f * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            // Out of step with each other, as two real sleepers would be
            drawPanda(breath = wave(clock * 5 + 0.4f))
            drawDog(breath = wave(clock * 6), tail = wave(clock * 3))
            drawSnore(clock, origin = Offset(-62f, -84f), drift = -1f, offset = 0f)
            drawSnore(clock, origin = Offset(74f, -100f), drift = 1f, offset = 0.17f)
        }
    }
}

/** From 0 to 1 and back, once per turn. */
private fun wave(turns: Float): Float = (sin(turns * TAU) + 1f) / 2f

private fun DrawScope.drawStars(stars: List<Star>, clock: Float, groundY: Float, clear: List<Rect>) {
    stars.forEach { star ->
        val center = Offset(star.x * size.width, star.y * groundY)
        if (clear.any { center in it }) return@forEach
        drawCircle(
            color = Color.White,
            radius = star.radius * density,
            center = center,
            alpha = 0.2f + 0.7f * wave(clock * star.cycles + star.phase)
        )
    }
}

private fun DrawScope.drawShootingStar(clock: Float, groundY: Float) {
    val t = (clock - 0.55f) / 0.04f
    if (t !in 0f..1f) return
    val head = Offset(size.width * (0.95f - 0.5f * t), groundY * (0.08f + 0.22f * t))
    val tail = head + Offset(size.width * 0.14f, -groundY * 0.0616f)
    drawLine(
        brush = Brush.linearGradient(listOf(Color.White, Color.Transparent), start = head, end = tail),
        start = head,
        end = tail,
        strokeWidth = 2f * density,
        cap = StrokeCap.Round,
        alpha = sin(t * PI.toFloat())
    )
}

private fun DrawScope.moonDisc(progress: Float, wide: Boolean): Rect {
    val radius = min(size.width, size.height) * 0.085f
    val sky = if (wide) size.width / 2 else size.width
    val arc = sin(progress * PI.toFloat())
    val center = Offset(
        x = sky * (0.2f + 0.6f * progress),
        y = size.height * (if (wide) 0.24f else 0.17f) - size.height * 0.04f * arc
    )
    return Rect(center, radius)
}

private fun DrawScope.drawMoon(moon: Rect) {
    val center = moon.center
    val radius = moon.width / 2
    drawCircle(
        brush = Brush.radialGradient(
            listOf(NightColors.moon.copy(alpha = 0.28f), Color.Transparent),
            center = center,
            radius = radius * 3f
        ),
        radius = radius * 3f,
        center = center
    )
    val disc = Path().apply { addOval(moon) }
    val bite = Path().apply { addOval(Rect(center + Offset(radius * 0.5f, -radius * 0.22f), radius * 0.84f)) }
    drawPath(Path.combine(PathOperation.Difference, disc, bite), NightColors.moon)
}

private fun DrawScope.drawHills(groundY: Float) {
    val w = size.width
    val rise = size.height * 0.07f
    val far = Path().apply {
        moveTo(0f, groundY - rise * 0.4f)
        cubicTo(w * 0.25f, groundY - rise * 1.8f, w * 0.4f, groundY - rise * 0.2f, w * 0.6f, groundY - rise * 0.7f)
        cubicTo(w * 0.8f, groundY - rise * 1.3f, w * 0.9f, groundY - rise, w, groundY - rise * 0.5f)
        lineTo(w, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(far, NightColors.farHill)
    val near = Path().apply {
        moveTo(0f, groundY + rise * 0.15f)
        quadraticTo(w * 0.5f, groundY - rise * 0.35f, w, groundY + rise * 0.15f)
        lineTo(w, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(near, NightColors.ground)
}

// The animals lie on y = 0, side by side around x = 0, and "up" is negative.

private fun DrawScope.drawDog(breath: Float, tail: Float) {
    drawOval(Color.Black, Offset(-172f, -7f), Size(170f, 14f), alpha = 0.3f)

    rotate(degrees = -4f + 8f * tail, pivot = Offset(-150f, -14f)) {
        val curl = Path().apply {
            moveTo(-148f, -14f)
            cubicTo(-176f, -10f, -180f, -36f, -164f, -46f)
        }
        drawPath(curl, FurDark, style = Stroke(width = 13f, cap = StrokeCap.Round))
    }

    scale(scaleX = 1f, scaleY = 1f + 0.05f * breath, pivot = Offset.Zero) {
        val body = Path().apply {
            moveTo(-150f, 0f)
            cubicTo(-172f, -34f, -148f, -84f, -102f, -84f)
            cubicTo(-58f, -84f, -26f, -52f, -22f, 0f)
            close()
        }
        drawPath(body, Fur)
        val haunch = Path().apply {
            moveTo(-150f, 0f)
            cubicTo(-160f, -44f, -108f, -52f, -98f, 0f)
            close()
        }
        drawPath(haunch, FurDark, alpha = 0.35f)
    }
    drawRoundRect(Fur, Offset(-140f, -13f), Size(40f, 13f), CornerRadius(6.5f))

    withTransform({ translate(0f, -2.5f * breath) }) {
        rotate(degrees = 5f, pivot = Offset(-46f, -10f)) {
            drawOval(Fur, Offset(-86f, -72f), Size(80f, 64f))
            // A patch over one eye
            drawOval(FurDark, Offset(-41f, -58f), Size(27f, 28f), alpha = 0.55f)
            // The blaze and the muzzle
            drawOval(FurLight, Offset(-52f, -71f), Size(12f, 40f))
            drawOval(FurLight, Offset(-67f, -41f), Size(42f, 31f))
            drawEar(left = true)
            drawEar(left = false)
            drawClosedEye(Offset(-64f, -43f), Ink)
            drawClosedEye(Offset(-28f, -43f), Ink)
            drawOval(Ink, Offset(-53.5f, -40f), Size(15f, 10f))
            drawMouth(Offset(-46f, -30f))
        }
    }
    drawRoundRect(FurLight, Offset(-80f, -12f), Size(32f, 13f), CornerRadius(6.5f))
    drawRoundRect(FurLight, Offset(-44f, -12f), Size(32f, 13f), CornerRadius(6.5f))
}

private fun DrawScope.drawEar(left: Boolean) {
    scale(scaleX = if (left) 1f else -1f, scaleY = 1f, pivot = Offset(-46f, 0f)) {
        val ear = Path().apply {
            moveTo(-70f, -68f)
            cubicTo(-92f, -72f, -100f, -40f, -94f, -20f)
            cubicTo(-88f, -10f, -76f, -20f, -76f, -34f)
            cubicTo(-76f, -46f, -70f, -54f, -62f, -66f)
            close()
        }
        drawPath(ear, FurDark)
    }
}

private fun DrawScope.drawPanda(breath: Float) {
    drawOval(Color.Black, Offset(2f, -7f), Size(170f, 14f), alpha = 0.3f)

    scale(scaleX = 1f, scaleY = 1f + 0.045f * breath, pivot = Offset.Zero) {
        val body = Path().apply {
            moveTo(14f, 0f)
            cubicTo(18f, -62f, 58f, -98f, 106f, -98f)
            cubicTo(154f, -98f, 180f, -44f, 162f, 0f)
            close()
        }
        drawPath(body, PandaWhite)
        // The black band over the shoulders
        val band = Path().apply {
            moveTo(14f, 0f)
            cubicTo(18f, -62f, 50f, -92f, 84f, -96f)
            cubicTo(106f, -66f, 108f, -30f, 100f, 0f)
            close()
        }
        drawPath(band, PandaBlack)
    }
    // Back leg, with its sole facing us
    drawOval(PandaBlack, Offset(122f, -38f), Size(44f, 38f))
    drawOval(Color(0xFF6D7388), Offset(135f, -23f), Size(18f, 14f))
    drawCircle(Color(0xFF6D7388), 3f, Offset(135f, -28f))
    drawCircle(Color(0xFF6D7388), 3f, Offset(144f, -31f))
    drawCircle(Color(0xFF6D7388), 3f, Offset(153f, -28f))

    withTransform({ translate(0f, -2.5f * breath) }) {
        rotate(degrees = -5f, pivot = Offset(50f, -10f)) {
            // A lighter rim keeps the ears apart from the shoulders and the sky
            listOf(18f, 82f).forEach { x ->
                drawCircle(Color(0xFF3D4358), 15f, Offset(x, -76f))
                drawCircle(PandaBlack, 12f, Offset(x, -76f))
            }
            drawOval(PandaWhite, Offset(3f, -86f), Size(94f, 78f))
            rotate(degrees = 28f, pivot = Offset(31f, -46f)) {
                drawOval(PandaBlack, Offset(20f, -60f), Size(22f, 28f))
            }
            rotate(degrees = -28f, pivot = Offset(69f, -46f)) {
                drawOval(PandaBlack, Offset(58f, -60f), Size(22f, 28f))
            }
            drawClosedEye(Offset(32f, -46f), PandaWhite)
            drawClosedEye(Offset(68f, -46f), PandaWhite)
            drawOval(Ink, Offset(43.5f, -36f), Size(13f, 8.5f))
            drawMouth(Offset(50f, -27.5f))
        }
    }
    drawRoundRect(Color(0xFF343A4E), Offset(14f, -14f), Size(36f, 15f), CornerRadius(7.5f))
    drawRoundRect(Color(0xFF343A4E), Offset(54f, -14f), Size(36f, 15f), CornerRadius(7.5f))
}

private fun DrawScope.drawClosedEye(center: Offset, color: Color) {
    drawArc(
        color = color,
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = center - Offset(6.5f, 5f),
        size = Size(13f, 10f),
        style = Stroke(width = 2.6f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawMouth(top: Offset) {
    val mouth = Path().apply {
        moveTo(top.x - 8f, top.y + 4f)
        quadraticTo(top.x - 3f, top.y + 9f, top.x, top.y + 3f)
        quadraticTo(top.x + 3f, top.y + 9f, top.x + 8f, top.y + 4f)
    }
    drawPath(mouth, Ink, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Three Zs that rise, grow and fade. */
private fun DrawScope.drawSnore(clock: Float, origin: Offset, drift: Float, offset: Float) {
    repeat(3) { index ->
        val t = (clock * 4 + offset + index / 3f) % 1f
        val side = 7f + 9f * t
        val x = origin.x + drift * (34f * t + 5f * sin(t * TAU)) - side / 2
        val y = origin.y - 62f * t
        val z = Path().apply {
            moveTo(x, y)
            lineTo(x + side, y)
            lineTo(x, y + side)
            lineTo(x + side, y + side)
        }
        drawPath(
            path = z,
            color = NightColors.moon,
            alpha = sin(t * PI.toFloat()) * 0.9f,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
