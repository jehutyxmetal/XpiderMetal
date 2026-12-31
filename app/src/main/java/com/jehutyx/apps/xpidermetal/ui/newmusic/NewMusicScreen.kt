package com.jehutyx.apps.xpidermetal.ui.newmusic

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewFileKind
import com.jehutyx.apps.xpidermetal.core.util.NewFolder
import com.jehutyx.apps.xpidermetal.core.util.NewMusic
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicMove
import com.jehutyx.apps.xpidermetal.data.newmusic.NewSongInfo
import com.jehutyx.apps.xpidermetal.data.newmusic.UnpackItem
import com.jehutyx.apps.xpidermetal.data.newmusic.UnpackStep
import com.jehutyx.apps.xpidermetal.data.newmusic.Unpacking
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.tags.label
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TravelExplore

private enum class OpenSheet { ARCHIVES, SOURCE, DESTINATION, TAGS, FROM_NAMES, RENAME, ONLINE }

/** Where the new music is put in order before it goes with the rest. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewMusicScreen(viewModel: NewMusicViewModel, onBack: () -> Unit, onAllowFiles: () -> Unit, onChooseFolder: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val move by viewModel.move.collectAsStateWithLifecycle()
    val unpacking by viewModel.unpacking.collectAsStateWithLifecycle()
    val playback by viewModel.player.state.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<OpenSheet?>(null) }
    var isMenuOpen by remember { mutableStateOf(false) }
    var renamed by remember { mutableStateOf<Any?>(null) }
    var deleted by remember { mutableStateOf<NewFolder?>(null) }
    val isGrid = viewModel.isGrid.collectAsStateWithLifecycle().value ?: true
    var proposed by remember { mutableStateOf<Pair<FolderPlace, Int>?>(null) }
    val scope = rememberCoroutineScope()
    val tokens = LocalXpiderTokens.current
    val isIdle = state.work == null && move?.isRunning != true && unpacking == null
    // There is no notification to stop it from
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.player.pause() }
    BackHandler(enabled = state.selected.isNotEmpty() || state.folder.isNotEmpty()) {
        if (state.selected.isNotEmpty()) viewModel.clearSelection() else viewModel.goUp()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = if (state.selected.isEmpty()) stringResource(R.string.new_music_title)
                    else pluralStringResource(R.plurals.new_music_selected, state.selected.size, state.selected.size),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                // First out of the folder, and then out of here
                IconButton(onClick = { if (state.folder.isEmpty()) onBack() else viewModel.goUp() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (!isIdle || state.isReading) Spinner(Modifier.padding(horizontal = 12.dp).size(20.dp))
                if (state.place != null) {
                    IconButton(onClick = { viewModel.setGrid(!isGrid) }) {
                        Icon(
                            if (isGrid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                            contentDescription = stringResource(if (isGrid) R.string.new_music_as_list else R.string.new_music_as_grid)
                        )
                    }
                    IconButton(onClick = viewModel::toggleAll, enabled = isIdle && state.content.files.isNotEmpty()) {
                        Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all))
                    }
                    Box {
                        IconButton(onClick = { isMenuOpen = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                            fun close(action: () -> Unit): () -> Unit = {
                                isMenuOpen = false
                                action()
                            }
                            DropdownMenuItem({ Text(stringResource(R.string.new_music_trash)) }, close(viewModel::openTrash), enabled = isIdle)
                            DropdownMenuItem({ Text(stringResource(R.string.new_music_reload)) }, close(viewModel::readAgain), enabled = isIdle)
                            DropdownMenuItem({ Text(stringResource(R.string.new_music_change)) }, close { sheet = OpenSheet.SOURCE }, enabled = isIdle)
                            DropdownMenuItem({ Text(stringResource(R.string.new_music_forget)) }, close { viewModel.setPlace(null) }, enabled = isIdle)
                        }
                    }
                }
            }
        )
        val place = state.place
        val whole: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        val works = state.work == NewMusicWork.CHANGING || state.work == NewMusicWork.WRITING || move?.isRunning == true
        Box(Modifier.weight(1f)) {
        LazyVerticalGrid(GridCells.Fixed(FOLDER_COLUMNS), modifier = Modifier.fillMaxSize()) {
            item(key = "head", span = whole) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spaceMd, vertical = tokens.spaceSm),
                    verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)
                ) {
                    when {
                        state.isLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        place == null -> {
                            Text(stringResource(R.string.new_music_intro), style = MaterialTheme.typography.bodyLarge)
                            Button(onClick = { sheet = OpenSheet.SOURCE }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.new_music_choose).uppercase())
                            }
                        }
                        state.error != null -> {
                            Text(state.error.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                            OutlinedButton(onClick = viewModel::readAgain) { Text(stringResource(R.string.new_music_reload).uppercase()) }
                        }
                        else -> {
                            Where(place.name, state.folder, onOpen = viewModel::openFolder)
                            val count = state.content.songs.count { NewMusic.isIn(it.folder, state.folder) }
                            Quiet(
                                if (state.content.files.isEmpty()) stringResource(R.string.new_music_empty)
                                else if (count == 0) stringResource(R.string.new_music_no_songs)
                                else pluralStringResource(R.plurals.songs, count, count) + ". " + stringResource(R.string.new_music_hint)
                            )
                            val archives = state.archives.size
                            if (archives > 0) {
                                OutlinedButton(onClick = { sheet = OpenSheet.ARCHIVES }, enabled = isIdle, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(pluralStringResource(R.plurals.new_music_archives, archives, archives).uppercase(), modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (state.error == null && !state.isLoading) {
                if (state.folder.isNotEmpty()) {
                    item(key = "up", span = whole) {
                        val above = state.folder.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { place?.name.orEmpty() }
                        PlaceRow(Icons.Outlined.DriveFolderUpload, stringResource(R.string.new_music_back_to), above, Modifier.padding(horizontal = tokens.spaceMd), viewModel::goUp)
                    }
                }
                items(state.folders, key = { it.id }, span = { if (isGrid) GridItemSpan(1) else GridItemSpan(maxLineSpan) }) { folder ->
                    val inside = state.inside(folder)
                    val songs = inside.count { it.kind == NewFileKind.SONG }
                    if (isGrid) FolderCard(
                        name = folder.name,
                        detail = pluralStringResource(R.plurals.songs, songs, songs),
                        cover = state.coverFileOf(folder),
                        viewModel = viewModel,
                        isSelected = inside.isNotEmpty() && inside.all { it.id in state.selected },
                        isEnabled = isIdle,
                        canSelect = inside.isNotEmpty(),
                        onToggle = { viewModel.toggle(folder) },
                        onOpen = { viewModel.openFolder(folder.path) },
                        onRename = { renamed = folder },
                        onTrash = { viewModel.trash(folder) },
                        onDelete = { deleted = folder }
                    ) else EntryRow(
                        title = folder.name,
                        detail = pluralStringResource(R.plurals.songs, songs, songs),
                        isSelected = inside.isNotEmpty() && inside.all { it.id in state.selected },
                        isEnabled = isIdle,
                        canSelect = inside.isNotEmpty(),
                        onToggle = { viewModel.toggle(folder) },
                        onOpen = { viewModel.openFolder(folder.path) },
                        onRename = { renamed = folder },
                        onTrash = { viewModel.trash(folder) },
                        onDelete = { deleted = folder }
                    ) { Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(state.files, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { file ->
                    val info = state.infos[file.id]
                    EntryRow(
                        title = info?.text(SongField.TITLE)?.ifBlank { null } ?: file.name,
                        detail = detailOf(file, info),
                        warning = warningOf(info),
                        note = file.name.takeIf { !info?.text(SongField.TITLE).isNullOrBlank() }?.let { if (state.hasLyrics(file)) "$it + LRC" else it },
                        isSelected = file.id in state.selected,
                        isEnabled = isIdle,
                        isPlaying = playback?.id == file.id,
                        onToggle = { viewModel.toggle(file) },
                        onOpen = { viewModel.play(file) },
                        onRename = { renamed = file },
                        onTrash = { viewModel.trash(file) }
                    ) {
                        SongCover(file, info, viewModel)
                    }
                }
            }
        }
        if (works) Working(Modifier.align(Alignment.Center))
        }

        if (place != null && !state.isLoading && state.error == null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = tokens.spaceMd, vertical = tokens.spaceSm), verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                state.message?.takeIf { it.isNotBlank() }?.let { Notice(it, viewModel::clearMessage) }
                val current = playback
                val playing = current?.let { state.content.songs.find { song -> song.id == it.id } }
                if (current != null && playing != null) PlayerBar(viewModel.player, current, state.infos[playing.id]?.text(SongField.TITLE)?.ifBlank { null } ?: playing.name)
                val running = move
                val packed = unpacking
                if (running != null && !running.isRunning) MoveStatus(running, onStop = {}, onClose = viewModel::forgetMove)
                when {
                    packed != null && packed.isRunning -> UnpackStatus(packed, state.files, viewModel::stopUnpacking)
                    running != null && running.isRunning -> MoveStatus(running, onStop = viewModel::stopMove, onClose = viewModel::forgetMove)
                    // The search shows its own in its sheet
                    state.work != null && state.work != NewMusicWork.SEARCHING -> Column {
                        Text(
                            if (state.work == NewMusicWork.WRITING) stringResource(R.string.missing_saving, state.done, state.total) else stringResource(R.string.new_music_working),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    }
                    else -> {
                        if (state.selected.isNotEmpty()) {
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (state.chosenArchives.isNotEmpty()) {
                                    Tool(Icons.Outlined.FolderZip, R.string.new_music_unpack) { viewModel.unpack(state.chosenArchives) }
                                }
                                if (state.chosenSongs.isNotEmpty()) {
                                    Tool(Icons.Outlined.Edit, R.string.new_music_chip_tags) { sheet = OpenSheet.TAGS }
                                    Tool(Icons.Outlined.TravelExplore, R.string.new_music_chip_online) { sheet = OpenSheet.ONLINE }
                                    Tool(Icons.Outlined.TextFields, R.string.new_music_chip_name) { sheet = OpenSheet.FROM_NAMES }
                                    Tool(Icons.Outlined.DriveFileRenameOutline, R.string.new_music_rename) { sheet = OpenSheet.RENAME }
                                }
                                Tool(Icons.Outlined.Delete, R.string.new_music_trash, viewModel::trashSelected)
                            }
                        }
                        val count = state.toMove.size
                        Button(
                            onClick = {
                                scope.launch {
                                    val last = viewModel.lastDestination()
                                    if (last == null) sheet = OpenSheet.DESTINATION else viewModel.reviewMove(last)
                                }
                            },
                            enabled = count > 0,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(if (state.selected.isEmpty()) R.string.new_music_move_all else R.string.new_music_move_some, count).uppercase(), maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        OpenSheet.ARCHIVES -> ArchivesSheet(state.archives, onDismiss = { sheet = null }) {
            sheet = null
            viewModel.unpack(it)
        }
        OpenSheet.SOURCE -> FolderPicker(
            viewModel, R.string.new_music_choose, onAllowFiles, onChooseFolder,
            onDismiss = { sheet = null }
        ) { chosen ->
            sheet = null
            scope.launch {
                val songs = viewModel.songsOfLibrary(chosen)
                if (songs > 0) proposed = chosen to songs else viewModel.setPlace(chosen)
            }
        }
        OpenSheet.DESTINATION -> FolderPicker(
            viewModel, R.string.new_music_move_to, onAllowFiles, onChooseFolder,
            onDismiss = { sheet = null }
        ) { chosen ->
            sheet = null
            viewModel.reviewMove(chosen, state.review?.layout)
        }
        OpenSheet.TAGS -> TagsSheet(viewModel, state) { sheet = null }
        OpenSheet.FROM_NAMES -> FromNamesSheet(viewModel, state) { sheet = null }
        OpenSheet.RENAME -> RenameSheet(viewModel, state) { sheet = null }
        OpenSheet.ONLINE -> OnlineSheet(viewModel, state) {
            viewModel.forgetFound()
            sheet = null
        }
        null -> Unit
    }
    if (sheet == null) state.review?.let { MoveSheet(viewModel, it, onChangeDestination = { sheet = OpenSheet.DESTINATION }) }
    unpacking?.takeIf { !it.isRunning }?.let { UnpackedDialog(it, viewModel) }
    state.trash?.let { TrashSheet(it, viewModel) }
    when (val item = renamed) {
        is NewFolder -> FolderNameSheet(viewModel, state, item) { renamed = null }
        is NewFile -> NameDialog(R.string.new_music_rename, if ('.' in item.name) item.baseName else item.name, onDismiss = { renamed = null }) { text ->
            renamed = null
            viewModel.rename(item, text)
        }
    }
    deleted?.let { folder ->
        val songs = state.content.songs.count { NewMusic.isIn(it.folder, folder.path) }
        AlertDialog(
            onDismissRequest = { deleted = null },
            title = { Text(stringResource(R.string.new_music_delete_folder, folder.name)) },
            text = { Text(pluralStringResource(R.plurals.new_music_delete_folder_desc, songs, songs)) },
            confirmButton = {
                TextButton(onClick = {
                    deleted = null
                    viewModel.delete(folder)
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleted = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    proposed?.let { (chosen, songs) ->
        AlertDialog(
            onDismissRequest = { proposed = null },
            title = { Text(chosen.name) },
            text = { Text(pluralStringResource(R.plurals.new_music_hides, songs, songs)) },
            confirmButton = {
                TextButton(onClick = {
                    proposed = null
                    viewModel.setPlace(chosen)
                }) { Text(stringResource(R.string.new_music_use)) }
            },
            dismissButton = { TextButton(onClick = { proposed = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** The archives of other folders are here one by one: those that are [shown] already say in the list how they go. */
