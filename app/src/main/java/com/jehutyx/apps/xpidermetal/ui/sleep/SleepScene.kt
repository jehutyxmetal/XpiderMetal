package com.jehutyx.apps.xpidermetal.ui.sleep

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What is written over the night. */
internal class NightInk(val back: Color, val moon: Color, val text: Color, val textSecondary: Color)

private val UsualInk = NightInk(NightColors.skyTop, NightColors.moon, NightColors.text, NightColors.textSecondary)
private val HuicholInk = NightInk(Beads.Obsidian, Beads.Turquoise, Color.White, Beads.Sun)

@Composable
internal fun nightInk(): NightInk = if (LocalXpiderTokens.current.isHuichol) HuicholInk else UsualInk

/** The night has its own colors, the same ones in every theme except the Huichol one. */
internal object NightColors {
    val skyTop = Color(0xFF070B1A)
    val skyBottom = Color(0xFF232E57)
    val farHill = Color(0xFF18213F)
    val ground = Color(0xFF0E1529)
    val moon = Color(0xFFF4E9C8)
    val text = Color(0xFFF1F3FA)
    val textSecondary = Color(0xFFB4BDD8)
}

private val CatBlack = Color(0xFF0B0B10)
private val CatRim = Color(0xFF5A648A)
private val CatEye = Color(0xFFD9C873)
private val CatPink = Color(0xFFB9788A)
private val CatWhisker = Color(0xFF9AA3C0)
private val Wool = Color(0xFFF3EFE6)
private val WoolShade = Color(0xFFBDB9C4)
private val LambSkin = Color(0xFFE6CDB8)
private val LambSkinDark = Color(0xFFC7A58E)
private val LambPink = Color(0xFFD98F95)
private val PandaWhite = Color(0xFFE9ECF2)
private val PandaBlack = Color(0xFF262A38)
private val Ink = Color(0xFF1B1720)

private const val LOOP_MS = 24_000
internal const val TAU = (2 * PI).toFloat()

/** Width of the three animals together, in their own drawing units. */
private const val GROUP_WIDTH = 490f

internal class Star(val x: Float, val y: Float, val radius: Float, val cycles: Int, val phase: Float)

/**
 * A black cat, a lamb and a panda asleep under the moon, which crosses the sky as the timer runs out.
 * @param progress from 0, just started, to 1, about to end
 * @param wide puts the animals on the left half, leaving the other one free
 */
@Composable
internal fun SleepScene(progress: () -> Float, wide: Boolean, modifier: Modifier = Modifier) {
    val clock by rememberNightClock()
    val stars = remember { nightStars(80) }

    Canvas(modifier) {
        val groundY = size.height * if (wide) 0.84f else 0.75f
        drawRect(Brush.verticalGradient(listOf(NightColors.skyTop, NightColors.skyBottom), endY = groundY))
        val moon = moonDisc(progress().coerceIn(0f, 1f), wide)
        // No stars behind the countdown and the song, where they would look like part of the dotted digits
        drawStars(stars, clock, groundY, clear = listOf(moon, textsArea(wide)))
        drawShootingStar(clock, groundY)
        drawMoon(moon)
        drawHills(groundY)

        val room = if (wide) size.width / 2 else size.width
        val unit = min(room * 0.96f / GROUP_WIDTH, size.height * 0.45f / 150f)
        withTransform({
            translate(room / 2, groundY + 10f * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            // Out of step with each other, as two real sleepers would be
            withTransform({ translate(66f, 0f) }) { drawPanda(breath = wave(clock * 5 + 0.4f)) }
            drawCat(breath = wave(clock * 6), tail = wave(clock * 3))
            withTransform({ translate(-8f, 6f) }) { drawLamb(breath = wave(clock * 7 + 0.7f)) }
            drawSnore(clock, origin = Offset(-150f, -92f), drift = -1f, offset = 0f)
            drawSnore(clock, origin = Offset(-14f, -84f), drift = -0.4f, offset = 0.08f)
            drawSnore(clock, origin = Offset(140f, -100f), drift = 1f, offset = 0.17f)
        }
    }
}

/** One for everything: each motion repeats a whole number of times in it, so the loop has no seam. */
@Composable
internal fun rememberNightClock(): State<Float> = rememberInfiniteTransition(label = "night").animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing)),
    label = "clock"
)

