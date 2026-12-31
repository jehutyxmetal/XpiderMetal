package com.jehutyx.apps.xpidermetal.ui.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.FileMove
import com.jehutyx.apps.xpidermetal.core.util.FileNamePattern
import com.jehutyx.apps.xpidermetal.core.util.MoveProblem
import com.jehutyx.apps.xpidermetal.core.util.NameToken
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tags.FileOrganizer
import com.jehutyx.apps.xpidermetal.data.tags.OrganizeState
import com.jehutyx.apps.xpidermetal.data.tags.OrganizeStep
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.FilterChip
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class OrganizeViewModel @Inject constructor(val organizer: FileOrganizer, libraryRepository: LibraryRepository) : ViewModel() {
    val authorizedFolders: StateFlow<Int> = libraryRepository.safFolders.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

/** Shows the names or folders that the files are going to have before changing any of them. */
@Composable
fun OrganizeDialog(state: OrganizeState, organizer: FileOrganizer, authorizedFolders: Int, onAuthorizeFolder: () -> Unit) {
    // It comes back from the system's picker with one more
    LaunchedEffect(authorizedFolders) { if (state.missingPermission != null) organizer.planAgain() }

    AlertDialog(
        onDismissRequest = { if (state.step == OrganizeStep.REVIEW) organizer.close() },
        title = { Text(stringResource(if (state.isRename) R.string.rename_files else R.string.restructure_folders)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state.step) {
                    OrganizeStep.PREPARING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    OrganizeStep.RUNNING -> {
                        LinearProgressIndicator(
                            progress = { state.finished.toFloat() / state.pending.size.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Note(stringResource(R.string.organize_progress, state.finished, state.pending.size))
                    }
                    OrganizeStep.DONE -> Text(stringResource(R.string.organize_done, state.finished, state.pending.size))
                    OrganizeStep.REVIEW -> if (state.missingPermission != null) {
                        Text(stringResource(R.string.tags_needs_folder, state.missingPermission))
                    } else {
                        Options(state, organizer)
                    }
                }
                val shown = if (state.step == OrganizeStep.DONE) state.pending.filter { it.track.id in state.errors } else state.moves
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                    // First what needs attention
                    items(shown.sortedByDescending { it.needsAttention }, key = { it.track.id }) {
                        MoveRow(it, state.errors[it.track.id], state.isRename)
                    }
                }
            }
        },
        confirmButton = {
            when {
                state.step == OrganizeStep.RUNNING ->
                    TextButton(onClick = organizer::hide) { Text(stringResource(R.string.upload_hide)) }
                state.step == OrganizeStep.DONE -> TextButton(onClick = organizer::close) { Text(stringResource(R.string.close)) }
                state.step != OrganizeStep.REVIEW -> Unit
                state.missingPermission != null ->
                    Button(onClick = onAuthorizeFolder) { Text(stringResource(R.string.file_access_allow)) }
                else -> Button(onClick = organizer::start, enabled = state.pending.isNotEmpty()) {
                    Text(stringResource(if (state.isRename) R.string.rename_start else R.string.restructure_start, state.pending.size))
                }
            }
        },
        dismissButton = {
            when (state.step) {
                OrganizeStep.RUNNING -> TextButton(onClick = organizer::stop) { Text(stringResource(R.string.lyrics_upload_stop)) }
                OrganizeStep.DONE -> Unit
                else -> TextButton(onClick = organizer::close) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

private val FileMove.needsAttention: Boolean get() = problem != null && problem != MoveProblem.UNCHANGED

@Composable
private fun Options(state: OrganizeState, organizer: FileOrganizer) {
    val pattern = state.pattern
    if (pattern != null) {
        PatternField(pattern, onChange = organizer::setPattern)
        if (!FileNamePattern.isValid(pattern)) {
            Text(stringResource(R.string.rename_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    } else {
        Note("{artist}/{year} {album}")
        if (state.roots.size > 1) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.roots.forEach { root ->
                    FilterChip(selected = root == state.root, onClick = { organizer.setRoot(root) }, label = { Text(root.ifEmpty { "/" }) })
                }
            }
        }
        Text(stringResource(R.string.restructure_explanation, state.root.ifEmpty { "/" }), style = MaterialTheme.typography.bodySmall)
    }
    val same = state.moves.count { it.problem == MoveProblem.UNCHANGED }
    if (same > 0) Note(pluralStringResource(R.plurals.organize_unchanged, same, same))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PatternField(
    pattern: String,
    /** The names of what can be put in it, and how it is written. */
    tokens: List<Pair<String, String>> = NameToken.entries.map { stringResource(it.label) to it.code },
    examples: List<String> = FileNamePattern.EXAMPLES,
    isValid: (String) -> Boolean = FileNamePattern::isValid,
    /** What an example gives. With it, each one is a card that shows it, instead of a chip. */
    resultOf: ((String) -> String?)? = null,
    onChange: (String) -> Unit
) {
    var field by remember { mutableStateOf(TextFieldValue(pattern, TextRange(pattern.length))) }
    fun set(value: TextFieldValue) {
        field = value
        if (value.text != pattern) onChange(value.text)
    }
    OutlinedTextField(
        value = field,
        onValueChange = ::set,
        label = { Text(stringResource(R.string.rename_pattern)) },
        singleLine = true,
        isError = !isValid(field.text),
        modifier = Modifier.fillMaxWidth()
    )
    // Where the cursor is, or instead of what is selected
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tokens.forEach { (name, code) ->
            AssistChip(
                onClick = {
                    val selection = field.selection
                    val text = field.text.replaceRange(selection.min, selection.max, code)
                    set(TextFieldValue(text, TextRange(selection.min + code.length)))
                },
                label = { Text(name) }
            )
        }
    }
    Note(stringResource(R.string.rename_examples))
    if (resultOf != null) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            examples.forEach { example ->
                ExampleCard(example, resultOf(example), isSelected = field.text == example) { set(TextFieldValue(example, TextRange(example.length))) }
            }
        }
    } else Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        examples.forEach { example ->
            FilterChip(
                selected = field.text == example,
                onClick = { set(TextFieldValue(example, TextRange(example.length))) },
                label = { Text(example, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }
}

@Composable
private fun ExampleCard(pattern: String, result: String?, isSelected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (isSelected) scheme.surfaceVariant else scheme.surface)
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) scheme.primary else scheme.outlineVariant, shape)
            .selectable(isSelected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(result ?: pattern, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        if (result != null && result != pattern) Text(pattern, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

internal val NameToken.label: Int
    get() = when (this) {
        NameToken.TRACK -> R.string.token_track
        NameToken.TITLE -> R.string.info_title
        NameToken.ARTIST -> R.string.info_artist
        NameToken.ALBUM -> R.string.info_album
        NameToken.YEAR -> R.string.info_year
        NameToken.GENRE -> R.string.info_genre
    }

@Composable
private fun MoveRow(move: FileMove, error: String?, isRename: Boolean) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = if (isRename) move.track.fileName else "${move.track.folderPath}/${move.track.fileName}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val problem = error ?: when (move.problem) {
            MoveProblem.UNCHANGED -> stringResource(R.string.organize_same)
            MoveProblem.NAME_TAKEN -> stringResource(R.string.organize_name_taken)
            MoveProblem.MISSING_TAGS -> stringResource(R.string.organize_missing_tags)
            null -> null
        }
        Text(
            text = problem ?: ("→ " + if (isRename) move.fileName else "${move.folderPath}/"),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                error != null -> MaterialTheme.colorScheme.error
                move.needsAttention -> LocalXpiderTokens.current.badgePlainColor
                problem != null -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun Note(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)
