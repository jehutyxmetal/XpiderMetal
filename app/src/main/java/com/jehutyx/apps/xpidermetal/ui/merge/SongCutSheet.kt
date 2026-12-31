package com.jehutyx.apps.xpidermetal.ui.merge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.audio.JoinPlan
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import java.util.Locale

private const val BARS = 120
private const val STEP_MS = 500L

/** Leaves out the beginning and the end of a song. The file stays as it is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SongCutSheet(
    track: Track,
    cut: JoinPlan.Cut,
    /** What the app does by itself. */
    automatic: LongRange,
    outlineOf: suspend (Track, Int) -> FloatArray?,
    playing: String?,
    onListen: (key: String, fromMs: Long, lengthMs: Long) -> Unit,
    onStop: () -> Unit,
    onSave: (JoinPlan.Cut) -> Unit,
    onDismiss: () -> Unit
) {
    var chosen by remember(track.id) { mutableStateOf(cut) }
    val start = chosen.startMs ?: automatic.first
    val end = chosen.endMs ?: automatic.last
    val duration = track.durationMs.coerceAtLeast(JoinPlan.SHORTEST_MS)
    // An empty one if it can't be read, to stop waiting
    val outline by produceState<FloatArray?>(null, track.id) { value = outlineOf(track, BARS) ?: FloatArray(0) }

    fun changeStart(ms: Long) {
        chosen = chosen.copy(startMs = ms.coerceIn(0L, end - JoinPlan.SHORTEST_MS))
    }

    fun changeEnd(ms: Long) {
        chosen = chosen.copy(endMs = ms.coerceIn(start + JoinPlan.SHORTEST_MS, duration))
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.cut_title, track.title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.cut_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val inside = MaterialTheme.colorScheme.onSurface
            val outside = MaterialTheme.colorScheme.outlineVariant
            Canvas(modifier = Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 26.dp)) {
                val bars = outline ?: return@Canvas
                if (bars.isEmpty()) return@Canvas
                val step = size.width / bars.size
                bars.forEachIndexed { index, level ->
                    val height = (size.height * level).coerceAtLeast(2.dp.toPx())
                    val time = duration * (index + 0.5f) / bars.size
                    drawRoundRect(
                        color = if (time >= start && time <= end) inside else outside,
                        topLeft = Offset(index * step, (size.height - height) / 2),
                        size = Size(step * 0.6f, height),
                        cornerRadius = CornerRadius(step * 0.3f)
                    )
                }
            }
            if (outline == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            val label = stringResource(R.string.cut_range)
            RangeSlider(
                value = start.toFloat()..end.toFloat(),
                onValueChange = { range ->
                    // Only the one that moves stops being automatic
                    if (range.start.toLong() != start) changeStart(range.start.toLong())
                    if (range.endInclusive.toLong() != end) changeEnd(range.endInclusive.toLong())
                },
                valueRange = 0f..duration.toFloat(),
                // At the edges of the screen the system would take it as going back
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .systemGestureExclusion()
                    .semantics { contentDescription = label }
            )
            CutPoint(
                name = stringResource(R.string.cut_start),
                timeMs = start,
                isPlaying = playing == "start",
                onChange = ::changeStart,
                onListen = { onListen("start", start, minOf(LISTEN_MS, end - start)) },
                onStop = onStop
            )
            CutPoint(
                name = stringResource(R.string.cut_end),
                timeMs = end,
                isPlaying = playing == "end",
                onChange = ::changeEnd,
                onListen = { onListen("end", maxOf(start, end - LISTEN_MS), minOf(LISTEN_MS, end - start)) },
                onStop = onStop
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { chosen = JoinPlan.Cut() }, enabled = !chosen.isAutomatic) {
                    Text(stringResource(R.string.cut_automatic))
                }
                Button(onClick = { onSave(chosen) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cut_save)) }
            }
        }
    }
}

private const val LISTEN_MS = 5_000L

@Composable
private fun CutPoint(
    name: String,
    timeMs: Long,
    isPlaying: Boolean,
    onChange: (Long) -> Unit,
    onListen: () -> Unit,
    onStop: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(preciseTime(timeMs), style = MaterialTheme.typography.labelMedium)
        IconButton(onClick = { onChange(timeMs - STEP_MS) }) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.cut_earlier, name))
        }
        IconButton(onClick = { onChange(timeMs + STEP_MS) }) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.cut_later, name))
        }
        IconButton(onClick = if (isPlaying) onStop else onListen) {
            Icon(
                if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.merge_stop else R.string.cut_listen, name)
            )
        }
    }
}

internal fun preciseTime(ms: Long): String = String.format(Locale.US, "%d:%04.1f", ms / 60_000, ms / 100 % 600 / 10f)
