package com.jehutyx.apps.xpidermetal.ui.game

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameOptions
import com.jehutyx.apps.xpidermetal.core.game.TapArea
import com.jehutyx.apps.xpidermetal.core.game.TapCalibration
import com.jehutyx.apps.xpidermetal.core.game.Touch
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.core.util.withThousands
import com.jehutyx.apps.xpidermetal.ui.components.OneSongPickerSheet
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.NothingDarkScheme
import kotlin.math.abs
import kotlin.math.roundToInt

@get:StringRes
internal val GameLevel.label: Int
    get() = when (this) {
        GameLevel.EASY -> R.string.game_easy
        GameLevel.NORMAL -> R.string.game_normal
        GameLevel.HARD -> R.string.game_hard
    }

/**
 * Plays a song as notes to touch. It is always dark, whatever the theme. It begins with the last songs, unless it was
 * opened for one.
 *
 * @param onDownload for a song that is only in the server
 */
@Composable
fun GameScreen(viewModel: GameViewModel, onExit: () -> Unit, onDownload: (Track) -> Unit, onOpenRecords: () -> Unit) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    var isChangingButtons by rememberSaveable { mutableStateOf(false) }
    val options by viewModel.options.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val phase = viewModel.phase
    val isRunning = phase == GamePhase.Playing || phase == GamePhase.Countdown
    val isCalibrating = phase == GamePhase.Calibrating
    HoldScreen(isRunning || isCalibrating)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.pause()
        viewModel.closeCalibration()
    }
    BackHandler {
        when {
            isRunning -> viewModel.pause()
            isCalibrating -> viewModel.closeCalibration()
            phase == GamePhase.Booed -> viewModel.endBoo()
            phase == GamePhase.Paused -> viewModel.quit(onExit)
            !viewModel.goBack() -> onExit()
        }
    }
    LaunchedEffect(isRunning, isCalibrating) { while (isRunning || isCalibrating) withFrameNanos { viewModel.onFrame() } }

    MaterialTheme(NothingDarkScheme) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = viewModel.track?.albumArtUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.22f,
                    modifier = Modifier.fillMaxSize()
                )
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    if (viewModel.session != null && phase !is GamePhase.Finished && !isCalibrating) Stage(viewModel, options, isRunning)
                    if (phase == GamePhase.Countdown) {
                        Text(viewModel.countdown.toString(), fontSize = 96.sp, lineHeight = 100.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
                    }
                    when {
                        isRunning -> Unit
                        phase == GamePhase.Booed -> Boo(viewModel::endBoo)
                        viewModel.track == null && !isCalibrating -> GameHome(recent, viewModel::pick, onPickOther = { isPicking = true }, onOpenRecords = onOpenRecords, onExit = onExit)
                        else -> Panel(viewModel, phase, onExit, onDownload, onOpenRecords = onOpenRecords, onChangeButtons = { isChangingButtons = true })
                    }
                }
                if (phase is GamePhase.Finished) FinishParty(viewModel.finishedAtNs, Modifier.fillMaxSize())
            }
            if (isPicking) {
                val songs by viewModel.songs.collectAsStateWithLifecycle()
                OneSongPickerSheet(
                    tracks = songs,
                    onPick = {
                        isPicking = false
                        viewModel.pick(it)
                    },
                    onDismiss = { isPicking = false }
                )
            }
            if (isChangingButtons) GameOptionsSheet(options, viewModel::change) { isChangingButtons = false }
        }
    }
}

/** Upright, lit, and with light icons over the dark. */
@Composable
internal fun HoldScreen(isRunning: Boolean) {
    val view = LocalView.current
    val activity = view.context as? Activity
    DisposableEffect(isRunning) {
        view.keepScreenOn = isRunning
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val orientation = activity.requestedOrientation
        val bars = WindowCompat.getInsetsController(activity.window, view)
        val hasDarkIcons = bars.isAppearanceLightStatusBars to bars.isAppearanceLightNavigationBars
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            activity.requestedOrientation = orientation
            bars.isAppearanceLightStatusBars = hasDarkIcons.first
            bars.isAppearanceLightNavigationBars = hasDarkIcons.second
        }
    }
}

