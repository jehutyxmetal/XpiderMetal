package com.jehutyx.apps.xpidermetal.ui.vis

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.mood.icon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The songs as planets with their covers, around the icon of the profile. Those that don't fit are stars, so that the
 * sky fills up as songs are added.
 */
@Composable
internal fun VisScene(songs: List<Track>, mood: Mood?, modifier: Modifier = Modifier) {
    // One clock: each motion repeats a whole number of times in it, so the loop has no seam
    val clock by rememberInfiniteTransition(label = "vis").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing)),
        label = "clock"
    )
    val planets = remember(songs) { songs.take(MAX_PLANETS) }
    val stars = remember(songs.size) {
        val random = Random(7)
        List((BASE_STARS + songs.size).coerceAtMost(MAX_STARS)) { Star(random.nextFloat(), random.nextFloat(), random.nextFloat()) }
    }
    BoxWithConstraints(modifier.background(SKY).clipToBounds(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val radiusX = with(density) { (maxWidth / 2 - PLANET).toPx() }.coerceAtLeast(0f)
        val radiusY = with(density) { (maxHeight / 2 - PLANET / 2 - 8.dp).toPx() }.coerceAtLeast(0f)

        fun placeOf(index: Int): Offset {
            // On two orbits that turn the opposite way
            val isInner = planets.size > 4 && index % 2 == 1
            val angle = TURN * (index / planets.size.toFloat() + if (isInner) -clock else clock)
            val reach = if (isInner) 0.62f else 1f
            return Offset(cos(angle) * radiusX * reach, sin(angle) * radiusY * reach)
        }

        Canvas(Modifier.fillMaxSize()) {
            stars.forEach { star ->
                val twinkle = 0.5f + 0.5f * sin(TURN * (clock * 6 + star.phase))
                drawCircle(
                    Color.White.copy(alpha = 0.15f + 0.6f * twinkle), (0.6f + star.phase).dp.toPx(), Offset(star.x * size.width, star.y * size.height)
                )
            }
            val pulse = 0.5f + 0.5f * sin(TURN * clock * 10)
            val glow = 70.dp.toPx() * (1f + 0.2f * pulse)
            drawCircle(Brush.radialGradient(listOf(VisGold.copy(alpha = 0.45f), Color.Transparent), center, glow), glow)
            planets.indices.forEach { index ->
                drawLine(VisGold.copy(alpha = 0.25f), center, center + placeOf(index), 1.dp.toPx())
            }
        }

        planets.forEachIndexed { index, track ->
            Box(
                Modifier
                    .graphicsLayer {
                        val place = placeOf(index)
                        translationX = place.x
                        translationY = place.y
                    }
                    .size(PLANET)
                    .clip(CircleShape)
                    .border(1.dp, VisGold, CircleShape)
            ) { TrackArtwork(uri = track.albumArtUri, size = PLANET, cornerRadius = 0.dp) }
        }

        Icon(
            imageVector = mood?.icon ?: Icons.Filled.Diamond,
            contentDescription = null,
            tint = VisGold,
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    val beat = 1f + 0.08f * sin(TURN * clock * 10)
                    scaleX = beat
                    scaleY = beat
                }
        )
    }
}

private class Star(val x: Float, val y: Float, val phase: Float)

private val SKY = Color(0xFF0B0B12)
private val PLANET = 44.dp
private const val TURN = 2 * PI.toFloat()
private const val LOOP_MS = 40_000
private const val MAX_PLANETS = 8
private const val BASE_STARS = 24
private const val MAX_STARS = 120
