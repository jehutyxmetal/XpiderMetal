package com.jehutyx.apps.xpidermetal.ui.player

import android.graphics.Matrix
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SweepGradientShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.LifecycleStartEffect
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.util.BeatDetector
import com.jehutyx.apps.xpidermetal.player.AudioSpectrum
import com.jehutyx.apps.xpidermetal.ui.theme.AlbumArtPaletteExtractor
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** What the frame around the cover looks like. Read it only while drawing, since it can change in every frame. */
@Stable
internal class CoverFrame(color: Color) {
    /** Around the cover, one after the other. A single one is a plain frame. */
    var colors by mutableStateOf(listOf(color))
    var degrees by mutableFloatStateOf(0f)

    /** How strong each band sounds. */
    val levels = FloatArray(AudioSpectrum.BANDS)

    /** Changes with [levels], which can't be observed. */
    var tick by mutableLongStateOf(0L)
}

@get:StringRes
internal val FrameStyle.label: Int
    get() = when (this) {
        FrameStyle.PLAIN -> R.string.frame_plain
        FrameStyle.GRADIENT -> R.string.frame_gradient
        FrameStyle.SPIKES -> R.string.frame_spikes
        FrameStyle.BARS -> R.string.effect_bars
        FrameStyle.WAVE -> R.string.effect_wave
        FrameStyle.DOTS -> R.string.effect_dots
        FrameStyle.RINGS -> R.string.frame_rings
        FrameStyle.BARBED_WIRE -> R.string.frame_wire
        FrameStyle.CORNERS -> R.string.frame_corners
        FrameStyle.DIAMONDS -> R.string.effect_diamonds
        FrameStyle.NEON -> R.string.frame_neon
        FrameStyle.BEADS -> R.string.effect_beads
    }

/** The room that it needs around the cover. */
internal val FrameStyle.width: Dp
    get() = if (this == FrameStyle.PLAIN || this == FrameStyle.GRADIENT) 6.dp else 22.dp

/** Goes under a cover that leaves [width] free on each side and has corners of [corner]. */
internal fun DrawScope.drawCoverFrame(frame: CoverFrame, style: FrameStyle, width: Float, corner: Float) {
    frame.tick
    val colors = frame.colors
    val brush = if (colors.size == 1) SolidColor(colors.single()) else turningGradient(colors, frame.degrees)
    drawFrameStyle(style, frame.levels, brush, width, corner)
}

/** The same around something that is see-through, so nothing is drawn under it. */
internal fun DrawScope.drawHollowFrame(frame: CoverFrame, style: FrameStyle, width: Float, corner: Float) {
    val inside = Path().apply {
        addRoundRect(RoundRect(Rect(Offset.Zero, size).deflate(width), CornerRadius(corner)))
    }
    clipPath(inside, ClipOp.Difference) { drawCoverFrame(frame, style, width, corner) }
}

/** Around the center and closed with the first color, so that the turn has no seam. */
private fun turningGradient(colors: List<Color>, degrees: Float): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader =
        SweepGradientShader(size.center, colors + colors.first()).apply {
            setLocalMatrix(Matrix().apply { setRotate(degrees, size.width / 2, size.height / 2) })
        }
}

