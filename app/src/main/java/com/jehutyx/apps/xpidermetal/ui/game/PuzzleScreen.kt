package com.jehutyx.apps.xpidermetal.ui.game

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.game.SlidingPuzzle
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import com.jehutyx.apps.xpidermetal.ui.components.OneAlbumPickerSheet
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.NothingDarkScheme
import kotlinx.coroutines.delay

/** The cover of an album in pieces. Dark as the other game, and whatever plays goes on. */
@Composable
fun PuzzleScreen(viewModel: PuzzleViewModel, onExit: () -> Unit, onOpenRecords: () -> Unit) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    val phase = viewModel.phase
    val isPlaying = phase == PuzzlePhase.Playing
    HoldScreen(isPlaying)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.pause() }
    BackHandler { if (isPlaying) viewModel.pause() else onExit() }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            viewModel.tick()
            delay(TICK_MS)
        }
    }
    MaterialTheme(NothingDarkScheme) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
                if (isPlaying) {
                    Table(viewModel)
                } else {
                    PuzzlePanel(viewModel, phase, onExit, onOpenRecords, onPickAlbum = { isPicking = true })
                    IconButton(onClick = onExit, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }
            }
            if (isPicking) {
                val albums by viewModel.albums.collectAsStateWithLifecycle()
                OneAlbumPickerSheet(
                    albums = albums.orEmpty(),
                    onPick = {
                        isPicking = false
                        viewModel.pick(it)
                    },
                    onDismiss = { isPicking = false }
                )
            }
        }
    }
}

@Composable
private fun Table(viewModel: PuzzleViewModel) {
    val puzzle = viewModel.puzzle ?: return
    val cover = viewModel.cover ?: return
    val showsNumbers by viewModel.showsNumbers.collectAsStateWithLifecycle()
    val view = LocalView.current
    var isLooking by remember { mutableStateOf(false) }
    var isAsking by remember { mutableStateOf(false) }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(R.string.puzzle_auto)) },
            text = { Text(stringResource(R.string.puzzle_auto_ask)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        viewModel.solve()
                    }
                ) { Text(stringResource(R.string.puzzle_auto_do).uppercase()) }
            },
            dismissButton = { TextButton({ isAsking = false }) { Text(stringResource(R.string.cancel).uppercase()) } }
        )
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(DurationFormatter.formatMs(viewModel.timeMs), style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                Text(
                    pluralStringResource(R.plurals.puzzle_moves, puzzle.moves, puzzle.moves).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = viewModel::pause) { Icon(Icons.Default.Pause, contentDescription = stringResource(R.string.pause)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            PuzzleBoard(
                puzzle = puzzle,
                cover = cover,
                showsNumbers = showsNumbers,
                showsAll = isLooking,
                onMove = { if (viewModel.move(it)) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(CircleShape)
                    .background(if (isLooking) LocalXpiderTokens.current.signal else Color.Transparent)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            isLooking = true
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                isLooking = false
                            }
                        }
                    }
            ) {
                Text(stringResource(R.string.puzzle_look).uppercase(), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
            IconButton(onClick = { isAsking = true }, enabled = !viewModel.isSolving, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.AutoFixHigh, contentDescription = stringResource(R.string.puzzle_auto))
            }
            IconToggleButton(checked = showsNumbers, onCheckedChange = viewModel::setNumbers, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Outlined.Numbers,
                    contentDescription = stringResource(R.string.puzzle_numbers),
                    tint = if (showsNumbers) LocalXpiderTokens.current.signal else LocalContentColor.current
                )
            }
            IconButton(onClick = { viewModel.undo() }, enabled = puzzle.undoable.isNotEmpty() && !viewModel.isSolving, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = stringResource(R.string.puzzle_undo))
            }
        }
    }
}

