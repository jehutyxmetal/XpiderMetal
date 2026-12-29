package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameNote
import com.jehutyx.apps.xpidermetal.core.game.GameOptions
import com.jehutyx.apps.xpidermetal.core.game.NoteState
import com.jehutyx.apps.xpidermetal.core.game.TapShape
import com.jehutyx.apps.xpidermetal.core.game.TapSize
import com.jehutyx.apps.xpidermetal.core.game.Touch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** How long a note is seen before it has to be touched. */
internal val GameLevel.approachMs: Float
    get() = when (this) {
        GameLevel.EASY -> 2_000f
        GameLevel.NORMAL -> 1_700f
        GameLevel.HARD -> 1_400f
    }

/** One for each lane, from the left. */
internal val LaneColors = listOf(
    Color(0xFF35C759), Color(0xFFFF3B30), Color(0xFFFFD60A), Color(0xFF2F8CFF), Color(0xFFFF8C1A)
)

/** Where things are on a neck that goes away from the player. */
internal class NeckView(
    private val width: Float,
    private val height: Float,
    val lanes: Int,
    /** What has to fit under the line, for big buttons. */
    below: Float = 0f
) {
    val touchY = minOf(height * TOUCH_LINE, height - below)

    /** 1 where the notes are touched, and smaller the farther they are. [ahead] is 0 there and 1 at the far end. */
    fun scale(ahead: Float): Float = 1f / (1f + DEPTH * ahead.coerceIn(NEAREST, 1f))

    fun y(scale: Float): Float = touchY - (touchY - height * FAR_LINE) * (1f - scale) / (1f - 1f / (1f + DEPTH))

    /** [lane] can be between two of them: 0.5 is the middle of the first one. */
    fun x(lane: Float, scale: Float): Float = width / 2f + (lane / lanes - 0.5f) * width * scale

    fun laneWidth(scale: Float): Float = width / lanes * scale

    companion object {
        const val DEPTH = 3f

        /** They are seen for a little while after the line. */
        const val NEAREST = -0.12f
        private const val TOUCH_LINE = 0.95f

        /** Over it there is room for the combo, which would hide the notes that come. */
        private const val FAR_LINE = 0.15f

        fun laneAt(x: Float, width: Float, lanes: Int): Int = (x / width * lanes).toInt().coerceIn(0, lanes - 1)
    }
}

/** The neck with its notes. All that moves is read while drawing, so that nothing is composed again with each frame. */
@Composable
internal fun Fretboard(viewModel: GameViewModel, options: GameOptions, modifier: Modifier = Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        val game = viewModel.session ?: return@Canvas
        val level = viewModel.level
        val timeMs = viewModel.timeMs
        val look = TapLook(this, size.width / level.lanes, options.shape, options.size)
        val view = NeckView(size.width, size.height, level.lanes, below = look.below)
        drawNeck(view, path, isFurious = game.isFurious)
        drawFrets(view, timeMs, level.approachMs)
        drawTargets(view, look, path, viewModel.flashes, game::isHeld)
        // The farthest first, so that the near ones are over them
        val last = game.notes.indexOfLast { it.timeMs <= timeMs + level.approachMs }
        val from = game.notes.indexOfFirst { it.endMs >= timeMs - 400f }
        if (from >= 0) {
            for (index in last downTo from) {
                val note = game.notes[index]
                drawNote(view, look, path, note, game.stateOf(index), timeMs, level.approachMs, game.isFurious)
            }
        }
        drawBursts(view, look, path, viewModel.bursts)
        if (viewModel.phase == GamePhase.Countdown) warmUp(view, look, path)
    }
}

/**
 * The first time that something is drawn takes long, and the notes would stop with the first one that is touched. So all of
 * it is drawn before, in a single point where nobody sees it.
 */