internal fun DrawScope.drawFrameStyle(style: FrameStyle, levels: FloatArray, brush: Brush, width: Float, corner: Float) {
    /** A frame around the cover, [thickness] wide. */
    fun ring(thickness: Float) = drawRoundRect(
        brush = brush,
        topLeft = Offset(width - thickness, width - thickness),
        size = Size(size.width - 2 * (width - thickness), size.height - 2 * (width - thickness)),
        cornerRadius = CornerRadius(corner + thickness)
    )
    if (style == FrameStyle.PLAIN || style == FrameStyle.GRADIENT) return ring(width)

    val base = width * 0.16f
    val reach = width - base
    val outline = FrameOutline(size.width - 2 * reach, size.height - 2 * reach, corner + base, Offset(reach, reach))
    when (style) {
        FrameStyle.SPIKES, FrameStyle.WAVE -> {
            // The cover hides what is inside
            val isWave = style == FrameStyle.WAVE
            val count = if (isWave) 48 else 112
            val points = List(if (isWave) count else count * 2) { index ->
                val place = index / (if (isWave) count else count * 2).toFloat()
                val height = if (!isWave && index % 2 == 0) 0f else reach * (0.1f + 0.9f * levelAt(levels, place))
                outline.at(place, height)
            }
            drawPath(if (isWave) smoothPath(points) else sharpPath(points), brush)
        }
        FrameStyle.BARS -> {
            ring(base)
            val count = 88
            val stroke = outline.length / count * 0.5f
            repeat(count) { index ->
                val place = (index + 0.5f) / count
                val height = (reach - stroke / 2) * (0.1f + 0.9f * levelAt(levels, place))
                drawLine(brush, outline.at(place, 0f), outline.at(place, height), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
        FrameStyle.DOTS -> {
            val rows = 3
            val step = width / rows
            val count = (outline.length / step).toInt()
            repeat(count) { index ->
                val place = (index + 0.5f) / count
                val lit = 1 + (levelAt(levels, place) * (rows - 0.5f)).toInt()
                repeat(rows) { row ->
                    drawCircle(
                        brush = brush,
                        radius = step * 0.3f,
                        center = outline.at(place, (row + 0.5f) * step - base),
                        alpha = if (row < lit) 1f else 0.18f
                    )
                }
            }
        }
        FrameStyle.RINGS -> {
            ring(base)
            // Each one further away, for higher sounds
            repeat(3) { index ->
                val bands = levels.size / 4
                val level = (index * bands until (index + 1) * bands).maxOf { levels[it] }
                val stroke = width * 0.09f
                val distance = base + (reach - stroke) * (index + 1) / 3f * (0.45f + 0.55f * level)
                val inset = width - distance
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(corner + distance),
                    alpha = 0.25f + 0.75f * level,
                    style = Stroke(stroke)
                )
            }
        }
        FrameStyle.BARBED_WIRE -> {
            val middle = reach * 0.45f
            val wire = width * 0.08f
            fun strand(shift: Double) = smoothPath(
                List(160) { index ->
                    outline.at(index / 160f, middle + width * 0.07f * sin(index * PI / 4 + shift).toFloat())
                }
            )
            // Two that are twisted together
            drawPath(strand(0.0), brush, style = Stroke(wire))
            drawPath(strand(PI), brush, style = Stroke(wire))
            val barbs = 28
            repeat(barbs) { index ->
                val place = (index + 0.5f) / barbs
                val half = reach * (0.16f + 0.38f * levelAt(levels, place))
                val lean = half * 0.6f / outline.length
                listOf(lean, -lean).forEach { side ->
                    drawLine(
                        brush,
                        outline.at((place - side + 1f) % 1f, (middle - half).coerceAtLeast(0f)),
                        outline.at((place + side + 1f) % 1f, middle + half),
                        strokeWidth = wire * 1.2f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        FrameStyle.CORNERS -> {
            ring(base * 0.6f)
            val bass = (levels[0] + levels[1]) / 2
            val stroke = width * 0.2f
            val inset = (reach - stroke) * (1f - bass) + stroke / 2
            val arm = min(size.width, size.height) * (0.16f + 0.2f * bass)
            for (left in listOf(0f, size.width - arm)) {
                for (top in listOf(0f, size.height - arm)) {
                    clipRect(left, top, left + arm, top + arm) {
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - 2 * inset, size.height - 2 * inset),
                            cornerRadius = CornerRadius(corner + width - inset),
                            style = Stroke(stroke)
                        )
                    }
                }
            }
        }
        FrameStyle.DIAMONDS -> {
            ring(base * 0.6f)
            val count = 52
            repeat(count) { index ->
                val place = (index + 0.5f) / count
                val half = reach * (0.14f + 0.34f * levelAt(levels, place))
                drawDiamond(brush, outline.at(place, reach / 2), min(half, outline.length / count * 0.48f), half)
            }
        }
        FrameStyle.NEON -> {
            val loud = levels.average().toFloat()
            val bass = (levels[0] + levels[1]) / 2
            // Each layer is wider and fainter
            repeat(5) { layer ->
                val glow = base + (reach - base) * (layer + 1) / 5f * (0.35f + 0.65f * bass)
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(width - glow, width - glow),
                    size = Size(size.width - 2 * (width - glow), size.height - 2 * (width - glow)),
                    cornerRadius = CornerRadius(corner + glow),
                    alpha = 0.12f + 0.16f * loud
                )
            }
            ring(base)
        }
        FrameStyle.BEADS -> {
            // As many as fit in three rows, and a whole number of times all the colors, so that there is no seam
            val gap = reach / 3
            val count = ((outline.length / gap).toInt() / Beads.Row.size).coerceAtLeast(1) * Beads.Row.size
            val shine = Color.White.copy(alpha = 0.7f)
            repeat(3) { row ->
                repeat(count) { index ->
                    val place = (index + row * 0.5f) / count % 1f
                    val at = outline.at(place, gap * (row + 0.5f))
                    val radius = gap * (0.3f + 0.2f * levelAt(levels, place))
                    drawCircle(Beads.Row[(index + row) % Beads.Row.size], radius, at)
                    drawCircle(shine, radius * 0.3f, at - Offset(radius, radius) * 0.3f)
                }
            }
        }
        FrameStyle.PLAIN, FrameStyle.GRADIENT -> Unit
    }
}

/** The bass is at the middle of the top and of the bottom, and the treble at both sides, so that the turn has no seam. */
internal fun levelAt(levels: FloatArray, place: Float): Float {
    val quarter = (place * 2) % 1f
    val band = (1f - abs(2 * quarter - 1f)) * (levels.size - 1)
    val low = band.toInt()
    val high = min(low + 1, levels.size - 1)
    return levels[low] + (levels[high] - levels[low]) * (band - low)
}

private fun sharpPath(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (point in points.drop(1)) lineTo(point.x, point.y)
    close()
}

/** Through the middle of each two points, bending at them. */
internal fun smoothPath(points: List<Offset>) = Path().apply {
    val start = (points.last() + points.first()) / 2f
    moveTo(start.x, start.y)
    points.forEachIndexed { index, point ->
        val end = (point + points[(index + 1) % points.size]) / 2f
        quadraticBezierTo(point.x, point.y, end.x, end.y)
    }
    close()
}

/** The edge of a rectangle with round corners, clockwise from the middle of the top. */
internal class FrameOutline(private val width: Float, private val height: Float, corner: Float, private val topLeft: Offset) {
    private val radius = min(corner, min(width, height) / 2)
    private val arc = (PI / 2 * radius).toFloat()
    private val across = width - 2 * radius
    private val down = height - 2 * radius
    val length = 2 * (across + down) + 4 * arc

    /** The point at [place], from 0 to 1, moved [outwards]. */
    fun at(place: Float, outwards: Float): Offset {
        var rest = place * length
        fun line(from: Offset, direction: Offset, normal: Offset) = topLeft + from + direction * rest + normal * outwards
        fun corner(center: Offset, startAngle: Double): Offset {
            val angle = startAngle + if (radius > 0f) rest / radius else 0f
            return topLeft + center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius + outwards)
        }
        val right = Offset(1f, 0f)
        val bottom = Offset(0f, 1f)
        if (rest <= across / 2) return line(Offset(width / 2, 0f), right, -bottom)
        rest -= across / 2
        if (rest <= arc) return corner(Offset(width - radius, radius), -PI / 2)
        rest -= arc
        if (rest <= down) return line(Offset(width, radius), bottom, right)
        rest -= down
        if (rest <= arc) return corner(Offset(width - radius, height - radius), 0.0)
        rest -= arc
        if (rest <= across) return line(Offset(width - radius, height), -right, bottom)
        rest -= across
        if (rest <= arc) return corner(Offset(radius, height - radius), PI / 2)
        rest -= arc
        if (rest <= down) return line(Offset(0f, height - radius), -bottom, -right)
        rest -= down
        if (rest <= arc) return corner(Offset(radius, radius), PI)
        rest -= arc
        return line(Offset(radius, 0f), right, -bottom)
    }
}

/**
 * Unless [style] is the plain one, the colors of the cover turn around it, faster with the bass, and move on with
 * each beat. While paused it comes to rest in the secondary color. Nothing moves unless it [isShown].
 */
@Composable
internal fun rememberCoverFrame(
    albumArtUri: String?,
    spectrum: AudioSpectrum,
    isPlaying: Boolean,
    style: FrameStyle,
    isShown: Boolean
): CoverFrame {
    val context = LocalContext.current.applicationContext
    val fallback = MaterialTheme.colorScheme.outline
    val colors by produceState(AlbumArtPaletteExtractor.lastColorsOf(albumArtUri), albumArtUri) {
        value = AlbumArtPaletteExtractor.extractAll(context, albumArtUri)
    }
    val still = colors.firstOrNull()?.visibleAsFrame(0.4f) ?: fallback
    val steps = remember(colors, still) { musicColors(colors).ifEmpty { listOf(still) } }
    val frame = remember { CoverFrame(still) }
    val followsMusic = isShown && style != FrameStyle.PLAIN

    if (followsMusic) {
        LifecycleStartEffect(spectrum) {
            spectrum.watch()
            onStopOrDispose { spectrum.unwatch() }
        }
    }
    LaunchedEffect(isPlaying && followsMusic, steps, still) {
        val heard = FloatArray(AudioSpectrum.BANDS)
        var last = withFrameNanos { it }
        if (!isPlaying || !followsMusic) {
            var frames = 0
            while (frames++ < 30 || frame.levels.any { it > 0f }) {
                withFrameNanos { now ->
                    follow(frame.levels, heard, ((now - last) / 1e9f).coerceAtMost(0.1f))
                    last = now
                    frame.colors = frame.colors.map { lerp(it, still, 0.15f) }
                    frame.tick = now
                }
            }
            frame.colors = listOf(still)
            return@LaunchedEffect
        }
        val beats = BeatDetector()
        var step = 0
        var target = frameColors(steps, step)
        // From the colors it had, whichever their number
        var shown = target.indices.map { frame.colors[it % frame.colors.size] }
        while (true) {
            withFrameNanos { now ->
                val seconds = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                if (!spectrum.read(heard)) heard.fill(0f)
                follow(frame.levels, heard, seconds)
                if (beats.update(heard, seconds)) target = frameColors(steps, ++step)
                shown = shown.mapIndexed { index, color -> lerp(color, target[index], min(1f, seconds * 6f)) }
                frame.colors = shown
                val bass = (heard[0] + heard[1]) / 2
                frame.degrees = (frame.degrees + seconds * (25f + 110f * bass)) % 360f
                frame.tick = now
            }
        }
    }
    return frame
}

/** The part of [steps] that goes around the cover at once. With each [step] a new one comes in and the others move. */
internal fun frameColors(steps: List<Color>, step: Int): List<Color> {
    // Two alone would be half and half
    val count = if (steps.size == 2) 4 else steps.size.coerceAtMost(4)
    return List(count) { steps[(step + it) % steps.size] }
}

/** Those of the cover that can be told apart. One with a single color changes between its tones. */
internal fun musicColors(colors: List<Color>): List<Color> {
    val distinct = mutableListOf<Color>()
    for (color in colors.map { it.visibleAsFrame(0.85f) }) {
        if (distinct.all { it.distanceTo(color) > 22.0 }) distinct += color
    }
    if (distinct.size != 1) return distinct.take(6)
    return listOf(distinct.single(), lerp(distinct.single(), Color.White, 0.45f), lerp(distinct.single(), Color.Black, 0.35f))
}

private fun Color.distanceTo(other: Color): Double {
    val a = DoubleArray(3)
    val b = DoubleArray(3)
    ColorUtils.colorToLAB(toArgb(), a)
    ColorUtils.colorToLAB(other.toArgb(), b)
    return ColorUtils.distanceEuclidean(a, b)
}

/** Same hue, but never so dark or so light that the frame blends into the background. */
private fun Color.visibleAsFrame(maxSaturation: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtMost(maxSaturation)
    hsl[2] = hsl[2].coerceIn(0.42f, 0.66f)
    return Color(ColorUtils.HSLToColor(hsl))
}
