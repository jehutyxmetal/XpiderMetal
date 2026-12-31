package com.jehutyx.apps.xpidermetal.ui.skin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** The border of a card. With the Huichol theme it is made of beads, or a quiet golden thread if there are many [isSmall] ones together. */
@Composable
fun cardBorder(usual: BorderStroke?, isSmall: Boolean = false): BorderStroke? = when {
    !LocalXpiderTokens.current.isHuichol -> usual
    isSmall -> BorderStroke(1.5.dp, Beads.Sun.copy(alpha = 0.5f))
    else -> beadBorder()
}

@Composable
internal fun beadBorder(width: Dp = 3.dp) = BorderStroke(width, rememberBeadBrush())

/** Diagonal rows of beads, one color after another. */
@Composable
internal fun rememberBeadBrush(): Brush {
    val density = LocalDensity.current
    return remember(density) { beadBrush(with(density) { 6.dp.toPx() }) }
}

internal fun beadBrush(bead: Float): Brush {
    val colors = Beads.Row
    val stops = colors.flatMapIndexed { index, color ->
        listOf(index / colors.size.toFloat() to color, (index + 1) / colors.size.toFloat() to color)
    }
    val length = bead * colors.size * 0.7071f
    return Brush.linearGradient(*stops.toTypedArray(), start = Offset.Zero, end = Offset(length, length), tileMode = TileMode.Repeated)
}

/** Of what plays the music. Green as in the game with the Huichol theme. It has the same color over it as the primary one. */
@Composable
fun playColor(): Color = if (LocalXpiderTokens.current.isHuichol) Beads.Green else MaterialTheme.colorScheme.primary

/** For a title that is not in a bar. */
@Composable
fun Modifier.yarnTitle(): Modifier = if (LocalXpiderTokens.current.isHuichol) yarn() else this

/** Of the text that deletes something, where the usual one has no color of its own. */
@Composable
fun destructiveColor(): Color = if (LocalXpiderTokens.current.isHuichol) Beads.CrimsonText else Color.Unspecified

/** The colors of the yarn over what is drawn. */
internal fun Modifier.yarn(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(Beads.Yarn, blendMode = BlendMode.SrcIn)
    }

/** The light of a bead around it. */
internal fun Modifier.glow(color: Color, radius: Dp): Modifier = drawBehind {
    val reach = radius.toPx()
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), center, reach), reach)
}

/** Leans forward, always by the same angle. */
internal val SlantedShape = GenericShape { size, _ ->
    val lean = minOf(size.height * 0.3f, size.width / 4)
    moveTo(lean, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - lean, size.height)
    lineTo(0f, size.height)
    close()
}

/** A round gem as those of the frets of the game, with the light on it. */
@Composable
internal fun FretGem(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(14.dp)) {
    val line = 1.5.dp.toPx()
    drawCircle(color)
    drawOval(Color.White.copy(alpha = 0.75f), Offset(size.width * 0.28f, size.height * 0.16f), Size(size.width * 0.44f, size.height * 0.26f))
    drawCircle(Color.White, size.minDimension / 2 - line / 2, style = Stroke(line))
}