@Composable
private fun PuzzlePanel(
    viewModel: PuzzleViewModel, phase: PuzzlePhase, onExit: () -> Unit, onOpenRecords: () -> Unit, onPickAlbum: () -> Unit
) {
    val best by viewModel.best.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 64.dp)
        ) {
            if (phase == PuzzlePhase.Loading) {
                CircularProgressIndicator()
                return@Column
            }
            if (phase == PuzzlePhase.NoCovers) {
                Message(R.string.puzzle_no_covers)
                Choice(stringResource(R.string.puzzle_pick_album), isMain = true, onClick = onPickAlbum)
                return@Column
            }
            viewModel.cover?.let {
                val side = if (phase is PuzzlePhase.Solved) 320.dp else 200.dp
                Image(it, contentDescription = null, modifier = Modifier.size(side).clip(RoundedCornerShape(8.dp)))
            }
            val album = viewModel.album
            Text(album?.name.orEmpty(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(album?.artist.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when (phase) {
                PuzzlePhase.Choosing -> {
                    viewModel.saved?.let { saved ->
                        Choice(
                            stringResource(R.string.puzzle_go_on, saved.puzzle.size, DurationFormatter.formatMs(saved.timeMs)),
                            isMain = true, onClick = viewModel::goOn
                        )
                    }
                    Label(R.string.game_choose_level)
                    SlidingPuzzle.SIZES.forEach { size ->
                        SizeChoice(size, best[size]) { viewModel.start(size) }
                    }
                    PickAlbum(viewModel, onPickAlbum)
                    TextButton(onOpenRecords) { Text(stringResource(R.string.records_title).uppercase()) }
                }
                PuzzlePhase.NoCover -> {
                    Message(R.string.puzzle_no_cover)
                    PickAlbum(viewModel, onPickAlbum)
                }
                PuzzlePhase.Paused -> {
                    Label(R.string.game_paused)
                    Choice(stringResource(R.string.game_resume), isMain = true, onClick = viewModel::resume)
                    Choice(stringResource(R.string.game_restart), onClick = viewModel::restart)
                    Choice(stringResource(R.string.puzzle_other), onClick = viewModel::chooseAgain)
                    Choice(stringResource(R.string.game_exit), onClick = onExit)
                    Text(
                        stringResource(R.string.puzzle_is_saved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                is PuzzlePhase.Solved -> Solved(viewModel, phase, onExit)
                PuzzlePhase.Loading, PuzzlePhase.NoCovers, PuzzlePhase.Playing -> Unit
            }
        }
    }
}

@Composable
private fun PickAlbum(viewModel: PuzzleViewModel, onPickAlbum: () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    TextButton(viewModel::pickAny) { Text(stringResource(R.string.puzzle_any).uppercase()) }
    TextButton(onPickAlbum) { Text(stringResource(R.string.puzzle_pick_album).uppercase()) }
}

@Composable
private fun SizeChoice(size: Int, best: PuzzleRecordEntity?, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${stringResource(puzzleLabel(size))} · $size×$size".uppercase())
            if (best != null) Text(best.summary(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

@Composable
private fun Solved(viewModel: PuzzleViewModel, phase: PuzzlePhase.Solved, onExit: () -> Unit) {
    val before = phase.before
    val puzzle = viewModel.puzzle ?: return
    val view = LocalView.current
    LaunchedEffect(Unit) { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    Label(if (phase.isHelped) R.string.puzzle_solved_by_app else R.string.puzzle_solved)
    Figure(R.string.puzzle_time, DurationFormatter.formatMs(viewModel.timeMs))
    Figure(R.string.puzzle_moves_title, puzzle.moves.toString())
    if (before != null) {
        if (viewModel.timeMs < before.timeMs || puzzle.moves < before.moves) NewRecord()
        Figure(R.string.puzzle_best_before, before.summary())
    }
    Spacer(Modifier.height(4.dp))
    Choice(stringResource(R.string.puzzle_play_album), isMain = true) {
        viewModel.playAlbum()
        onExit()
    }
    Choice(stringResource(R.string.game_again), onClick = viewModel::restart)
    Choice(stringResource(R.string.puzzle_any), onClick = viewModel::pickAny)
    Choice(stringResource(R.string.game_exit), onClick = onExit)
}

internal fun puzzleLabel(size: Int): Int = when (size) {
    3 -> R.string.game_easy
    4 -> R.string.game_normal
    else -> R.string.game_hard
}

@Composable
internal fun PuzzleRecordEntity.summary(): String =
    "${DurationFormatter.formatMs(timeMs)} · ${pluralStringResource(R.plurals.puzzle_moves, moves, moves)}"

private const val TICK_MS = 200L
