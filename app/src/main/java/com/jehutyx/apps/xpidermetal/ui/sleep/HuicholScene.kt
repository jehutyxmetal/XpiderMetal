package com.jehutyx.apps.xpidermetal.ui.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import com.jehutyx.apps.xpidermetal.ui.skin.rhombus
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val Cotton = Color(0xFFEDE8F5)
private val CottonShade = Color(0xFFB9B0CE)
private val Skin = Color(0xFF9A5B3C)
private val Hair = Color(0xFF140C1C)
private val Straw = Color(0xFFE8CF94)
private val StrawShade = Color(0xFFB4935A)
private val MoonLight = Color(0xFFFFF3CF)

/** Height of the person in their own drawing units. */
private const val PERSON_HEIGHT = 215f

/**
 * The night with the Huichol theme: somebody in their embroidered clothes looks at the moon, which crosses the sky as the
 * timer runs out. Everything in the sky is made of beads.
 * @param progress from 0, just started, to 1, about to end
 * @param wide puts the person on the left half, leaving the other one free
 */
@Composable
internal fun HuicholScene(progress: () -> Float, wide: Boolean, modifier: Modifier = Modifier) {
    val clock by rememberNightClock()
    val stars = remember { nightStars(90) }
    Canvas(modifier) {
        val groundY = size.height * if (wide) 0.84f else 0.76f
        val room = if (wide) size.width / 2 else size.width
        drawRect(Brush.verticalGradient(0f to Beads.Obsidian, 0.6f to Color(0xFF14082A), 1f to Color(0xFF3A0B45), endY = groundY))
        val moon = moonDisc(progress().coerceIn(0f, 1f), wide).let { Rect(it.center, it.width / 2 * 1.15f) }
        drawBeadStars(stars, clock, groundY, clear = listOf(moon.inflate(moon.width * 0.45f), textsArea(wide)))
        drawShootingStar(clock, groundY)
        drawBeadMoon(moon, clock)
        drawBeadHills(groundY)

        val unit = min(size.height * 0.27f / PERSON_HEIGHT, room * 0.5f / PERSON_HEIGHT)
        val feet = Offset(room / 2, groundY + 6f * unit)
        // The head follows the moon
        val lean = ((moon.center.x - feet.x) / room * 34f).coerceIn(-16f, 16f)
        withTransform({
            translate(feet.x, feet.y)
            scale(unit, unit, Offset.Zero)
        }) {
            withTransform({ translate(-92f, 6f) }) { drawPeyote(20f) }
            withTransform({ translate(-122f, 12f) }) { drawPeyote(13f) }
            withTransform({ translate(98f, 9f) }) { drawPeyote(16f) }
            drawPerson(breath = wave(clock * 6), sway = wave(clock * 4) * 2f - 1f, lean = lean)
        }
    }
}

private fun at(angle: Float, radius: Float) = Offset(cos(angle), sin(angle)) * radius

/** Beads one next to another around a circle. */
private fun DrawScope.beadRing(center: Offset, radius: Float, count: Int, bead: Float, turn: Float = 0f, colorOf: (Int) -> Color) {
    repeat(count) { index -> drawCircle(colorOf(index), bead, center + at(TAU * (index + turn) / count, radius)) }
}

private fun DrawScope.drawBeadStars(stars: List<Star>, clock: Float, groundY: Float, clear: List<Rect>) {
    stars.forEachIndexed { index, star ->
        val center = Offset(star.x * size.width, star.y * groundY)
        if (clear.any { center in it }) return@forEachIndexed
        val light = 0.35f + 0.65f * wave(clock * star.cycles + star.phase)
        val color = Beads.Row[index % 4]
        val radius = star.radius * density
        if (index % 9 == 0) {
            // The star of eight points of the embroideries
            val reach = radius * 4.5f
            repeat(4) { spoke ->
                val long = if (spoke % 2 == 0) reach else reach * 0.6f
                val end = at(TAU * spoke / 8, long)
                drawLine(color, center - end, center + end, radius * 0.8f, StrokeCap.Round, alpha = light)
            }
            drawCircle(Color.White, radius, center, alpha = light)
        } else {
            drawCircle(color, radius * 2.8f, center, alpha = light * 0.16f)
            drawCircle(color, radius, center, alpha = light)
        }
    }
}

