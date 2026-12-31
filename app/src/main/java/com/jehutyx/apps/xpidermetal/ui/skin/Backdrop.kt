package com.jehutyx.apps.xpidermetal.ui.skin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.XpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.XpiderTypography
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val SPOKES = 16

/** What is behind all the screens of the app. Always the same boxes, so that changing the theme doesn't start the screens again. */
@Composable
fun SkinBackdrop(content: @Composable () -> Unit) {
    val picture = if (LocalXpiderTokens.current.isHuichol) Modifier.sacredWeb() else Modifier
    Box(Modifier.fillMaxSize().then(picture), propagateMinConstraints = true) { content() }
}

/** For the game, which has its own look: it keeps its letters, and nothing is seen behind it. */
@Composable
fun WithoutSkin(content: @Composable () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val isHuichol = tokens.isHuichol
    val background = MaterialTheme.colorScheme.background
    MaterialTheme(typography = if (isHuichol) XpiderTypography else MaterialTheme.typography) {
        CompositionLocalProvider(
            LocalXpiderTokens provides if (isHuichol) XpiderTokens(screen = background) else tokens
        ) {
            Box(Modifier.fillMaxSize().then(if (isHuichol) Modifier.background(background) else Modifier), propagateMinConstraints = true) { content() }
        }
    }
}

/** The web, the eyes of God and the loose beads. They don't move, so they are painted once and kept as a picture. */
internal fun Modifier.sacredWeb(): Modifier = drawWithCache {
    val width = size.width.toInt().coerceAtLeast(1)
    val height = size.height.toInt().coerceAtLeast(1)
    val picture = ImageBitmap(width, height)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(picture), Size(width.toFloat(), height.toFloat())) { paintBackdrop() }
    onDrawBehind { drawImage(picture) }
}

private fun DrawScope.paintBackdrop() {
    drawRect(Beads.Obsidian)
    val center = Offset(size.width / 2, size.height * 0.36f)
    val reach = hypot(size.width, size.height) * 0.72f
    drawCircle(Brush.radialGradient(listOf(Beads.Peyote.copy(alpha = 0.12f), Color.Transparent), center, reach * 0.6f), reach * 0.6f, center)
    paintWeb(center, reach)
    drawRect(Brush.radialGradient(0.3f to Color.Transparent, 0.85f to Beads.Obsidian.copy(alpha = 0.7f), 1f to Beads.Obsidian, center = center, radius = reach))
    val eye = size.minDimension * 0.34f
    paintEye(Offset(size.width, size.height * 0.14f), eye)
    paintEye(Offset(0f, size.height * 0.78f), eye)
    paintLooseBeads()
}

private fun DrawScope.paintWeb(center: Offset, reach: Float) {
    fun at(spoke: Float, distance: Float): Offset {
        val angle = 2 * PI.toFloat() * (spoke + 0.5f) / SPOKES
        return center + Offset(cos(angle), sin(angle)) * distance
    }
    repeat(SPOKES) { drawLine(Beads.Turquoise.copy(alpha = 0.16f), center, at(it.toFloat(), reach), 1.dp.toPx()) }
    val rings = 9
    for (ring in 1..rings) {
        val distance = reach * ring / rings
        val path = Path()
        repeat(SPOKES) { spoke ->
            val from = at(spoke.toFloat(), distance)
            val to = at(spoke + 1f, distance)
            // The thread hangs towards the middle
            val hang = at(spoke + 0.5f, distance * 0.86f)
            if (spoke == 0) path.moveTo(from.x, from.y)
            path.quadraticTo(hang.x, hang.y, to.x, to.y)
        }
        drawPath(path, Beads.Row[ring % 3].copy(alpha = 0.18f), style = Stroke(1.dp.toPx()))
    }
}

/** A tsikuri: yarn of one color after another around a cross. Dim, because there is text over it. */
private fun DrawScope.paintEye(center: Offset, radius: Float) {
    val turns = 12
    for (turn in turns downTo 1) {
        val reach = radius * turn / turns
        val color = if (turn == 1) Color.White else Beads.Row[(turn / 2) % Beads.Row.size]
        drawPath(rhombus(center, reach), color.copy(alpha = if (turn % 2 == 0) 0.24f else 0.1f), style = Stroke(radius / turns * 0.5f))
    }
}

internal fun rhombus(center: Offset, reach: Float) = Path().apply {
    moveTo(center.x, center.y - reach)
    lineTo(center.x + reach, center.y)
    lineTo(center.x, center.y + reach)
    lineTo(center.x - reach, center.y)
    close()
}

private fun DrawScope.paintLooseBeads() {
    val random = Random(16)
    repeat(80) {
        val color = Beads.Row[random.nextInt(Beads.Row.size)]
        val place = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
        val radius = (0.8f + 1.4f * random.nextFloat()).dp.toPx()
        drawCircle(color.copy(alpha = 0.1f), radius * 3, place)
        drawCircle(color.copy(alpha = 0.5f), radius, place)
    }
}