private fun DrawScope.warmUp(view: NeckView, look: TapLook, path: Path) = clipRect(0f, 0f, 1f, 1f) {
    val now = System.nanoTime()
    val burst = NoteBurst(0, now - now % NoteBurst.LASTS_NS.toLong(), NoteBurst.FURIOUS)
    translate(-view.x(0.5f, 1f), -view.touchY) {
        drawBursts(view, look, path, listOf(burst))
        drawHeld(look, path, LaneColors[0], Offset(view.x(0.5f, 1f), view.touchY), now)
        val held = GameNote(0, 0, 1_000)
        drawNote(view, look, path, held, NoteState.HELD, 0f, 1_000f, isFurious = true)
    }
}

private fun DrawScope.drawNeck(view: NeckView, path: Path, isFurious: Boolean) {
    val near = view.scale(NeckView.NEAREST)
    val far = view.scale(1f)
    val lanes = view.lanes.toFloat()
    path.trapezoid(view, 0f, lanes, far, near)
    drawPath(path, Color.Black.copy(alpha = 0.55f))
    val fading = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = if (isFurious) 1f else 0.45f)), view.y(far), view.touchY
    )
    for (edge in 0..view.lanes) {
        val isBorder = edge == 0 || edge == view.lanes
        drawLine(
            fading,
            Offset(view.x(edge.toFloat(), far), view.y(far)),
            Offset(view.x(edge.toFloat(), near), view.y(near)),
            strokeWidth = (if (!isBorder) 1.dp else if (isFurious) 5.dp else 2.dp).toPx(),
            alpha = if (isBorder) 1f else 0.5f
        )
    }
}

/** The frets of the neck, which come with the notes. Thin and gray, not to be taken for one of them. */
private fun DrawScope.drawFrets(view: NeckView, timeMs: Float, approachMs: Float) {
    val every = approachMs / FRETS
    var fret = ceil((timeMs + NeckView.NEAREST * approachMs) / every) * every
    while (fret < timeMs + approachMs) {
        val ahead = (fret - timeMs) / approachMs
        val scale = view.scale(ahead)
        val y = view.y(scale)
        fret += every
        // The fury is down there
        if (y > size.height) continue
        val left = view.x(0f, scale)
        val right = view.x(view.lanes.toFloat(), scale)
        // It comes out of the dark, as the notes do
        val light = ((1f - ahead) * 4f).coerceIn(0f, 1f)
        val width = 3.dp.toPx() * scale
        // Metal over the wood: its shadow, its body and the light on it
        drawLine(Color.Black, Offset(left, y + width), Offset(right, y + width), strokeWidth = width, alpha = 0.6f * light)
        drawLine(FretMetal, Offset(left, y), Offset(right, y), strokeWidth = width, alpha = 0.6f * light)
        drawLine(Color.White, Offset(left, y - width * 0.3f), Offset(right, y - width * 0.3f), strokeWidth = width * 0.3f, alpha = 0.5f * light)
    }
}

/** How big the buttons and the notes are where they are touched. */
internal class TapLook(density: Density, laneWidth: Float, val shape: TapShape, size: TapSize) {
    private val height = with(density) { size.heightDp.dp.toPx() }
    private val side = minOf(laneWidth * 0.94f, height * 1.25f)
    val button: Size = if (shape == TapShape.BAR) Size(laneWidth * 0.9f, height) else Size(side, side)

    /** Under the line. A finger that touches a little too low is still in its lane, and doesn't start the fury. */
    val below: Float = button.height / 2 + with(density) { 36.dp.toPx() }

    /** Flatter, to tell when it is over its button. */
    val note: Size = if (shape == TapShape.BAR) Size(laneWidth * 0.8f, height * 0.35f + with(density) { 15.dp.toPx() }) else Size(side * 0.88f, side * 0.7f)
}

private fun DrawScope.drawShape(path: Path, shape: TapShape, color: Color, center: Offset, size: Size, style: DrawStyle = Fill) {
    val corner = Offset(center.x - size.width / 2, center.y - size.height / 2)
    when (shape) {
        TapShape.BAR -> drawRoundRect(color, corner, size, CornerRadius(minOf(size.height / 2, size.width / 4)), style)
        TapShape.ROUND -> drawOval(color, corner, size, style = style)
        TapShape.SQUARE -> drawRoundRect(color, corner, size, CornerRadius(size.width * 0.12f), style)
        TapShape.DIAMOND -> {
            path.reset()
            path.moveTo(center.x, corner.y)
            path.lineTo(corner.x + size.width, center.y)
            path.lineTo(center.x, corner.y + size.height)
            path.lineTo(corner.x, center.y)
            path.close()
            drawPath(path, color, style = style)
        }
    }
}