@Composable
private fun Stage(viewModel: GameViewModel, options: GameOptions, isRunning: Boolean) {
    val signal = LocalXpiderTokens.current.signal
    val view = LocalView.current
    val lanes = viewModel.level.lanes
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val numbers = viewModel.numbers
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            viewModel.track?.albumArtUri?.let { TrackArtwork(it, 48.dp, 8.dp, Modifier.padding(end = 12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(numbers.score.withThousands(), style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                Text(
                    text = stringResource(R.string.game_combo, numbers.combo, numbers.multiplier).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (numbers.isFurious) signal else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            IconButton(onClick = viewModel::pause, enabled = isRunning) {
                Icon(Icons.Default.Pause, contentDescription = stringResource(R.string.pause))
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Fretboard(viewModel, options, Modifier.fillMaxSize().pointerInput(lanes, options) { followFingers(lanes, options, view, viewModel) })
            // It has nothing to touch, so the fingers go through it
            // Before the song it is only a point, because its first time takes long
            if (viewModel.phase == GamePhase.Countdown && numbers.combo == 0) ComboFire(SHOWN_COMBO, Modifier.align(Alignment.Center).scale(0.01f))
            if (numbers.combo >= SHOWN_COMBO && isRunning) ComboFire(numbers.combo, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        }
        FuryBar(viewModel, signal, view)
    }
}

/** Each finger belongs to the lane where it came down, until it goes up. */
private suspend fun PointerInputScope.followFingers(lanes: Int, options: GameOptions, view: View, viewModel: GameViewModel) = awaitPointerEventScope {
    val fingers = HashMap<PointerId, Int>()
    val look = TapLook(this, size.width / lanes.toFloat(), options.shape, options.size)
    val touchY = NeckView(size.width.toFloat(), size.height.toFloat(), lanes, below = look.below).touchY
    // Nobody touches exactly on it
    val top = if (options.area == TapArea.LANE) 0f else touchY - look.button.height / 2 - 28.dp.toPx()
    while (true) {
        for (change in awaitPointerEvent().changes) {
            val atNs = change.uptimeMillis * 1_000_000L
            if (change.changedToDown()) {
                if (change.position.y < top) continue
                val lane = NeckView.laneAt(change.position.x, size.width.toFloat(), lanes)
                fingers[change.id] = lane
                val touch = viewModel.press(lane, atNs)
                if (touch != null && touch != Touch.MISS) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            } else if (change.changedToUpIgnoreConsumed()) {
                // Also when the system takes it away
                val lane = fingers.remove(change.id)
                if (lane != null && lane !in fingers.values) viewModel.release(lane, atNs)
            }
        }
    }
}

@Composable
private fun FuryBar(viewModel: GameViewModel, signal: Color, view: View) {
    val numbers = viewModel.numbers
    val isLit = numbers.isFurious || numbers.canStartFury
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(top = 2.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .drawBehind {
                // Read with each frame, only while drawing
                viewModel.timeMs
                val fury = viewModel.session?.fury ?: 0f
                drawRect(if (isLit) signal else Color(0xFF444444), size = Size(size.width * fury, size.height))
            }
            .border(1.dp, if (isLit) signal else MaterialTheme.colorScheme.outline, CircleShape)
            // On touching, because lifting the finger would be late
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (viewModel.startFury()) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            }
    ) {
        Text(
            stringResource(if (numbers.canStartFury) R.string.game_fury_ready else R.string.game_fury).uppercase(),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/** What is shown while nothing moves. */
@Composable
private fun Panel(
    viewModel: GameViewModel, phase: GamePhase, onExit: () -> Unit, onDownload: (Track) -> Unit,
    onOpenRecords: () -> Unit, onChangeButtons: () -> Unit
) {
    val track = viewModel.track ?: return
    val onPickSong = { viewModel.quit(viewModel::leaveSong) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (phase == GamePhase.Paused) 0.75f else 0f))) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 64.dp)
        ) {
            if (phase != GamePhase.Calibrating) track.albumArtUri?.let { TrackArtwork(it, 144.dp, 12.dp) }
            Text(track.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            when (phase) {
                GamePhase.Choosing -> {
                    PartPicker(track, viewModel.part, viewModel::choosePart)
                    Label(R.string.game_choose_level)
                    val best by viewModel.best.collectAsStateWithLifecycle()
                    GameLevel.entries.forEach { level ->
                        val record = best[level]?.let { " · ${it.score.withThousands()}" }.orEmpty()
                        Choice(stringResource(level.label) + record, isMain = level == viewModel.level) { viewModel.start(level) }
                    }
                    OutlinedButton(onChangeButtons, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.game_buttons).uppercase()) }
                    PickSong(onPickSong)
                    TextButton(onOpenRecords) { Text(stringResource(R.string.records_title).uppercase()) }
                    DelayRow(viewModel)
                }
                GamePhase.Loading -> {
                    Label(R.string.game_loading)
                    LinearProgressIndicator(progress = { viewModel.progress }, modifier = Modifier.fillMaxWidth())
                }
                GamePhase.Unreadable -> {
                    Message(R.string.game_unreadable)
                    PickSong(onPickSong)
                }
                GamePhase.EmptyPart -> {
                    Message(R.string.game_empty_part)
                    Choice(stringResource(R.string.game_other_part), isMain = true, onClick = viewModel::chooseAgain)
                    PickSong(onPickSong)
                }
                GamePhase.OnlyInServer -> {
                    Message(R.string.game_only_in_server)
                    Choice(stringResource(R.string.download_song), isMain = true) { onDownload(track) }
                    PickSong(onPickSong)
                }
                GamePhase.Paused -> {
                    Label(R.string.game_paused)
                    Choice(stringResource(R.string.game_resume), isMain = true, onClick = viewModel::resume)
                    Choice(stringResource(R.string.game_restart), onClick = viewModel::restart)
                    Choice(stringResource(R.string.game_pick_other), onClick = onPickSong)
                    Choice(stringResource(R.string.game_buttons), onClick = onChangeButtons)
                    Choice(stringResource(R.string.game_exit)) { viewModel.quit(onExit) }
                    DelayRow(viewModel)
                }
                is GamePhase.Finished -> Result(viewModel, phase, onPickSong, onExit)
                GamePhase.Calibrating -> Calibrator(viewModel)
                GamePhase.Countdown, GamePhase.Playing, GamePhase.Booed -> Unit
            }
        }
        if (phase != GamePhase.Paused) {
            val onClose = if (phase == GamePhase.Calibrating) viewModel::closeCalibration else onExit
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
            }
        }
    }
}

