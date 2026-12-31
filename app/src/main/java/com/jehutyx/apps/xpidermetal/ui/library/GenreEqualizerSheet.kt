package com.jehutyx.apps.xpidermetal.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Recommend
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.audio.EqRecommendation
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.ui.equalizer.label
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import kotlinx.coroutines.launch

/** Which equalizer the songs of a genre have. It is the automatic one that puts it on. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun GenreEqualizerSheet(genre: String, viewModel: LibraryViewModel, onDismiss: () -> Unit) {
    val chosen by viewModel.genreEqualizers.collectAsStateWithLifecycle()
    val isAuto by viewModel.isAutoEq.collectAsStateWithLifecycle()
    val preset = chosen[genre]
    val scope = rememberCoroutineScope()
    var advice by remember(genre) { mutableStateOf<EqRecommendation?>(null) }
    var wasAsked by remember(genre) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(stringResource(R.string.genre_eq_title), style = MaterialTheme.typography.titleLarge)
                Text(genre, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        advice = viewModel.recommendEqualizer(genre)?.also { viewModel.setGenreEqualizer(genre, it.preset) }
                        wasAsked = true
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Recommend, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.genre_eq_recommend))
            }
            if (wasAsked) {
                Text(advice?.explanation() ?: stringResource(R.string.genre_eq_unknown), style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectableChip(preset == null, stringResource(R.string.genre_eq_automatic)) { viewModel.setGenreEqualizer(genre, null) }
                // The one by hand is only one, for everything
                EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { option ->
                    SelectableChip(preset == option, option.label()) { viewModel.setGenreEqualizer(genre, option) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().toggleable(isAuto, role = Role.Switch, onValueChange = viewModel::setAutoEq)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.auto_eq), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.genre_eq_needs_auto),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(checked = isAuto, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun EqRecommendation.explanation(): String {
    val name = preset.label()
    return when {
        songs == 0 -> stringResource(R.string.genre_eq_by_genre, name)
        knowsGenre -> pluralStringResource(R.plurals.genre_eq_by_both, songs, name, songs)
        else -> pluralStringResource(R.plurals.genre_eq_by_sound, songs, name, songs)
    }
}