@Composable
private fun UnpackStatus(unpacking: Unpacking, shown: List<NewFile>, onStop: () -> Unit) = Column {
    val hidden = unpacking.items.filter { item -> shown.none { it.id == item.archive.id } }
    if (hidden.isNotEmpty()) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
            items(hidden, key = { it.archive.id }) { UnpackRow(it, unpacking.file) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.new_music_unpacking, (unpacking.done + 1).coerceAtMost(unpacking.total), unpacking.total), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(progress = { unpacking.done.toFloat() / unpacking.total }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        TextButton(onClick = onStop) { Text(stringResource(R.string.lyrics_upload_stop).uppercase()) }
    }
}

@Composable
internal fun UnpackRow(item: UnpackItem, file: String) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    StepIcon(item.step)
    Column(Modifier.padding(start = 12.dp)) {
        Text(item.archive.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            statusOf(item, file), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = if (item.step == UnpackStep.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun statusOf(item: UnpackItem, file: String): String = when (item.step) {
    UnpackStep.WAITING -> stringResource(R.string.new_music_step_waiting)
    UnpackStep.RUNNING -> listOf(stringResource(R.string.new_music_step_running), file).filter { it.isNotEmpty() }.joinToString(" · ")
    UnpackStep.DONE -> stringResource(R.string.new_music_step_done)
    UnpackStep.FAILED -> item.error ?: stringResource(R.string.task_unknown_error)
    UnpackStep.STOPPED -> stringResource(R.string.new_music_step_stopped)
}

/** The words next to it say the same. */
@Composable
private fun StepIcon(step: UnpackStep) = Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
    if (step == UnpackStep.RUNNING) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    else Icon(
        when (step) {
            UnpackStep.DONE -> Icons.Outlined.CheckCircle
            UnpackStep.FAILED -> Icons.Outlined.ErrorOutline
            UnpackStep.STOPPED -> Icons.Outlined.Block
            else -> Icons.Outlined.Schedule
        },
        contentDescription = null,
        tint = when (step) {
            UnpackStep.DONE -> MaterialTheme.colorScheme.primary
            UnpackStep.FAILED -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}

@Composable
internal fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The folders until the one that is shown, to go back to any of them. */
@Composable
private fun Where(root: String, folder: String, onOpen: (String) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    verticalAlignment = Alignment.CenterVertically
) {
    val names = NewMusic.segments(folder)
    (listOf(root) + names).forEachIndexed { index, name ->
        if (index > 0) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        val isLast = index == names.size
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable(enabled = !isLast) { onOpen(names.take(index).joinToString("/")) }.padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun detailOf(file: NewFile, info: NewSongInfo?): String {
    if (info == null) return stringResource(R.string.new_music_reading)
    val names = listOf(info.text(SongField.ARTIST), info.text(SongField.ALBUM)).filter { it.isNotBlank() }.joinToString(" · ")
    return listOfNotNull(names.ifEmpty { null }, info.durationMs.takeIf { it > 0 }?.let { DurationFormatter.formatMs(it) }, NewSongInfo.formatOf(file).displayLabel).joinToString(" · ")
}

@Composable
internal fun nameOf(info: MissingInfo): String = stringResource(info.field?.label ?: R.string.missing_cover)

@Composable
private fun warningOf(info: NewSongInfo?): String? = when {
    info == null -> null
    !info.isReadable -> stringResource(R.string.new_music_damaged)
    info.missing.isEmpty() -> null
    else -> stringResource(R.string.missing_of, info.missing.map { nameOf(it) }.joinToString(", ").lowercase())
}

@Composable
private fun EntryRow(
    title: String,
    detail: String,
    isSelected: Boolean,
    isEnabled: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onTrash: () -> Unit,
    canSelect: Boolean = true,
    isPlaying: Boolean = false,
    warning: String? = null,
    note: String? = null,
    onDelete: (() -> Unit)? = null,
    picture: @Composable () -> Unit
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = Modifier.fillMaxWidth().clickable(enabled = isEnabled, onClick = onOpen).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = isSelected, onCheckedChange = { onToggle() }, enabled = isEnabled && canSelect)
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) { picture() }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isPlaying) LocalXpiderTokens.current.signal else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalXpiderTokens.current.badgePlainColor, maxLines = 2) }
        }
        EntryMenu(title, isEnabled, quiet, onRename, onTrash, onDelete)
    }
}

