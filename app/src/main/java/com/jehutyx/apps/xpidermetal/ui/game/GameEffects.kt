package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.withThousands
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** With fewer notes in a row it would come and go all the time. */
internal const val SHOWN_COMBO = 5

private const val HOTTEST_COMBO = 60f
private val Ember = Color(0xFFE02200)
private val Fire = Color(0xFFFF7A00)
private val Flame = Color(0xFFFFE45C)
private val FireText = Brush.verticalGradient(listOf(Color(0xFFFFF6C9), Flame, Fire, Ember))

/** Goes from 0 to 1 again and again. Read it only while drawing. */
@Composable
private fun rememberBeat(lastsMs: Int): State<Float> = rememberInfiniteTransition(label = "beat")
    .animateFloat(0f, 1f, infiniteRepeatable(tween(lastsMs, easing = LinearEasing), RepeatMode.Restart), label = "beat")

/** The notes in a row, on fire. The more there are, the bigger it gets and the more it shakes. */
@Composable
internal fun ComboFire(combo: Int, modifier: Modifier = Modifier) {
    val heat = (combo / HOTTEST_COMBO).coerceAtMost(1f)
    val beat = rememberBeat(1_200)
    val pop = remember { Animatable(1f) }
    LaunchedEffect(combo) {
        pop.snapTo(1.18f)
        pop.animateTo(1f, tween(160))
    }
    Column(
        // The score says it too, and this changes with every note
        modifier.clearAndSetSemantics {}.graphicsLayer {
            val size = pop.value * (0.85f + 0.35f * heat)
            scaleX = size
            scaleY = size
            // Any transparency here would cut the flames at the edges
        }.drawBehind { drawFire(beat.value, heat) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BurningText(stringResource(R.string.game_combo_word).uppercase(), 20, beat, 1f + 2f * heat)
        BurningText(combo.withThousands(), 46, beat, 1.5f + 4f * heat)
    }
}

/** Each letter shakes on its own. */
@Composable
private fun BurningText(text: String, size: Int, beat: State<Float>, shake: Float) = Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
    val style = TextStyle(brush = FireText, fontSize = size.sp, lineHeight = size.sp, fontWeight = FontWeight.Black, shadow = Shadow(Ember, blurRadius = size * 0.6f))
    text.forEachIndexed { index, letter ->
        Text(letter.toString(), style = style, modifier = Modifier.graphicsLayer {
            // Whole turns, to end where it begins
            val turn = beat.value * 2f * PI.toFloat()
            translationX = sin(turn * 13f + index * 2.1f) * shake.dp.toPx()
            translationY = sin(turn * 17f + index * 3.7f) * shake.dp.toPx()
            rotationZ = sin(turn * 11f + index * 1.3f) * shake * 1.2f
        })
    }
}

private val Sparks = Random(5).let { chance -> List(34) { FloatArray(4) { chance.nextFloat() } } }

private fun DrawScope.drawFire(beat: Float, heat: Float) {
    for ((place, start, size, sway) in Sparks) {
        val gone = (beat + start) % 1f
        val left = 1f - gone
        val x = this.size.width * (-0.1f + 1.2f * place) + sin((gone * 2f + sway) * 2f * PI.toFloat()) * 7.dp.toPx()
        val y = this.size.height * (1.02f - gone * (0.8f + 0.5f * heat))
        val radius = (9f + 15f * size) * (0.75f + 0.5f * heat) * (0.3f + 0.7f * left) * 1.dp.toPx()
        val color = if (gone < 0.35f) lerp(Flame, Fire, gone / 0.35f) else lerp(Fire, Ember, (gone - 0.35f) / 0.65f)
        val center = Offset(x, y)
        // It comes in too, or it would appear from nowhere
        val light = 0.5f * left * (gone * 8f).coerceAtMost(1f)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = light), color.copy(alpha = 0f)), center, radius), radius, center, blendMode = BlendMode.Plus)
    }
}

/** The crowd, when a song is left before its end. A touch skips it. */
@Composable
internal fun Boo(onSkip: () -> Unit) {
    val beat = rememberBeat(900)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.75f)).clickable(onClick = onSkip), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                stringResource(R.string.game_boo).uppercase(), fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.Black, color = Color(0xFFFF3B30),
                modifier = Modifier.graphicsLayer {
                    val turn = beat.value * 2f * PI.toFloat()
                    translationX = sin(turn * 9f) * 7.dp.toPx()
                    rotationZ = sin(turn * 3f) * 4f
                }
            )
            Text(stringResource(R.string.game_boo_skip), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** A checkered flag goes by and leaves confetti. Nothing once it is over. */
@Composable
internal fun FinishParty(finishedAtNs: Long, modifier: Modifier = Modifier) {
    var now by remember(finishedAtNs) { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(finishedAtNs) { while (now - finishedAtNs < PARTY_NS) withFrameNanos { now = System.nanoTime() } }
    Canvas(modifier) {
        val seconds = (now - finishedAtNs) / 1e9f
        if (seconds > PARTY_NS / 1e9f) return@Canvas
        drawConfetti(seconds)
        drawFlag(seconds)
    }
}

private fun DrawScope.drawFlag(seconds: Float) {
    val gone = seconds / 1.3f
    if (gone > 1f) return
    val side = size.width / 10f
    val top = -side * 4f + (size.height + side * 4f) * gone * gone
    for (row in 0 until 4) for (column in 0 until 10) {
        val wave = sin(column * 0.8f + seconds * 9f) * side * 0.3f
        drawRect(if ((row + column) % 2 == 0) Color.White else Color.Black, Offset(column * side, top + row * side + wave), Size(side + 1f, side + 1f))
    }
}

private val Confetti = Random(3).let { chance -> List(90) { FloatArray(5) { chance.nextFloat() } } }

private fun DrawScope.drawConfetti(seconds: Float) {
    Confetti.forEachIndexed { index, (place, start, speed, sway, turn) ->
        val time = seconds - 0.3f - start * 1.1f
        if (time <= 0f) return@forEachIndexed
        val y = size.height * time * (0.34f + 0.3f * speed) - 20.dp.toPx()
        if (y > size.height) return@forEachIndexed
        val center = Offset(size.width * place + sin(time * (2f + 2f * sway) + turn * 6f) * 22.dp.toPx(), y)
        val left = ((PARTY_NS / 1e9f - seconds) / 0.6f).coerceIn(0f, 1f)
        // Seen from its edge as it turns
        val width = 9.dp.toPx() * (0.25f + 0.75f * kotlin.math.abs(sin(time * 5f + turn * 6f)))
        rotate(turn * 360f + time * 140f * (sway - 0.5f), center) {
            drawRect(LaneColors[index % LaneColors.size], center - Offset(width / 2, 6.dp.toPx()), Size(width, 12.dp.toPx()), alpha = left)
        }
    }
}

private const val PARTY_NS = 4_500_000_000L