private fun DrawScope.drawBeadMoon(moon: Rect, clock: Float) {
    val center = moon.center
    val radius = moon.width / 2
    val glow = radius * (3f + 0.25f * wave(clock * 4))
    drawCircle(Brush.radialGradient(listOf(Beads.Sun.copy(alpha = 0.32f), Beads.Peyote.copy(alpha = 0.1f), Color.Transparent), center, glow), glow, center)
    drawCircle(Brush.radialGradient(listOf(Color.White, MoonLight, Color(0xFFFFDF8A)), center, radius), radius, center)
    // An eye of God in the middle, and rings of beads up to the edge
    drawPath(rhombus(center, radius * 0.42f), Beads.Turquoise, style = Stroke(radius * 0.07f, join = StrokeJoin.Round))
    drawPath(rhombus(center, radius * 0.28f), Beads.Peyote, style = Stroke(radius * 0.07f, join = StrokeJoin.Round))
    drawPath(rhombus(center, radius * 0.14f), Beads.Marigold)
    beadRing(center, radius * 0.6f, 24, radius * 0.045f) { if (it % 2 == 0) Beads.Marigold else Beads.Peyote }
    beadRing(center, radius * 0.8f, 32, radius * 0.045f) { if (it % 4 < 2) Beads.Cobalt else Beads.Turquoise }
    beadRing(center, radius, 40, radius * 0.06f) { Beads.Row[it % 3] }
    // Rays, which turn so slowly that only the light seems to change
    repeat(16) { ray ->
        val length = if (ray % 2 == 0) 3 else 2
        repeat(length) { step ->
            drawCircle(
                Beads.Row[(ray + step) % 4], radius * (0.055f - 0.01f * step),
                center + at(TAU * (ray / 16f + clock / 16f), radius * (1.18f + 0.15f * step)), alpha = 0.9f - 0.25f * step
            )
        }
    }
}