@Composable
private fun EntryMenu(title: String, isEnabled: Boolean, tint: Color, onRename: () -> Unit, onTrash: () -> Unit, onDelete: (() -> Unit)?) = Box {
    var isOpen by remember { mutableStateOf(false) }
    IconButton(onClick = { isOpen = true }, enabled = isEnabled) {
        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.new_music_options_of, title), tint = tint)
    }
    DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
        fun close(action: () -> Unit): () -> Unit = {
            isOpen = false
            action()
        }
        DropdownMenuItem({ Text(stringResource(R.string.new_music_rename)) }, close(onRename))
        DropdownMenuItem({ Text(stringResource(R.string.new_music_to_trash)) }, close(onTrash))
        onDelete?.let { DropdownMenuItem({ Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }, close(it)) }
    }
}

/** A folder in the grid. Holding it chooses it, as its box does. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    name: String, detail: String, cover: NewFile?, viewModel: NewMusicViewModel, isSelected: Boolean, isEnabled: Boolean, canSelect: Boolean,
    onToggle: () -> Unit, onOpen: () -> Unit, onRename: () -> Unit, onTrash: () -> Unit, onDelete: () -> Unit
) {
    val picture by produceState<Bitmap?>(null, cover?.id) { value = cover?.let { viewModel.coverOf(it) } }
    val shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt)
    Column(Modifier.padding(4.dp).clip(shape).combinedClickable(enabled = isEnabled, onLongClick = { if (canSelect) onToggle() }, onClick = onOpen)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            val shown = picture
            if (shown == null) Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
            else Image(shown.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            // Over any cover
            val behind = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), CircleShape)
            Box(Modifier.align(Alignment.TopStart).padding(2.dp).size(40.dp).then(behind)) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggle() }, enabled = isEnabled && canSelect, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(40.dp).then(behind)) {
                EntryMenu(name, isEnabled, MaterialTheme.colorScheme.onSurface, onRename, onTrash, onDelete)
            }
        }
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp))
        Text(
            detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun Spinner(modifier: Modifier) {
    val label = stringResource(R.string.new_music_busy)
    CircularProgressIndicator(modifier.semantics { contentDescription = label }, strokeWidth = 2.dp)
}

/** Over the list while its files are being changed. */
@Composable
private fun Working(modifier: Modifier) = Surface(modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant, shadowElevation = 8.dp) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(48.dp))
        Text(stringResource(R.string.new_music_busy), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
    }
}

