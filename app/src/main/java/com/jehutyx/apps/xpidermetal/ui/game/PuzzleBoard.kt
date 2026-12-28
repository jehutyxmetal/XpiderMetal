package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.game.SlidingPuzzle
import kotlin.math.abs
import kotlin.math.roundToInt

/** The pieces that follow the finger, and how far they are from their place, in pieces. */
private data class Drag(val pieces: Set<Int>, val by: Offset)

/**
 * @param showsAll whether the whole cover is seen, without cuts
 * @param onMove a piece was touched or dragged; it can be one that doesn't move. Null if it is only to look at
 */
@Composable
internal fun PuzzleBoard(
    puzzle: SlidingPuzzle, cover: ImageBitmap, showsNumbers: Boolean, showsAll: Boolean, onMove: ((Int) -> Unit)?, modifier: Modifier = Modifier
) {
    val now by rememberUpdatedState(puzzle)
    val move by rememberUpdatedState(onMove)
    var drag by remember { mutableStateOf<Drag?>(null) }
    val size = puzzle.size
    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141414))
            .pointerInput(size, onMove != null) {
                if (onMove == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val cell = this.size.width / size.toFloat()
                    val place = placeAt(down.position, cell, size)
                    val start = now
                    val (right, bottom) = start.directionOf(place)
                    val canMove = start.canMove(place)
                    val pieces = if (canMove) between(start, place) else emptySet()
                    var far = 0f
                    var isDragging = false
                    var isUp = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                            if (!change.pressed) {
                                isUp = !change.isConsumed
                                break
                            }
                            val step = change.positionChange()
                            // Only towards the gap
                            far += step.x * right + step.y * bottom
                            if (abs(far) > viewConfiguration.touchSlop) isDragging = true
                            if (isDragging && canMove) {
                                change.consume()
                                val part = (far / cell).coerceIn(0f, 1f)
                                drag = Drag(pieces, Offset(right * part, bottom * part))
                            }
                        }
                        // A touch moves it too
                        if (isUp && now === start && (!isDragging || far > cell * ENOUGH)) move?.invoke(place)
                    } finally {
                        drag = null
                    }
                }
            }
    ) {
        val cellPx = constraints.maxWidth / size.toFloat()
        val cellDp = with(LocalDensity.current) { cellPx.toDp() }
        puzzle.cells.forEachIndexed { place, piece ->
            if (piece == puzzle.gap) return@forEachIndexed
            key(size, piece) {
                val held = drag?.takeIf { piece in it.pieces }?.by
                val target = Offset((place % size).toFloat(), (place / size).toFloat()) + (held ?: Offset.Zero)
                val at by animateOffsetAsState(target, if (held != null) snap() else tween(MOVE_MS), label = "piece")
                val name = stringResource(R.string.puzzle_piece, piece + 1)
                Box(
                    Modifier
                        .offset { IntOffset((at.x * cellPx).roundToInt(), (at.y * cellPx).roundToInt()) }
                        .size(cellDp)
                        .clearAndSetSemantics {
                            contentDescription = name
                            onClick {
                                move?.invoke(place)
                                true
                            }
                        }
                ) {
                    Piece(cover, piece, size)
                    if (showsNumbers) {
                        Text(
                            text = "${piece + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(5.dp)
                                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp)
                        )
                    }
                }
            }
        }
        val whole by animateFloatAsState(if (showsAll) 1f else 0f, tween(WHOLE_MS), label = "whole")
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = whole }) {
            if (whole > 0f) drawImage(cover, dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        }
    }
}

@Composable
private fun Piece(cover: ImageBitmap, piece: Int, size: Int) = Canvas(Modifier.fillMaxSize().padding(1.dp).clip(RoundedCornerShape(3.dp))) {
    val side = cover.width / size
    drawImage(
        image = cover,
        srcOffset = IntOffset(piece % size * side, piece / size * side),
        srcSize = IntSize(side, side),
        dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()),
        filterQuality = FilterQuality.Medium
    )
}

private fun placeAt(position: Offset, cell: Float, size: Int): Int {
    val column = (position.x / cell).toInt().coerceIn(0, size - 1)
    val row = (position.y / cell).toInt().coerceIn(0, size - 1)
    return row * size + column
}

/** The piece at [place] and those that it pushes. */
private fun between(puzzle: SlidingPuzzle, place: Int): Set<Int> {
    val (right, bottom) = puzzle.directionOf(place)
    return generateSequence(place) { it + right + bottom * puzzle.size }.takeWhile { it != puzzle.gapPlace }.mapTo(HashSet()) { puzzle.cells[it] }
}

private const val MOVE_MS = 110
private const val WHOLE_MS = 180

/** How much of a piece it has to be dragged to stay there. */
private const val ENOUGH = 0.35f