internal fun DrawScope.drawTargets(view: NeckView, look: TapLook, path: Path, flashes: Array<LaneFlash?>, isHeld: (Int) -> Boolean) {
    val now = System.nanoTime()
    for (lane in 0 until view.lanes) {
        val center = Offset(view.x(lane + 0.5f, 1f), view.touchY)
        val flash = flashes.getOrNull(lane)
        val light = if (flash == null) 0f else (1f - (now - flash.atNs) / FLASH_NS).coerceIn(0f, 1f)
        val isMistake = flash?.touch == Touch.MISS
        val color = LaneColors[lane]
        drawShape(path, look.shape, color.copy(alpha = 0.14f), center, look.button)
        if (isHeld(lane)) drawHeld(look, path, color, center, now)
        if (light > 0f && isMistake) drawCross(center, look.button.minDimension * 0.35f, light)
        if ((light > 0f && !isMistake) || isHeld(lane)) {
            drawShape(path, look.shape, color.copy(alpha = if (isHeld(lane)) 0.85f else 0.6f * light), center, look.button * (1f + 0.25f * light))
        }
        drawShape(path, look.shape, if (isHeld(lane)) lerp(color, Color.White, 0.7f) else color, center, look.button, Stroke(3.dp.toPx()))
    }
}

/** A finger that holds a note: the button stays lit, and waves with its shape go out of it. */
private fun DrawScope.drawHeld(look: TapLook, path: Path, color: Color, center: Offset, now: Long) {
    val radius = look.button.maxDimension * 1.05f
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0f)), center, radius), radius, center)
    for (wave in 0 until HELD_WAVES) {
        val gone = (now % HELD_WAVE_NS / HELD_WAVE_NS.toFloat() + wave / HELD_WAVES.toFloat()) % 1f
        drawShape(
            path, look.shape, lerp(color, Color.White, 0.4f).copy(alpha = (1f - gone) * 0.9f), center,
            look.button * (1f + 0.75f * gone), Stroke((1f + 4f * (1f - gone)).dp.toPx())
        )
    }
}

/** A note explodes: its light goes up the lane, a wave with its shape opens, and it leaves shards, sparks and embers. */
internal fun DrawScope.drawBursts(view: NeckView, look: TapLook, path: Path, bursts: Collection<NoteBurst>) {
    val now = System.nanoTime()
    // The light goes under all the pieces
    for (burst in bursts) if (now - burst.atNs in 0..NoteBurst.LASTS_NS.toLong()) drawBlast(view, look, path, burst, (now - burst.atNs) / 1e9f)
    for (burst in bursts) if (now - burst.atNs in 0..NoteBurst.LASTS_NS.toLong()) drawPieces(view, look, path, burst, (now - burst.atNs) / 1e9f)
}

/** 1 at the beginning, and 0 from [lasts] on. */
private fun fading(seconds: Float, lasts: Float): Float = (1f - seconds / lasts).coerceIn(0f, 1f)