/** The same ones every night. */
internal fun nightStars(count: Int): List<Star> {
    val random = Random(7)
    return List(count) {
        Star(
            x = random.nextFloat(),
            y = random.nextFloat(),
            radius = 0.6f + random.nextFloat() * 1.1f,
            cycles = random.nextInt(3, 9),
            phase = random.nextFloat()
        )
    }
}

/** Where the countdown and the song are. */
internal fun DrawScope.textsArea(wide: Boolean): Rect =
    if (wide) Rect(size.width * 0.52f, size.height * 0.1f, size.width, size.height * 0.65f)
    else Rect(size.width * 0.05f, size.height * 0.25f, size.width * 0.95f, size.height * 0.45f)

/** From 0 to 1 and back, once per turn. */
internal fun wave(turns: Float): Float = (sin(turns * TAU) + 1f) / 2f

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

internal fun DrawScope.drawShootingStar(clock: Float, groundY: Float) {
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

internal fun DrawScope.moonDisc(progress: Float, wide: Boolean): Rect {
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

/** Black on a dark night: the edge that the moon lights is what tells it apart. */
private fun DrawScope.drawCat(breath: Float, tail: Float) {
    drawOval(Color.Black, Offset(-246f, -7f), Size(168f, 14f), alpha = 0.3f)
    val rim = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    scale(scaleX = 1f, scaleY = 1f + 0.05f * breath, pivot = Offset.Zero) {
        val body = Path().apply {
            moveTo(-236f, 0f)
            cubicTo(-250f, -40f, -222f, -76f, -176f, -76f)
            cubicTo(-132f, -76f, -104f, -46f, -100f, 0f)
            close()
        }
        drawPath(body, CatBlack)
        drawPath(body, CatRim, style = rim)
        val haunch = Path().apply {
            moveTo(-214f, -4f)
            cubicTo(-218f, -44f, -172f, -50f, -166f, -10f)
        }
        drawPath(haunch, CatRim, alpha = 0.6f, style = rim)
    }

    withTransform({ translate(0f, -2.5f * breath) }) {
        rotate(degrees = -4f, pivot = Offset(-120f, -10f)) {
            drawCatEar(left = true)
            drawCatEar(left = false)
            drawOval(CatBlack, Offset(-157f, -66f), Size(74f, 58f))
            drawOval(CatRim, Offset(-157f, -66f), Size(74f, 58f), style = rim)
            // The foreheads of both ears go under the head, without its edge
            drawOval(CatBlack, Offset(-155f, -64f), Size(70f, 54f))
            drawClosedEye(Offset(-136f, -39f), CatEye)
            drawClosedEye(Offset(-104f, -39f), CatEye)
            val nose = Path().apply {
                moveTo(-124f, -31f)
                lineTo(-116f, -31f)
                lineTo(-120f, -26f)
                close()
            }
            drawPath(nose, CatPink)
            drawMouth(Offset(-120f, -27f), CatRim)
            listOf(-1f, 1f).forEach { side ->
                listOf(-5f, 1f, 7f).forEach { slope ->
                    drawLine(
                        color = CatWhisker,
                        start = Offset(-120f + side * 17f, -26f + slope * 0.4f),
                        end = Offset(-120f + side * 45f, -27f + slope * 1.4f),
                        strokeWidth = 1.2f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }

    // Around the body, with only its tip moving
    val tip = -10f * tail
    val curl = Path().apply {
        moveTo(-232f, -8f)
        cubicTo(-226f, -3f, -196f, -5f, -176f, -7f)
        cubicTo(-164f, -8f, -156f, -9f, -150f, -14f + tip)
    }
    drawPath(curl, CatRim, style = Stroke(width = 16f, cap = StrokeCap.Round))
    drawPath(curl, CatBlack, style = Stroke(width = 11.5f, cap = StrokeCap.Round))
}

private fun DrawScope.drawCatEar(left: Boolean) {
    scale(scaleX = if (left) 1f else -1f, scaleY = 1f, pivot = Offset(-120f, 0f)) {
        val ear = Path().apply {
            moveTo(-155f, -44f)
            lineTo(-153f, -84f)
            quadraticTo(-151f, -88f, -147f, -85f)
            lineTo(-124f, -62f)
            close()
        }
        drawPath(ear, CatBlack)
        drawPath(ear, CatRim, style = Stroke(width = 2.4f, join = StrokeJoin.Round))
        val inside = Path().apply {
            moveTo(-149f, -60f)
            lineTo(-148f, -76f)
            lineTo(-137f, -64f)
            close()
        }
        drawPath(inside, CatPink, alpha = 0.55f)
    }
}

/** The small one, between the other two. */
private fun DrawScope.drawLamb(breath: Float) {
    drawOval(Color.Black, Offset(-66f, -6f), Size(132f, 12f), alpha = 0.3f)

    scale(scaleX = 1f, scaleY = 1f + 0.05f * breath, pivot = Offset.Zero) {
        // Curls all around, darker below the light of the moon
        LambCurls.forEach { (x, y, radius) -> drawCircle(WoolShade, radius, Offset(x, y)) }
        LambCurls.forEach { (x, y, radius) -> drawCircle(Wool, radius - 2.5f, Offset(x + 0.5f, y - 2.5f)) }
        drawOval(Wool, Offset(-44f, -56f), Size(88f, 48f))
        listOf(Offset(26f, -44f), Offset(40f, -26f), Offset(18f, -24f)).forEach { center ->
            drawArc(
                color = WoolShade,
                startAngle = 200f,
                sweepAngle = 230f,
                useCenter = false,
                topLeft = center - Offset(6f, 6f),
                size = Size(12f, 12f),
                style = Stroke(width = 2f, cap = StrokeCap.Round)
            )
        }
    }

    withTransform({ translate(0f, -2f * breath) }) {
        rotate(degrees = 6f, pivot = Offset(-14f, -10f)) {
            listOf(-1f, 1f).forEach { side ->
                rotate(degrees = side * -24f, pivot = Offset(-14f + side * 17f, -34f)) {
                    drawOval(LambSkinDark, Offset(-14f + side * 27f - 13f, -39f), Size(26f, 13f))
                    drawOval(LambPink, Offset(-14f + side * 27f - 8f, -36f), Size(16f, 7f))
                }
            }
            drawOval(LambSkin, Offset(-35f, -48f), Size(42f, 44f))
            listOf(Offset(-27f, -46f), Offset(-14f, -51f), Offset(-1f, -46f)).forEach { drawCircle(Wool, 9.5f, it) }
            drawClosedEye(Offset(-24f, -28f), Ink)
            drawClosedEye(Offset(-4f, -28f), Ink)
            drawOval(LambPink, Offset(-18.5f, -20f), Size(9f, 6f))
            drawMouth(Offset(-14f, -15f), Ink)
        }
    }
    drawRoundRect(LambSkinDark, Offset(-40f, -9f), Size(24f, 10f), CornerRadius(5f))
    drawRoundRect(LambSkinDark, Offset(-10f, -9f), Size(24f, 10f), CornerRadius(5f))
}

/** Where each one is and its size. */
private val LambCurls = listOf(
    Triple(-46f, -18f, 17f), Triple(-46f, -38f, 16f), Triple(-32f, -54f, 16f), Triple(-12f, -62f, 16f), Triple(10f, -63f, 16f),
    Triple(30f, -55f, 16f), Triple(45f, -40f, 16f), Triple(50f, -20f, 17f)
)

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
            drawMouth(Offset(50f, -27.5f), Ink)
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

private fun DrawScope.drawMouth(top: Offset, color: Color) {
    val mouth = Path().apply {
        moveTo(top.x - 8f, top.y + 4f)
        quadraticTo(top.x - 3f, top.y + 9f, top.x, top.y + 3f)
        quadraticTo(top.x + 3f, top.y + 9f, top.x + 8f, top.y + 4f)
    }
    drawPath(mouth, color, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
