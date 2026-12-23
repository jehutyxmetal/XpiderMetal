package com.xpidermetal.app.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.ProgressEffect

/** Picks the look of the progress bar without leaving the song. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerOptionsSheet(
    effect: ProgressEffect,
    isPlaying: Boolean,
    onSelectEffect: (ProgressEffect) -> Unit,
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
            Text(stringResource(R.string.progress_effect), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            ProgressEffectPicker(selected = effect, animate = isPlaying, onSelect = onSelectEffect)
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
    }