private fun DrawScope.drawBlast(view: NeckView, look: TapLook, path: Path, burst: NoteBurst, seconds: Float) {
    val color = LaneColors[burst.lane]
    val center = Offset(view.x(burst.lane + 0.5f, 1f), view.touchY)
    val light = fading(seconds, 0.32f)
    if (light > 0f) {
        path.trapezoid(view, burst.lane.toFloat(), burst.lane + 1f, view.scale(0.45f), 1f)
        drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = 0f), color.copy(alpha = 0.5f * light * burst.power.coerceAtMost(1f))), view.y(view.scale(0.45f)), view.touchY))
        val radius = look.button.maxDimension * (0.7f + 0.5f * burst.power) * (1.15f - 0.4f * light)
        drawCircle(
            Brush.radialGradient(0f to Color.White.copy(alpha = 0.85f * light), 0.35f to color.copy(alpha = 0.7f * light), 1f to color.copy(alpha = 0f), center = center, radius = radius),
            radius, center
        )
    }
    // The note itself, white hot for an instant
    val hot = fading(seconds, 0.12f)
    if (hot > 0f) drawShape(path, look.shape, Color.White.copy(alpha = hot), center, look.note * (1.3f - 0.3f * hot))
    for (wave in 0 until if (burst.power >= NoteBurst.PERFECT) 2 else 1) {
        val since = seconds - wave * 0.08f
        val left = fading(since, 0.45f)
        if (since < 0f || left == 0f) continue
        // Fast at first
        val open = 1f - left * left
        drawShape(
            path, look.shape, lerp(color, Color.White, if (wave == 0) 0.35f else 0f).copy(alpha = left), center,
            look.button * (1f + (0.55f + 0.45f * burst.power) * open), Stroke((1f + 6f * left * burst.power).dp.toPx())
        )
    }
}

