package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.withThousands
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.game.CoverRecord
import com.jehutyx.apps.xpidermetal.data.game.GameRecordsRepository
import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.data.game.SongRecord
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.ui.components.SongLabel
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.roundToInt

/** Null until they are read. */
@HiltViewModel
class GameRecordsViewModel @Inject constructor(records: GameRecordsRepository, settings: AppSettingsRepository) : ViewModel() {
    val autoSolves: StateFlow<Int?> = settings.puzzleAutoSolves.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val songs: StateFlow<List<SongRecord>?> = records.songs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val covers: StateFlow<List<CoverRecord>?> = records.covers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameRecordsScreen(viewModel: GameRecordsViewModel, startsWithPuzzle: Boolean, onBack: () -> Unit) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val covers by viewModel.covers.collectAsStateWithLifecycle()
    val autoSolves by viewModel.autoSolves.collectAsStateWithLifecycle()
    var showsPuzzle by rememberSaveable { mutableStateOf(startsWithPuzzle) }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.records_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectableChip(!showsPuzzle, stringResource(R.string.game_title)) { showsPuzzle = false }
            SelectableChip(showsPuzzle, stringResource(R.string.puzzle_title)) { showsPuzzle = true }
        }
        autoSolves?.takeIf { showsPuzzle }?.let {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.puzzle_auto_used), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(pluralStringResource(R.plurals.puzzle_auto_times, it, it), style = MaterialTheme.typography.labelLarge)
            }
        }
        val shown = if (showsPuzzle) covers else songs
        if (shown?.isEmpty() == true) {
            Text(stringResource(R.string.records_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            val row = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            if (showsPuzzle) {
                items(covers.orEmpty(), key = { "${it.best.albumId}/${it.best.size}" }) { record ->
                    val size = record.best.size
                    SongLabel(record.best.album, "$size×$size · ${record.best.summary()}", record.coverUri, row)
                }
            } else {
                items(songs.orEmpty(), key = { "${it.track.id}/${it.best.level}" }) { record ->
                    SongLabel(record.track.title, listOfNotNull(stringResource(record.level.label), record.instrument.takeIf { it != GameInstrument.ALL }?.let { stringResource(it.label) }, record.best.summary()).joinToString(" · "), record.track.albumArtUri, row)
                }
            }
        }
    }
}

@Composable
internal fun GameRecordEntity.summary(): String =
    "${score.withThousands()} · ${(accuracy * 100).roundToInt()} % · ${stringResource(R.string.game_best_combo)} ${bestCombo.withThousands()}"
