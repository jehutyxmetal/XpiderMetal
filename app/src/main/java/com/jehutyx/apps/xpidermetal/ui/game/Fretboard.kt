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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameNote
import com.jehutyx.apps.xpidermetal.core.game.GameSession
import com.jehutyx.apps.xpidermetal.core.game.NoteState
import com.jehutyx.apps.xpidermetal.core.game.Touch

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
internal class NeckView(private val width: Float, private val height: Float, val lanes: Int) {
    val touchY = height * TOUCH_LINE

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
        private const val TOUCH_LINE = 0.84f
        private const val FAR_LINE = 0.04f

        fun laneAt(x: Float, width: Float, lanes: Int): Int = (x / width * lanes).toInt().coerceIn(0, lanes - 1)
    }
}

/** The neck with its notes. All that moves is read while drawing, so that nothing is composed again with each frame. */
@Composable
internal fun Fretboard(viewModel: GameViewModel, modifier: Modifier = Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        val game = viewModel.session ?: return@Canvas
        val level = viewModel.level
        val timeMs = viewModel.timeMs
        val view = NeckView(size.width, size.height, level.lanes)
        drawNeck(view, path, isFurious = game.isFurious)
        drawTargets(view, game, viewModel.flashes)
        // The farthest first, so that the near ones are over them
        val last = game.notes.indexOfLast { it.timeMs <= timeMs + level.approachMs }
        val from = game.notes.indexOfFirst { it.endMs >= timeMs - 400f }
        if (from < 0) return@Canvas
        for (index in last downTo from) {
            drawNote(view, path, game.notes[index], game.stateOf(index), timeMs, level.approachMs, game.isFurious)
        }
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

private fun DrawScope.drawTargets(view: NeckView, game: GameSession, flashes: Array<LaneFlash?>) {
    val now = System.nanoTime()
    val height = NOTE_HEIGHT.toPx()
    for (lane in 0 until view.lanes) {
        val width = view.laneWidth(1f) * NOTE_WIDTH
        val corner = Offset(view.x(lane + 0.5f, 1f) - width / 2, view.touchY - height / 2)
        val flash = flashes.getOrNull(lane)
        val light = if (flash == null) 0f else (1f - (now - flash.atNs) / FLASH_NS).coerceIn(0f, 1f)
        val isMistake = flash?.touch == Touch.MISS
        val color = LaneColors[lane]
        if (light > 0f && isMistake) drawCross(corner + Offset(width / 2, height / 2), height * 0.6f, light)
        if ((light > 0f && !isMistake) || game.isHeld(lane)) {
            val grown = height * (1f + light)
            drawRoundRect(
                color.copy(alpha = if (game.isHeld(lane)) 0.5f else 0.6f * light),
                Offset(corner.x - (grown - height) / 2, view.touchY - grown / 2),
                Size(width + grown - height, grown),
                CornerRadius(grown / 2)
            )
        }
        drawRoundRect(color, corner, Size(width, height), CornerRadius(height / 2), Stroke(2.dp.toPx()))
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
    view: NeckView, path: Path, note: GameNote, state: NoteState, timeMs: Float, approachMs: Float, isFurious: Boolean
) {
    val isLost = state == NoteState.MISSED || state == NoteState.LET_GO
    val color = if (isLost) Color(0xFF666666) else LaneColors[note.lane]
    if (note.isLong && state != NoteState.HIT) {
        val start = if (state == NoteState.HELD) 0f else (note.timeMs - timeMs) / approachMs
        val end = ((note.endMs - timeMs) / approachMs).coerceAtMost(1f)
        if (end > start) {
            path.trapezoid(view, note.lane + 0.36f, note.lane + 0.64f, view.scale(end), view.scale(start))
            drawPath(path, color.copy(alpha = if (state == NoteState.HELD) 0.9f else 0.4f))
        }
    }
    val ahead = (note.timeMs - timeMs) / approachMs
    if (state == NoteState.HIT || state == NoteState.HELD || ahead > 1f || ahead < NeckView.NEAREST) return
    val scale = view.scale(ahead)
    val width = view.laneWidth(scale) * NOTE_WIDTH
    val height = NOTE_HEIGHT.toPx() * scale
    // It comes out of the dark
    val alpha = ((1f - ahead) * 5f).coerceIn(0f, 1f)
    drawRoundRect(
        color.copy(alpha = alpha),
        Offset(view.x(note.lane + 0.5f, scale) - width / 2, view.y(scale) - height / 2),
        Size(width, height),
        CornerRadius(height / 2)
    )
    // White inside while the points are doubled
    if (isFurious && !isLost) {
        drawRoundRect(
            Color.White.copy(alpha = alpha),
            Offset(view.x(note.lane + 0.5f, scale) - width * 0.35f, view.y(scale) - height * 0.2f),
            Size(width * 0.7f, height * 0.4f),
            CornerRadius(height * 0.2f)
        )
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

private val NOTE_HEIGHT = 26.dp
private const val NOTE_WIDTH = 0.8f
private const val FLASH_NS = 220_000_000f
