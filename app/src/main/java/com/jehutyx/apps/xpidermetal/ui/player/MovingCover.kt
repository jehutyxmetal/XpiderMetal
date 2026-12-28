package com.jehutyx.apps.xpidermetal.ui.player

import android.animation.ValueAnimator
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.lifecycle.compose.LifecycleStartEffect
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.CoverMotion
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import com.jehutyx.apps.xpidermetal.player.AudioSpectrum
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Its [content] with something that moves, only while [isMoving]. Otherwise it stays as it was. */
@Composable
internal fun MovingCover(
    motion: CoverMotion,
    isMoving: Boolean,
    modifier: Modifier = Modifier,
    /** For what follows the music. Without it, it keeps a beat of its own. */
    spectrum: AudioSpectrum? = null,
    content: @Composable BoxScope.() -> Unit
) {
    var seconds by remember(motion) { mutableFloatStateOf(0f) }
    var beat by remember(motion) { mutableFloatStateOf(0f) }
    val listens = motion == CoverMotion.BEAT && spectrum != null
    if (listens && spectrum != null) {
        LifecycleStartEffect(spectrum) {
            spectrum.watch()
            onStopOrDispose { spectrum.unwatch() }
        }
    }
    LaunchedEffect(motion, isMoving) {
        // Whoever turned the animations of Android off doesn't want these either
        if (motion == CoverMotion.NONE || !isMoving || !ValueAnimator.areAnimatorsEnabled()) {
            beat = 0f
            return@LaunchedEffect
        }
        val heard = FloatArray(AudioSpectrum.BANDS)
        val levels = FloatArray(AudioSpectrum.BANDS)
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val step = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                seconds += step
                if (listens && spectrum != null) {
                    if (!spectrum.read(heard)) heard.fill(0f)
                    follow(levels, heard, step)
                    beat = maxOf(levels[0], levels[1], levels[2])
                } else {
                    beat = (1f - (seconds * 2f) % 1f).let { it * it }
                }
            }
        }
    }
    // The clock is only read here, so it redraws without recomposing
    Box(if (motion == CoverMotion.NONE) modifier else modifier.drawWithContent { drawMotion(motion, seconds, beat) }, content = content)
}

private const val TURN = 2 * PI.toFloat()

private fun wave(turns: Float): Float = 0.5f - 0.5f * cos(turns * TURN)

private fun ContentDrawScope.drawMotion(motion: CoverMotion, t: Float, beat: Float) {
    val cover = this
    when (motion) {
        CoverMotion.NONE -> drawContent()
        CoverMotion.BREATH -> scale(1f + 0.07f * wave(t / 6f)) { cover.drawContent() }
        CoverMotion.BEAT -> scale(1f + 0.12f * beat) { cover.drawContent() }
        // Bigger than its place, so that no edge is seen
        CoverMotion.DRIFT -> translate(size.width * 0.08f * sin(t / 16f * TURN), size.height * 0.08f * sin(t / 23f * TURN)) {
            scale(1.2f) { cover.drawContent() }
        }
        CoverMotion.GLITCH -> drawGlitch(t)
        CoverMotion.SCAN -> {
            drawContent()
            val height = size.height * 0.3f
            val top = (t / 3.5f % 1f) * (size.height + height) - height
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f)), top, top + height),
                Offset(0f, top), Size(size.width, height), blendMode = BlendMode.Screen
            )
            val gap = size.height / 60f
            repeat(60) { drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, it * gap), Size(size.width, gap / 2)) }
        }
        CoverMotion.FILM -> drawFilm(t)
        CoverMotion.EMBERS -> {
            drawContent()
            drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xFFFF4A00).copy(alpha = 0.22f + 0.13f * wave(t / 1.7f))))
            particles(60) { seed, speed, place ->
                val life = (t * (0.10f + 0.14f * speed) + seed) % 1f
                val x = place + 0.04f * sin((t * 0.4f + seed) * TURN)
                val color = if (seed < 0.5f) Color(0xFFFFB347) else Color(0xFFFF5A1F)
                val center = Offset(x * size.width, (1f - life) * size.height)
                val radius = size.width * (0.005f + 0.008f * speed)
                val alpha = (1.4f * (1f - life)).coerceAtMost(1f)
                // Its glow, and the ember
                drawCircle(color.copy(alpha = 0.3f * alpha), radius * 2.6f, center)
                drawCircle(color.copy(alpha = alpha), radius, center)
            }
        }
        CoverMotion.SNOW -> {
            drawContent()
            particles(60) { seed, speed, place ->
                val fall = (t * (0.05f + 0.09f * speed) + seed) % 1f
                val x = place + 0.03f * sin((t * 0.15f + seed) * TURN)
                drawCircle(Color.White.copy(alpha = 0.45f + 0.5f * speed), size.width * (0.005f + 0.010f * speed), Offset(x * size.width, fall * size.height))
            }
        }
        CoverMotion.RAIN -> {
            drawContent()
            drawRect(Color(0xFF0A1424).copy(alpha = 0.3f))
            particles(70) { seed, speed, place ->
                val fall = (t * (0.9f + 0.8f * speed) + seed) % 1f * 1.2f - 0.1f
                val length = 0.05f + 0.06f * speed
                drawLine(
                    Color(0xFFBFD4EA).copy(alpha = 0.25f + 0.4f * speed),
                    Offset((place - fall * 0.06f) * size.width, fall * size.height),
                    Offset((place - (fall + length) * 0.06f) * size.width, (fall + length) * size.height),
                    size.width * 0.006f
                )
            }
        }
        CoverMotion.LIGHTNING -> drawLightning(t)
    }
}

