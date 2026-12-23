package com.xpidermetal.app.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.ProgressEffect
import com.xpidermetal.app.core.model.VisualizerSettings
import com.xpidermetal.app.core.model.VisualizerStyle
import com.xpidermetal.app.ui.theme.LocalXpiderTokens
import kotlin.math.sin

/** Picks how the song is shown without leaving it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerOptionsSheet(
    effect: ProgressEffect,
    isPlaying: Boolean,
    onSelectEffect: (ProgressEffect) -> Unit,
    visualizer: VisualizerSettings,
    onChangeVisualizer: (VisualizerSettings) -> Unit,
    /** Null for a song that is not on this phone. */
    onDeleteSong: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            SwitchRow(R.string.visualizer, visualizer.isEnabled) { onChangeVisualizer(visualizer.copy(isEnabled = it)) }
            if (visualizer.isEnabled) {
                VisualizerPicker(visualizer.style) { onChangeVisualizer(visualizer.copy(style = it)) }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow(R.string.cover_frame_alive, visualizer.isFrameAlive) { onChangeVisualizer(visualizer.copy(isFrameAlive = it)) }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.progress_effect), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            ProgressEffectPicker(selected = effect, animate = isPlaying, onSelect = onSelectEffect)
            if (onDeleteSong != null) {
                Spacer(Modifier.height(24.dp))
                OutlinedButton(
                    onClick = onDeleteSong,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.delete_song).uppercase())
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: Int, isChecked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isChecked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Switch(checked = isChecked, onCheckedChange = null)
    }
}

@Composable
private fun VisualizerPicker(selected: VisualizerStyle, onSelect: (VisualizerStyle) -> Unit) {
    // Always the same moment of a song, enough to tell them apart
    val sample = remember {
        FloatArray(16) { (0.85f - it * 0.035f) * (0.55f + 0.45f * sin(it * 1.7f)) }
    }
    val signal = LocalXpiderTokens.current.signal
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        VisualizerStyle.entries.forEach { style ->
            val isSelected = style == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(style) })
            ) {
                Canvas(
                    Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(8.dp)
                        )
                ) { drawSpectrum(style, sample, Color.White, signal) }
                Text(
                    text = stringResource(style.label).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ProgressEffectPicker(
    selected: ProgressEffect,
    animate: Boolean,
    onSelect: (ProgressEffect) -> Unit
) {
    Column {
        ProgressEffect.entries.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .selectable(
                        selected = option == selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(
                    text = stringResource(option.label).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.width(88.dp)
                )
                ProgressTrack(
                    fraction = 0.6f,
                    effect = option,
                    seed = 7L,
                    animate = animate,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                )
            }
        }
    }
}

@get:StringRes
internal val ProgressEffect.label: Int
    get() = when (this) {
        ProgressEffect.LINE -> R.string.effect_line
        ProgressEffect.SEGMENTS -> R.string.effect_segments
        ProgressEffect.WAVE -> R.string.effect_wave
        ProgressEffect.BARS -> R.string.effect_bars
        ProgressEffect.DOTS -> R.string.effect_dots
        ProgressEffect.CAPSULE -> R.string.effect_capsule
        ProgressEffect.TICKS -> R.string.effect_ticks
        ProgressEffect.PULSE -> R.string.effect_pulse
        ProgressEffect.NOTHING -> R.string.effect_nothing
    }