private fun DrawScope.drawPieces(view: NeckView, look: TapLook, path: Path, burst: NoteBurst, seconds: Float) {
    val color = LaneColors[burst.lane]
    val center = Offset(view.x(burst.lane + 0.5f, 1f), view.touchY)
    val lasts = NoteBurst.LASTS_NS / 1e9f
    val unit = 1.dp.toPx()
    // The air stops them
    fun gone(time: Float, drag: Float) = (1f - exp(-drag * time)) / drag

    for (piece in 0 until (NoteBurst.SHARDS * burst.power).toInt().coerceAtMost(NoteBurst.SHARDS)) {
        val x = burst.chance(piece, 0)
        val y = burst.chance(piece, 1)
        val life = lasts * (0.72f + 0.28f * burst.chance(piece, 2))
        val left = fading(seconds, life)
        if (left == 0f) continue
        val way = gone(seconds, 3.2f)
        val place = center + Offset(
            x * look.note.width / 2 + (x * 330f + burst.chance(piece, 2) * 110f) * unit * way * burst.power,
            y * look.note.height / 2 + ((y * 170f - 330f) * way * burst.power + 520f * seconds * seconds) * unit
        )
        val size = (13f + 6f * burst.chance(piece, 3)) * unit * (0.45f + 0.55f * left)
        val turn = burst.chance(piece, 4) * (PI.toFloat() + 14f * seconds)
        path.reset()
        for (corner in 0 until 3) {
            val angle = turn + corner * 2.1f + burst.chance(piece, 5) * 0.5f * corner
            val reach = if (corner == 0) size * 1.25f else size * 0.75f
            val at = place + Offset(cos(angle) * reach, sin(angle) * reach)
            if (corner == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
        path.close()
        // They cool down
        drawPath(path, lerp(color, Color.White, 0.15f + fading(seconds, 0.45f) * 0.75f), alpha = (left * 2.2f).coerceAtMost(1f))
        // A bright edge, to be seen over any color
        drawPath(path, Color.White, alpha = left * 0.55f, style = Stroke(unit))
    }

    val spark = if (burst.power > NoteBurst.PERFECT) FuriousSpark else lerp(color, Color.White, 0.55f)
    for (piece in NoteBurst.SHARDS until NoteBurst.SHARDS + (NoteBurst.SPARKS * burst.power).toInt().coerceAtMost(NoteBurst.SPARKS)) {
        val left = fading(seconds, 0.42f + 0.12f * burst.chance(piece, 0))
        if (left == 0f) continue
        // All around, but mostly up
        val angle = -PI.toFloat() / 2 + burst.chance(piece, 1) * abs(burst.chance(piece, 1)).coerceAtLeast(0.35f) * PI.toFloat()
        val speed = (620f + 260f * burst.chance(piece, 2)) * unit * burst.power
        fun at(time: Float) = center + Offset(cos(angle), sin(angle)) * (look.button.minDimension * 0.3f + speed * gone(time, 4.5f)) + Offset(0f, 220f * unit * time * time)
        drawLine(spark, at((seconds - 0.055f).coerceAtLeast(0f)), at(seconds), strokeWidth = (1.2f + 2.2f * left) * unit, cap = StrokeCap.Round, alpha = left)
    }

    for (piece in NoteBurst.SHARDS + NoteBurst.SPARKS until NoteBurst.SHARDS + NoteBurst.SPARKS + NoteBurst.EMBERS) {
        val left = fading(seconds, lasts * (0.85f + 0.15f * burst.chance(piece, 0)))
        if (left == 0f || seconds < 0.05f) continue
        val sway = sin(seconds * 9f + burst.chance(piece, 1) * 3f) * 5f
        val place = center + Offset(
            burst.chance(piece, 2) * look.button.width * (0.45f + 0.35f * seconds) + sway * unit,
            burst.chance(piece, 3) * look.button.height * 0.35f - (110f + 70f * burst.chance(piece, 4)) * unit * seconds * burst.power
        )
        val radius = (2.4f + 1.1f * burst.chance(piece, 5)) * unit * (0.4f + 0.6f * left)
        drawCircle(color, radius * 2.4f, place, alpha = 0.22f * left)
        drawCircle(lerp(color, Color.White, 0.6f * left), radius, place, alpha = left)
    }
}

/** A mistake has its own shape: a color would be that of some lane. */
private fun DrawScope.drawCross(center: Offset, reach: Float, light: Float) {
    for (side in intArrayOf(-1, 1)) {
        drawLine(
            Color.White, center - Offset(reach, side * reach), center + Offset(reach, side * reach),
            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round, alpha = light
        )
    }
}

private fun DrawScope.drawNote(
    view: NeckView, look: TapLook, path: Path, note: GameNote, state: NoteState, timeMs: Float, approachMs: Float, isFurious: Boolean
) {
    val isLost = state == NoteState.MISSED || state == NoteState.LET_GO
    val color = if (isLost) Color(0xFF666666) else LaneColors[note.lane]
    if (note.isLong && state != NoteState.HIT) {
        val start = if (state == NoteState.HELD) 0f else (note.timeMs - timeMs) / approachMs
        val end = ((note.endMs - timeMs) / approachMs).coerceAtMost(1f)
        if (end > start) {
            path.trapezoid(view, note.lane + 0.36f, note.lane + 0.64f, view.scale(end), view.scale(start))
            if (state == NoteState.HELD) {
                // It melts into its button
                val last = view.touchY - look.button.height * 0.2f
                drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0f)), last - look.button.height * 1.4f, last))
            } else drawPath(path, color.copy(alpha = 0.4f))
        }
    }
    val ahead = (note.timeMs - timeMs) / approachMs
    if (state == NoteState.HIT || state == NoteState.HELD || ahead > 1f || ahead < NeckView.NEAREST) return
    val scale = view.scale(ahead)
    val center = Offset(view.x(note.lane + 0.5f, scale), view.y(scale))
    val size = look.note * scale
    // It comes out of the dark
    val alpha = ((1f - ahead) * 5f).coerceIn(0f, 1f)
    drawShape(path, look.shape, color.copy(alpha = alpha), center, size)
    // White inside while the points are doubled
    if (isFurious && !isLost) {
        drawShape(path, look.shape, Color.White.copy(alpha = alpha), center, Size(size.width * 0.6f, size.height * 0.4f))
    }
}

private fun Path.trapezoid(view: NeckView, left: Float, right: Float, far: Float, near: Float) {
    reset()
    moveTo(view.x(left, far), view.y(far))
    lineTo(view.x(right, far), view.y(far))
    lineTo(view.x(right, near), view.y(near))
    lineTo(view.x(left, near), view.y(near))
    close()
}

private val FuriousSpark = Color(0xFFFFD60A)
private const val FLASH_NS = 220_000_000f
private val FretMetal = Color(0xFF9A9AA2)

/** How many are seen at once. */
private const val FRETS = 6
private const val HELD_WAVES = 3
private const val HELD_WAVE_NS = 900_000_000L