/** Always the same ones. Each is told apart by three numbers from 0 to 1. */
private inline fun particles(count: Int, draw: (seed: Float, speed: Float, place: Float) -> Unit) {
    val random = Random(11)
    repeat(count) { draw(random.nextFloat(), random.nextFloat(), random.nextFloat()) }
}

/** Calm most of the time, with short bursts. */
private fun ContentDrawScope.drawGlitch(t: Float) {
    val cover = this
    drawContent()
    val isBurst = t % 2.6f < 0.6f
    val random = Random((t * 14).toInt())
    repeat(if (isBurst) 7 else 1) {
        val top = random.nextFloat() * size.height
        val height = size.height * (0.02f + 0.09f * random.nextFloat())
        val shift = (random.nextFloat() - 0.5f) * size.width * if (isBurst) 0.22f else 0.02f
        val tint = if (random.nextBoolean()) Color(0xFFFF0040) else Color(0xFF00E5FF)
        clipRect(top = top, bottom = top + height) {
            translate(left = shift) { cover.drawContent() }
            if (isBurst) drawRect(tint.copy(alpha = 0.35f), blendMode = BlendMode.Screen)
        }
    }
}

/** An old reel, at the frames per second of then. */
private fun ContentDrawScope.drawFilm(t: Float) {
    val cover = this
    val random = Random((t * 12).toInt())
    translate(0f, (random.nextFloat() - 0.5f) * size.height * 0.012f) { scale(1.02f) { cover.drawContent() } }
    drawRect(Color(0xFF2A1A08).copy(alpha = 0.18f + 0.16f * random.nextFloat()))
    repeat(2) {
        val x = random.nextFloat() * size.width
        drawLine(Color.White.copy(alpha = 0.25f), Offset(x, 0f), Offset(x + size.width * 0.01f, size.height), size.width * 0.002f)
    }
    repeat(9) {
        drawCircle(Color.Black.copy(alpha = 0.55f), size.width * 0.006f * random.nextFloat(), Offset(random.nextFloat() * size.width, random.nextFloat() * size.height))
    }
}

/** Far apart, and with a single soft flash each time: quick ones can harm some people. */
private fun ContentDrawScope.drawLightning(t: Float) {
    drawContent()
    val since = t % STORM_SEC
    val light = if (since < FLASH_SEC) 1f - since / FLASH_SEC else 0f
    drawRect(Color(0xFF060A18).copy(alpha = 0.45f * (1f - light)))
    if (light <= 0f) return
    drawRect(Color(0xFFCFDCFF).copy(alpha = 0.35f * light), blendMode = BlendMode.Screen)
    drawBolt(Random((t / STORM_SEC).toInt()), Color.White.copy(alpha = light))
}

private fun DrawScope.drawBolt(random: Random, color: Color) {
    var x = size.width * (0.2f + 0.6f * random.nextFloat())
    val path = Path().apply { moveTo(x, 0f) }
    repeat(8) { step ->
        x += (random.nextFloat() - 0.5f) * size.width * 0.2f
        path.lineTo(x, size.height * 0.8f * (step + 1) / 8)
    }
    drawPath(path, color.copy(alpha = color.alpha * 0.3f), style = Stroke(size.width * 0.03f))
    drawPath(path, color, style = Stroke(size.width * 0.008f))
}

private const val STORM_SEC = 5f
private const val FLASH_SEC = 0.9f

@get:StringRes
internal val CoverMotion.label: Int
    get() = when (this) {
        CoverMotion.NONE -> R.string.cover_look_none
        CoverMotion.BREATH -> R.string.motion_breath
        CoverMotion.DRIFT -> R.string.motion_drift
        CoverMotion.BEAT -> R.string.motion_beat
        CoverMotion.GLITCH -> R.string.cover_fx_glitch
        CoverMotion.SCAN -> R.string.motion_scan
        CoverMotion.FILM -> R.string.motion_film
        CoverMotion.EMBERS -> R.string.motion_embers
        CoverMotion.SNOW -> R.string.motion_snow
        CoverMotion.RAIN -> R.string.motion_rain
        CoverMotion.LIGHTNING -> R.string.motion_lightning
    }

/** Null is the cover as it is. */
@get:StringRes
internal val CoverEffect?.label: Int
    get() = when (this) {
        null -> R.string.cover_look_none
        CoverEffect.MONO -> R.string.cover_fx_mono
        CoverEffect.CONTRAST -> R.string.cover_fx_contrast
        CoverEffect.SEPIA -> R.string.cover_fx_sepia
        CoverEffect.BLOOD -> R.string.cover_fx_blood
        CoverEffect.FROST -> R.string.cover_fx_frost
        CoverEffect.NEGATIVE -> R.string.cover_fx_negative
        CoverEffect.POSTER -> R.string.cover_fx_poster
        CoverEffect.DOTS -> R.string.cover_fx_dots
        CoverEffect.PIXELS -> R.string.cover_fx_pixels
        CoverEffect.SCANLINES -> R.string.cover_fx_scanlines
        CoverEffect.GLITCH -> R.string.cover_fx_glitch
        CoverEffect.VIGNETTE -> R.string.cover_fx_vignette
    }
