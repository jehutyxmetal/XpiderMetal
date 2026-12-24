package com.xpidermetal.app.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.ui.theme.LocalXpiderTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** The heart beats when it is touched, and throws dots around when the song becomes a favorite. */
@Composable
internal fun LikeButton(isFavorite: Boolean, onToggle: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    // At its end there is nothing to see
    val burst = remember { Animatable(1f) }
    val color = LocalXpiderTokens.current.signal
    IconButton(
        onClick = {
            // Only for a touch: the next song may be a favorite too, and that is no reason to celebrate
            scope.launch {
                scale.snapTo(if (isFavorite) 0.8f else 0.5f)
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow))
            }
            scope.launch {
                burst.snapTo(if (isFavorite) 1f else 0f)
                burst.animateTo(1f, tween(durationMillis = 550, easing = LinearOutSlowInEasing))
            }
            onToggle()
        },
        modifier = Modifier.drawBehind { if (burst.value < 1f) drawBurst(burst.value, color) }
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = stringResource(R.string.favorite),
            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
        )
    }
}

private fun DrawScope.drawBurst(progress: Float, color: Color) {
    val distance = size.minDimension * (0.25f + 0.35f * progress)
    repeat(BURST_DOTS) { index ->
        val angle = 2 * PI.toFloat() * index / BURST_DOTS
        drawCircle(
            color = color,
            radius = 3.dp.toPx() * (1f - progress),
            center = center + Offset(cos(angle) * distance, sin(angle) * distance)
        )
    }
}

private const val BURST_DOTS = 10
