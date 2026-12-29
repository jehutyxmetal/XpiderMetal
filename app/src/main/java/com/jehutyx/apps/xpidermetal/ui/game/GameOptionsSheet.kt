package com.jehutyx.apps.xpidermetal.ui.game

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameOptions
import com.jehutyx.apps.xpidermetal.core.game.TapArea
import com.jehutyx.apps.xpidermetal.core.game.TapShape
import com.jehutyx.apps.xpidermetal.core.game.TapSize
import com.jehutyx.apps.xpidermetal.core.game.Touch
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextOverflow

@get:StringRes
internal val GameInstrument.label: Int
    get() = when (this) {
        GameInstrument.ALL -> R.string.game_instrument_all
        GameInstrument.GUITAR -> R.string.game_instrument_guitar
        GameInstrument.BASS -> R.string.game_instrument_bass
        GameInstrument.DRUMS -> R.string.game_instrument_drums
        GameInstrument.VOICE -> R.string.game_instrument_voice
        GameInstrument.OTHERS -> R.string.game_instrument_others
    }

@get:StringRes
private val TapShape.label: Int
    get() = when (this) {
        TapShape.BAR -> R.string.game_shape_bar
        TapShape.ROUND -> R.string.game_shape_round
        TapShape.SQUARE -> R.string.game_shape_square
        TapShape.DIAMOND -> R.string.game_shape_diamond
    }

@get:StringRes
private val TapSize.label: Int
    get() = when (this) {
        TapSize.NORMAL -> R.string.game_size_normal
        TapSize.LARGE -> R.string.game_size_large
        TapSize.HUGE -> R.string.game_size_huge
    }

@get:StringRes
private val TapArea.label: Int
    get() = when (this) {
        TapArea.LANE -> R.string.game_area_lane
        TapArea.BUTTON -> R.string.game_area_button
    }

/** The instrument that is going to be played. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InstrumentPicker(options: GameOptions, onChange: (GameOptions) -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Label(R.string.game_instrument)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
        GameInstrument.entries.forEach { SelectableChip(it == options.instrument, stringResource(it.label)) { onChange(options.copy(instrument = it)) } }
    }
    if (options.instrument != GameInstrument.ALL) {
        Text(stringResource(R.string.game_instrument_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The last songs that were played. Nothing if there are none. */
@Composable
internal fun RecentSongs(tracks: List<Track>, modifier: Modifier = Modifier, onPick: (Track) -> Unit) {
    if (tracks.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(R.string.game_recent)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tracks, key = { it.id }) { track ->
                Column(Modifier.width(88.dp).clickable(role = Role.Button) { onPick(track) }) {
                    TrackArtwork(uri = track.albumArtUri, size = 88.dp, cornerRadius = 8.dp)
                    Text(track.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    Text(track.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** How the buttons are, which can be tried there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GameOptionsSheet(options: GameOptions, onChange: (GameOptions) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.game_buttons), style = MaterialTheme.typography.titleLarge)
            Sample(options)
            Text(stringResource(R.string.game_buttons_try), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Options(R.string.game_shape, TapShape.entries, options.shape, { it.label }) { onChange(options.copy(shape = it)) }
            Options(R.string.game_size, TapSize.entries, options.size, { it.label }) { onChange(options.copy(size = it)) }
            Options(R.string.game_area, TapArea.entries, options.area, { it.label }) { onChange(options.copy(area = it)) }
            Row(
                Modifier.fillMaxWidth().toggleable(options.breaksNotes, role = Role.Switch) { onChange(options.copy(breaksNotes = it)) }.heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.game_breaks))
                    Text(stringResource(R.string.game_breaks_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = options.breaksNotes, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun <T> Options(@StringRes title: Int, all: List<T>, chosen: T, labelOf: (T) -> Int, onChoose: (T) -> Unit) = Column {
    Label(title)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { SelectableChip(it == chosen, stringResource(labelOf(it))) { onChoose(it) } }
    }
}

@Composable
private fun Sample(options: GameOptions) {
    val lanes = GameLevel.NORMAL.lanes
    val path = remember { Path() }
    val flashes = remember { arrayOfNulls<LaneFlash>(lanes) }
    val bursts = remember { ArrayDeque<NoteBurst>() }
    val current by rememberUpdatedState(options)
    var lastTouch by remember { mutableLongStateOf(0L) }
    var frame by remember { mutableLongStateOf(0L) }
    // Only while something moves
    LaunchedEffect(lastTouch) {
        val until = System.nanoTime() + NoteBurst.LASTS_NS.toLong()
        while (lastTouch != 0L && System.nanoTime() < until) withFrameNanos { frame = it }
        bursts.clear()
        frame = 0L
    }
    Canvas(
        Modifier.fillMaxWidth().height(170.dp).pointerInput(Unit) {
            awaitEachGesture {
                val lane = NeckView.laneAt(awaitFirstDown().position.x, size.width.toFloat(), lanes)
                val now = System.nanoTime()
                flashes[lane] = LaneFlash(Touch.PERFECT, now)
                if (current.breaksNotes) bursts += NoteBurst(lane, now)
                lastTouch = now
            }
        }
    ) {
        frame
        val look = TapLook(this, size.width / lanes, options.shape, options.size)
        val view = NeckView(size.width, size.height, lanes, below = look.button.height / 2 + 8.dp.toPx())
        drawTargets(view, look, path, flashes) { false }
        drawBursts(view, look, path, bursts)
    }
}
