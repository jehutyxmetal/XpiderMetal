package com.jehutyx.apps.xpidermetal.ui.vis

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Gold is only for what matters most. */
internal val VisGold = Color(0xFFE0B04A)

/** The diamond turns around like a coin and shines when the song becomes one of the Very Important ones. */
@Composable
internal fun VisButton(isVis: Boolean, onToggle: () -> Unit) {
    val scope = rememberCoroutineScope()
    val turn = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    // At its end there is nothing to see
    val shine = remember { Animatable(1f) }
    IconButton(
        onClick = {
            // Only for a touch, like the heart
            scope.launch {
                scale.snapTo(if (isVis) 0.8f else 0.4f)
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            }
            if (!isVis) {
                scope.launch {
                    turn.snapTo(0f)
                    turn.animateTo(720f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
                }
                scope.launch {
                    shine.snapTo(0f)
                    shine.animateTo(1f, tween(durationMillis = 900, easing = LinearOutSlowInEasing))
                }
            }
            onToggle()
        },
        modifier = Modifier.drawBehind { if (shine.value < 1f) drawShine(shine.value) }
    ) {
        Icon(
            imageVector = if (isVis) Icons.Filled.Diamond else Icons.Outlined.Diamond,
            contentDescription = stringResource(if (isVis) R.string.vis_unmark else R.string.vis_mark),
            tint = if (isVis) VisGold else LocalContentColor.current,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    rotationY = turn.value
                    scaleX = scale.value
                    scaleY = scale.value
                    cameraDistance = 12f * density
                }
        )
    }
}

/** A ring that opens, with rays that go out of it. */
private fun DrawScope.drawShine(progress: Float) {
    val fade = 1f - progress
    val radius = size.minDimension * (0.25f + 0.45f * progress)
    drawCircle(VisGold.copy(alpha = fade), radius, style = Stroke(2.dp.toPx() * fade))
    repeat(RAYS) { index ->
        val angle = 2 * PI.toFloat() * index / RAYS + progress * 0.5f
        val direction = Offset(cos(angle), sin(angle))
        // Long and short ones, like the sparkle of a gem
        val length = size.minDimension * (if (index % 2 == 0) 0.30f else 0.16f) * fade
        drawLine(
            color = VisGold.copy(alpha = fade),
            start = center + direction * radius,
            end = center + direction * (radius + length),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private const val RAYS = 12