@Composable
private fun Result(viewModel: GameViewModel, finished: GamePhase.Finished, onPickSong: () -> Unit, onExit: () -> Unit) {
    val result = finished.result
    Text(stringResource(if (finished.isPart) R.string.game_part_finished else R.string.game_song_finished).uppercase(), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(viewModel.level.label).uppercase(),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(result.score.withThousands(), style = MaterialTheme.typography.displaySmall)
    if (finished.isRecord) NewRecord()
    Figure(R.string.game_accuracy, "${(result.accuracy * 100).roundToInt()} %")
    Figure(R.string.game_best_combo, result.bestCombo.withThousands())
    Figure(R.string.game_perfect, result.perfect.withThousands())
    Figure(R.string.game_good, result.good.withThousands())
    Figure(R.string.game_missed, result.missed.withThousands())
    // Always late, or always early, is the phone and not the player
    val lateness = result.latenessMs?.let { (it / DELAY_STEP_MS.toFloat()).roundToInt() * DELAY_STEP_MS } ?: 0
    if (abs(lateness) >= 2 * DELAY_STEP_MS) {
        Text(
            stringResource(if (lateness > 0) R.string.game_was_late else R.string.game_was_early, abs(lateness)),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DelayRow(viewModel)
    }
    Spacer(Modifier.height(4.dp))
    Choice(stringResource(R.string.game_again), isMain = true, onClick = viewModel::restart)
    Choice(stringResource(R.string.game_pick_other), onClick = onPickSong)
    Choice(stringResource(R.string.game_other_level), onClick = viewModel::chooseAgain)
    Choice(stringResource(R.string.game_exit), onClick = onExit)
}

/** The whole song, or from where to where. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartPicker(track: Track, part: ClosedFloatingPointRange<Float>?, onChange: (ClosedFloatingPointRange<Float>?) -> Unit) {
    val whole = 0f..track.durationMs.toFloat()
    // Too short to have a part
    if (whole.endInclusive < 2 * SHORTEST_PART_MS) return
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Label(R.string.game_which_part)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectableChip(part == null, stringResource(R.string.game_from_start_to_end)) { onChange(null) }
            SelectableChip(part != null, stringResource(R.string.game_only_part)) { if (part == null) onChange(whole) }
        }
        if (part == null) return@Column
        val start = DurationFormatter.formatMs(part.start.toLong())
        val end = DurationFormatter.formatMs(part.endInclusive.toLong())
        Text(stringResource(R.string.game_part, start, end), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        val startLabel = stringResource(R.string.game_part_start)
        val endLabel = stringResource(R.string.game_part_end)
        RangeSlider(
            value = part,
            onValueChange = { new ->
                // The one that is moved stops before the other one
                val from = if (new.start != part.start) new.start.coerceAtMost(part.endInclusive - SHORTEST_PART_MS) else part.start
                val to = if (new.endInclusive != part.endInclusive) new.endInclusive.coerceAtLeast(part.start + SHORTEST_PART_MS) else part.endInclusive
                onChange(from..to)
            },
            valueRange = whole,
            // At the edge of the screen a finger would go back instead
            modifier = Modifier.padding(horizontal = 16.dp).systemGestureExclusion(),
            startThumb = { SliderDefaults.Thumb(remember { MutableInteractionSource() }, Modifier.semantics { contentDescription = "$startLabel $start" }) },
            endThumb = { SliderDefaults.Thumb(remember { MutableInteractionSource() }, Modifier.semantics { contentDescription = "$endLabel $end" }) }
        )
        Text(stringResource(R.string.game_part_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PickSong(onClick: () -> Unit) = TextButton(onClick) {
    Icon(Icons.Outlined.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(R.string.game_pick_other).uppercase())
}

@Composable
internal fun NewRecord() = Text(
    stringResource(R.string.records_new).uppercase(),
    style = MaterialTheme.typography.labelLarge,
    color = LocalXpiderTokens.current.signal
)

@Composable
internal fun Label(@StringRes text: Int) = Text(
    stringResource(text).uppercase(),
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
internal fun Message(@StringRes text: Int) = Text(stringResource(text), textAlign = TextAlign.Center)

@Composable
internal fun Figure(@StringRes name: Int, value: String) = Row(Modifier.fillMaxWidth()) {
    Text(stringResource(name), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    Text(value, style = MaterialTheme.typography.labelLarge)
}

@Composable
internal fun Choice(text: String, isMain: Boolean = false, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    if (isMain) {
        Button(onClick, modifier) { Text(text.uppercase()) }
    } else {
        OutlinedButton(onClick, modifier) { Text(text.uppercase()) }
    }
}

/** How much later the song is heard than the phone says. */
@Composable
private fun DelayRow(viewModel: GameViewModel) {
    val delayMs by viewModel.delayMs.collectAsStateWithLifecycle()
    val isBluetooth by viewModel.usesBluetooth.collectAsStateWithLifecycle()
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (isBluetooth) R.string.game_delay_bluetooth else R.string.game_delay),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { viewModel.changeDelay(-DELAY_STEP_MS) }) {
                Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.game_delay_less), modifier = Modifier.size(20.dp))
            }
            Text("$delayMs ms", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 64.dp))
            IconButton(onClick = { viewModel.changeDelay(DELAY_STEP_MS) }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.game_delay_more), modifier = Modifier.size(20.dp))
            }
        }
        Text(
            stringResource(R.string.game_delay_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(viewModel::calibrate, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) {
            Text(stringResource(R.string.game_calibrate).uppercase())
        }
    }
}