private const val FOLDER_COLUMNS = 3

@Composable
private fun SongCover(file: NewFile, info: NewSongInfo?, viewModel: NewMusicViewModel) {
    val cover by produceState<Bitmap?>(null, file.id, info) { value = if (info?.hasCover == true || file.kind == NewFileKind.IMAGE) viewModel.coverOf(file) else null }
    val shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt)
    Box(Modifier.size(48.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val shown = cover
        if (shown == null) Icon(if (file.kind == NewFileKind.IMAGE) Icons.Outlined.Image else Icons.Outlined.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Image(shown.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Tool(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit) = AssistChip(
    onClick = onClick,
    label = { Text(stringResource(label)) },
    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
)

@Composable
private fun Notice(text: String, onClose: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 5, overflow = TextOverflow.Ellipsis)
    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
}

@Composable
private fun PlayerBar(player: NewMusicPlayer, playback: NewMusicPlayback, title: String) {
    var position by remember(playback.id) { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var length by remember(playback.id) { mutableLongStateOf(0L) }
    LaunchedEffect(playback, isDragging) {
        while (!isDragging) {
            length = player.durationMs
            position = if (length > 0) player.positionMs.toFloat() / length else 0f
            if (!playback.isPlaying && length > 0) break
            delay(250)
        }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Quiet(
                    if (playback.hasFailed) stringResource(R.string.new_music_cant_play)
                    else "${DurationFormatter.formatMs((position * length).toLong())} / ${DurationFormatter.formatMs(length)}"
                )
            }
            IconButton(onClick = player::previous, enabled = playback.hasPrevious) { Icon(Icons.Outlined.SkipPrevious, contentDescription = stringResource(R.string.previous)) }
            IconButton(onClick = player::toggle) {
                Icon(
                    if (playback.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = stringResource(if (playback.isPlaying) R.string.pause else R.string.play)
                )
            }
            IconButton(onClick = player::next, enabled = playback.hasNext) { Icon(Icons.Outlined.SkipNext, contentDescription = stringResource(R.string.next)) }
            IconButton(onClick = player::stop) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
        }
        Slider(
            value = position.coerceIn(0f, 1f),
            onValueChange = {
                isDragging = true
                position = it
            },
            onValueChangeFinished = {
                player.seekTo((position * length).toLong())
                isDragging = false
            },
            enabled = length > 0,
            modifier = Modifier.height(28.dp)
        )
    }
}

@Composable
private fun MoveStatus(move: NewMusicMove, onStop: () -> Unit, onClose: () -> Unit) {
    if (move.isRunning) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.new_music_moving, move.done, move.total), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { move.done.toFloat() / move.total }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            TextButton(onClick = onStop) { Text(stringResource(R.string.lyrics_upload_stop).uppercase()) }
        }
        return
    }
    val left = move.total - move.moved
    Notice(
        listOfNotNull(
            pluralStringResource(R.plurals.new_music_moved, move.moved, move.moved),
            if (left > 0) pluralStringResource(R.plurals.new_music_stayed, left, left) else null,
            move.error
        ).joinToString("\n"),
        onClose
    )
}