private fun DrawScope.drawBeadHills(groundY: Float) {
    val w = size.width
    val rise = size.height * 0.07f
    val far = Path().apply {
        moveTo(0f, groundY - rise * 0.9f)
        lineTo(w * 0.18f, groundY - rise * 1.7f)
        lineTo(w * 0.36f, groundY - rise * 0.6f)
        lineTo(w * 0.62f, groundY - rise * 0.5f)
        lineTo(w * 0.82f, groundY - rise * 1.5f)
        lineTo(w, groundY - rise * 0.8f)
        lineTo(w, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(far, Color(0xFF1D0C33))
    drawPath(far, Beads.Cobalt, alpha = 0.7f, style = Stroke(2f * density, join = StrokeJoin.Round))

    fun top(x: Float): Float {
        val t = x / w
        // The same curve as the hill, from one side to the other
        return groundY + rise * 0.15f - rise * t * (1 - t)
    }
    val near = Path().apply {
        moveTo(0f, top(0f))
        for (step in 1..24) lineTo(w * step / 24, top(w * step / 24))
        lineTo(w, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(near, Beads.Panel)
    val bead = 3f * density
    val count = (w / (bead * 2.1f)).toInt().coerceAtLeast(1)
    repeat(count + 1) { index ->
        val x = w * index / count
        drawCircle(Beads.Row[index / 2 % Beads.Row.size], bead, Offset(x, top(x)))
        // Steps below, as in the edges of the clothes
        val depth = listOf(1, 2, 3, 2)[index % 4]
        drawCircle(Beads.Turquoise, bead * 0.6f, Offset(x, top(x) + bead * (1.6f + 1.5f * depth)), alpha = 0.55f)
    }
}

/** Seen from above, as in the paintings of yarn. */
private fun DrawScope.drawPeyote(radius: Float) = scale(1f, 0.62f, Offset.Zero) {
    drawCircle(Color(0xFF0C6B46), radius, Offset.Zero)
    repeat(8) { drawLine(Beads.Green, at(TAU * it / 8, radius * 0.35f), at(TAU * it / 8, radius * 0.95f), 1.8f, StrokeCap.Round) }
    beadRing(Offset.Zero, radius * 0.3f, 8, radius * 0.13f) { Beads.Peyote }
    drawCircle(Beads.Sun, radius * 0.18f, Offset.Zero)
}

// The person stands on y = 0, around x = 0, and "up" is negative. They look at the sky, so what is seen is their back.

private fun DrawScope.drawPerson(breath: Float, sway: Float, lean: Float) {
    drawOval(Color.Black, Offset(-46f, -5f), Size(92f, 13f), alpha = 0.45f)
    drawLegs()
    withTransform({ translate(0f, -1.2f * breath) }) {
        drawArms()
        drawTunic()
        drawBag(sway)
        drawCape()
        drawRect(Skin, Offset(-7f, -154f), Size(14f, 14f))
        rotate(lean * 0.5f, pivot = Offset(0f, -148f)) {
            drawHair()
            drawHat(sway)
        }
    }
}

private fun DrawScope.drawLegs() = listOf(-1f, 1f).forEach { side ->
    drawOval(Color(0xFF6B3A22), Offset(side * 16f - 11f, -7f), Size(22f, 10f))
    val leg = Path().apply {
        moveTo(side * 2f, -76f)
        lineTo(side * 30f, -76f)
        lineTo(side * 29f, -5f)
        lineTo(side * 4f, -5f)
        close()
    }
    drawPath(leg, Brush.horizontalGradient(listOf(CottonShade, Cotton, CottonShade), startX = side * 16f - 16f, endX = side * 16f + 16f))
    embroidery(side * 16.5f - 12f, -22f, 24f, 14f)
}

private fun DrawScope.drawArms() = listOf(-1f, 1f).forEach { side ->
    drawCircle(Skin, 6.5f, Offset(side * 47f, -80f))
    val sleeve = Path().apply {
        moveTo(side * 24f, -142f)
        cubicTo(side * 42f, -142f, side * 48f, -118f, side * 55f, -87f)
        lineTo(side * 39f, -83f)
        lineTo(side * 26f, -112f)
        close()
    }
    drawPath(sleeve, CottonShade)
    drawLine(Beads.Peyote, Offset(side * 40f, -88f), Offset(side * 53f, -91f), 4f)
    drawLine(Beads.Turquoise, Offset(side * 38.5f, -93f), Offset(side * 51.5f, -96f), 3f)
}

private fun DrawScope.drawTunic() {
    val tunic = Path().apply {
        moveTo(-27f, -143f)
        lineTo(27f, -143f)
        lineTo(37f, -56f)
        lineTo(-37f, -56f)
        close()
    }
    drawPath(tunic, Brush.horizontalGradient(listOf(CottonShade, Cotton, CottonShade), startX = -38f, endX = 38f))
    clipPath(tunic) {
        embroidery(-38f, -72f, 76f, 16f)
        // The sash, with its row of small bags
        drawRect(Beads.Crimson, Offset(-38f, -97f), Size(76f, 8f))
        repeat(9) { index ->
            val x = -32f + index * 8f
            drawRect(Beads.Row[index % 4], Offset(x - 3f, -91f), Size(6f, 7f))
        }
    }
}

/** Zigzags and rhombi between two threads. */
private fun DrawScope.embroidery(left: Float, top: Float, width: Float, height: Float) {
    drawRect(Beads.Obsidian, Offset(left, top), Size(width, height))
    drawLine(Beads.Peyote, Offset(left, top), Offset(left + width, top), 2.2f)
    drawLine(Beads.Turquoise, Offset(left, top + height), Offset(left + width, top + height), 2.2f)
    val count = (width / 12f).toInt().coerceAtLeast(1)
    val step = width / count
    repeat(count) { index ->
        val center = Offset(left + step * (index + 0.5f), top + height / 2)
        drawPath(rhombus(center, height * 0.36f), Beads.Row[(index + 2) % 4])
        drawCircle(Beads.Obsidian, height * 0.1f, center)
    }
}

/** It hangs from a shoulder. */
private fun DrawScope.drawBag(sway: Float) {
    drawLine(Beads.Sun, Offset(-22f, -138f), Offset(34f, -86f), 3.2f)
    rotate(sway * 2f, pivot = Offset(34f, -88f)) {
        drawRect(Beads.Cobalt, Offset(22f, -88f), Size(26f, 25f))
        drawRect(Beads.Sun, Offset(22f, -88f), Size(26f, 25f), style = Stroke(2f))
        drawPath(rhombus(Offset(35f, -75.5f), 9f), Beads.Peyote)
        drawPath(rhombus(Offset(35f, -75.5f), 4.5f), Beads.Sun)
        repeat(4) { drawLine(Beads.Crimson, Offset(25f + it * 6.6f, -62f), Offset(25f + it * 6.6f, -55f), 2.6f, StrokeCap.Round) }
    }
}

private fun DrawScope.drawCape() {
    val cape = Path().apply {
        moveTo(-14f, -149f)
        lineTo(14f, -149f)
        quadraticTo(36f, -145f, 41f, -122f)
        lineTo(0f, -99f)
        lineTo(-41f, -122f)
        quadraticTo(-36f, -145f, -14f, -149f)
        close()
    }
    drawPath(cape, Cotton)
    clipPath(cape) {
        val center = Offset(0f, -127f)
        listOf(20f to Beads.Turquoise, 14f to Beads.Peyote, 8f to Beads.Marigold).forEach { (reach, color) ->
            drawPath(rhombus(center, reach), color, style = Stroke(3f, join = StrokeJoin.Round))
        }
        drawPath(rhombus(center, 4f), Beads.Cobalt)
        listOf(-1f, 1f).forEach { side ->
            drawPath(rhombus(Offset(side * 26f, -129f), 6f), Beads.Cobalt)
            drawPath(rhombus(Offset(side * 26f, -129f), 2.8f), Beads.Sun)
        }
    }
    drawPath(cape, Beads.Crimson, style = Stroke(4.5f, join = StrokeJoin.Round))
}

private fun DrawScope.drawHair() {
    val hair = Path().apply {
        moveTo(-17f, -172f)
        lineTo(17f, -172f)
        cubicTo(20f, -156f, 19f, -146f, 15f, -139f)
        quadraticTo(0f, -134f, -15f, -139f)
        cubicTo(-19f, -146f, -20f, -156f, -17f, -172f)
        close()
    }
    drawPath(hair, Hair)
}

/** With the head back to look up, its top is what faces us. */
private fun DrawScope.drawHat(sway: Float) {
    val center = Offset(0f, -174f)
    // What hangs from the brim
    for (index in -4..4) {
        val x = index * 11.5f
        val y = center.y + 23f * kotlin.math.sqrt(1f - (x / 52f) * (x / 52f))
        val end = Offset(x + sway * 1.6f, y + 9f)
        drawLine(Beads.Sun, Offset(x, y), end, 1.2f)
        drawCircle(if (index % 2 == 0) Beads.Crimson else Beads.Peyote, 3.6f, end)
    }
    listOf(-20f to Beads.Turquoise, -4f to Beads.Peyote, 13f to Beads.Green).forEach { (angle, color) ->
        rotate(angle + sway * 1.5f, pivot = center) {
            val feather = Path().apply {
                moveTo(center.x, center.y - 8f)
                quadraticTo(center.x - 8f, center.y - 28f, center.x, center.y - 43f)
                quadraticTo(center.x + 8f, center.y - 28f, center.x, center.y - 8f)
                close()
            }
            drawPath(feather, color)
            drawLine(Color.White, Offset(center.x, center.y - 9f), Offset(center.x, center.y - 38f), 1.1f, alpha = 0.8f)
        }
    }
    scale(1f, 0.46f, pivot = center) {
        drawCircle(StrawShade, 52f, center + Offset(0f, 5f))
        drawCircle(Straw, 52f, center)
        beadRing(center, 48f, 44, 2.9f) { Beads.Row[it / 2 % 4] }
        repeat(12) { drawPath(rhombus(center + at(TAU * it / 12, 36f), 6.5f), Beads.Row[it % 3]) }
        beadRing(center, 26f, 26, 2.4f) { if (it % 2 == 0) Beads.Cobalt else Beads.Peyote }
    }
    drawOval(StrawShade, Offset(-20f, center.y - 15f), Size(40f, 25f))
    drawOval(Straw, Offset(-18f, center.y - 19f), Size(36f, 23f))
    drawPath(rhombus(center + Offset(0f, -8f), 8f), Beads.Turquoise)
    drawPath(rhombus(center + Offset(0f, -8f), 4f), Beads.Peyote)
}