/** By ear only: anything that moved with the clicks would be followed with the eyes. */
@Composable
private fun Calibrator(viewModel: GameViewModel) {
    val calibration = viewModel.calibration
    if (calibration.isOver) {
        if (calibration.delayMs == null) {
            Message(R.string.game_calibrate_unsteady)
        } else {
            Label(R.string.game_calibrate_result)
            Text("${calibration.delayMs} ms", style = MaterialTheme.typography.displaySmall)
            Choice(stringResource(R.string.game_calibrate_use), isMain = true, onClick = viewModel::saveCalibration)
        }
        Choice(stringResource(R.string.game_calibrate_again), isMain = calibration.delayMs == null, onClick = viewModel::calibrate)
        Choice(stringResource(R.string.cancel), onClick = viewModel::closeCalibration)
        return
    }
    Message(R.string.game_calibrate_desc)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(top = 12.dp)
            .size(220.dp)
            .clip(CircleShape)
            .background(LaneColors.first())
            .pointerInput(Unit) { awaitEachGesture { viewModel.tapClick(awaitFirstDown().uptimeMillis * 1_000_000L) } }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.game_calibrate_tap).uppercase(), style = MaterialTheme.typography.labelLarge, color = Color.Black)
            Text("${calibration.taps} / ${TapCalibration.TAPS}", style = MaterialTheme.typography.headlineMedium, color = Color.Black)
        }
    }
}

private const val DELAY_STEP_MS = 10
private const val SHORTEST_PART_MS = 10_000f
