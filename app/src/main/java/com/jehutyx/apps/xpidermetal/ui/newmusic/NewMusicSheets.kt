package com.jehutyx.apps.xpidermetal.ui.newmusic

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.core.util.FileNamePattern
import com.jehutyx.apps.xpidermetal.core.util.FileNameTags
import com.jehutyx.apps.xpidermetal.core.util.FolderPattern
import com.jehutyx.apps.xpidermetal.core.util.MoveLayout
import com.jehutyx.apps.xpidermetal.core.util.MoveProblem
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewFileKind
import com.jehutyx.apps.xpidermetal.core.util.NewFolder
import com.jehutyx.apps.xpidermetal.core.util.NewMusic
import com.jehutyx.apps.xpidermetal.core.util.SongClue
import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.core.util.TakenChoice
import com.jehutyx.apps.xpidermetal.data.newmusic.TrashItem
import com.jehutyx.apps.xpidermetal.data.newmusic.Unpacking
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.tags.CoverSearch
import com.jehutyx.apps.xpidermetal.ui.tags.CoverSearchSheet
import com.jehutyx.apps.xpidermetal.ui.tags.PatternField
import com.jehutyx.apps.xpidermetal.ui.tags.SongLookup
import com.jehutyx.apps.xpidermetal.ui.tags.SongLookupSheet
import com.jehutyx.apps.xpidermetal.ui.tags.label
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One that takes the whole screen, with its buttons always at hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TallSheet(title: String, onDismiss: () -> Unit, buttons: @Composable RowScope.() -> Unit, content: @Composable () -> Unit) {
    val space = LocalXpiderTokens.current.spaceMd
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight().imePadding().navigationBarsPadding().padding(horizontal = space)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp))
            Box(Modifier.weight(1f)) { content() }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

@Composable
internal fun NameDialog(@StringRes title: Int, name: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onDone(text) }, enabled = text.isNotBlank() && text != name) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Goes through the folders that the app can change. */
@Composable
internal fun FolderPicker(
    viewModel: NewMusicViewModel, @StringRes title: Int, onAllowFiles: () -> Unit, onChooseFolder: () -> Unit, onDismiss: () -> Unit, onChoose: (FolderPlace) -> Unit
) {
    val authorized by viewModel.authorized.collectAsStateWithLifecycle()
    val hasFullAccess by viewModel.hasFullAccess.collectAsStateWithLifecycle()
    var place by remember { mutableStateOf<FolderPlace?>(null) }
    var folders by remember { mutableStateOf<List<FolderPlace>?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var isNaming by remember { mutableStateOf(false) }
    var hasFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(place, authorized, hasFullAccess, version) {
        folders = null
        folders = place?.let { viewModel.foldersIn(it) }.also { hasFailed = place != null && it == null } ?: if (place == null) viewModel.places() else emptyList()
    }
    TallSheet(
        title = stringResource(title),
        onDismiss = onDismiss,
        buttons = {
            val current = place
            if (current == null) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            } else {
                OutlinedButton(onClick = { isNaming = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.new_music_new_folder).uppercase(), maxLines = 1) }
                Button(onClick = { onChoose(current) }, enabled = !hasFailed, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.new_music_use).uppercase(), maxLines = 1) }
            }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val current = place
                    if (current != null) {
                        PlaceRow(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.new_music_up), current.path) { place = current.parent }
                    } else {
                        if (!hasFullAccess) {
                            Quiet(stringResource(R.string.new_music_needs_access))
                            Button(onClick = onAllowFiles, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.file_access_allow).uppercase()) }
                            OutlinedButton(onClick = onChooseFolder, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.new_music_authorize).uppercase()) }
                        }
                    }
                    if (folders == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (hasFailed) Text(stringResource(R.string.new_music_unreachable))
                    else if (current != null && folders?.isEmpty() == true) Quiet(stringResource(R.string.new_music_no_folders))
                }
            }
            items(folders.orEmpty(), key = { it.treeUri + it.path }) { folder ->
                PlaceRow(Icons.Outlined.Folder, folder.name, if (place == null) stringResource(if (folder.isOnCard) R.string.new_music_card else R.string.new_music_phone) else null) { place = folder }
            }
        }
    }
    if (isNaming) {
        NameDialog(R.string.new_music_new_folder, "", onDismiss = { isNaming = false }) { name ->
            isNaming = false
            val current = place ?: return@NameDialog
            scope.launch {
                val created = viewModel.createFolder(current, name)
                if (created != null) place = created else version++
            }
        }
    }
}

@Composable
internal fun PlaceRow(icon: ImageVector, name: String, detail: String?, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).then(modifier).heightIn(min = 52.dp).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.padding(start = 16.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        detail?.let { Quiet(it) }
    }
}

/** The compressed files of a folder and of those inside, to choose which ones to unpack. */
@Composable
internal fun ArchivesSheet(archives: List<NewFile>, onDismiss: () -> Unit, onUnpack: (List<NewFile>) -> Unit) {
    var left by remember { mutableStateOf(emptySet<String>()) }
    val chosen = archives.filter { it.id !in left }
    TallSheet(
        title = stringResource(R.string.new_music_archives_title),
        onDismiss = onDismiss,
        buttons = {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            Button(onClick = { onUnpack(chosen) }, enabled = chosen.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.new_music_unpack_count, chosen.size).uppercase(), maxLines = 1)
            }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Quiet(stringResource(R.string.new_music_archives_note))
                CheckRow(stringResource(R.string.select_all), null, isChecked = chosen.size == archives.size) {
                    left = if (chosen.size == archives.size) archives.mapTo(HashSet()) { it.id } else emptySet()
                }
                HorizontalDivider()
            }
            items(archives, key = { it.id }) { file ->
                CheckRow(file.name, file.folder.ifEmpty { null }, isChecked = file.id !in left) { left = if (file.id in left) left - file.id else left + file.id }
            }
        }
    }
}

@Composable
private fun CheckRow(name: String, detail: String?, isChecked: Boolean, onToggle: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().toggleable(isChecked, role = Role.Checkbox) { onToggle() }.heightIn(min = 52.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Checkbox(checked = isChecked, onCheckedChange = null)
    Column(Modifier.padding(start = 16.dp)) {
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        detail?.let { Quiet(it) }
    }
}

/** What was done and, for the archives that were unpacked, what to do with them. Closing it leaves them there. */
@Composable
internal fun UnpackedDialog(unpacking: Unpacking, viewModel: NewMusicViewModel) {
    val count = unpacking.unpacked.size
    AlertDialog(
        onDismissRequest = viewModel::forgetUnpacking,
        title = { Text(if (count == 0) stringResource(R.string.new_music_not_unpacked) else pluralStringResource(R.plurals.new_music_unpacked, count, count)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                unpacking.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                unpacking.items.forEach { UnpackRow(it, "") }
                if (count > 0) {
                    Text(pluralStringResource(R.plurals.new_music_archives_ask, count, count))
                    Button(onClick = { viewModel.finishUnpacking(toTrash = true) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.new_music_to_trash).uppercase()) }
                    OutlinedButton(onClick = { viewModel.finishUnpacking(toTrash = null) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.new_music_keep).uppercase()) }
                    TextButton(onClick = { viewModel.finishUnpacking(toTrash = false) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.new_music_delete_forever).uppercase(), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { if (count == 0) TextButton(onClick = viewModel::forgetUnpacking) { Text(stringResource(R.string.close)) } }
    )
}

/** Only what the user touches is written. */
@Composable
internal fun TagsSheet(viewModel: NewMusicViewModel, state: NewMusicUiState, onDismiss: () -> Unit) {
    val songs = remember { state.chosenSongs }
    val changed = remember { mutableStateMapOf<SongField, String>() }
    var cover by remember { mutableStateOf<CoverImage?>(null) }
    val scope = rememberCoroutineScope()
    /** The image of the folder that is the cover now, if it is one of them. */
    var chosenImage by remember { mutableStateOf<NewFile?>(null) }
    var isGettingCover by remember { mutableStateOf(false) }
    var hasCoverFailed by remember { mutableStateOf(false) }
    fun setCover(from: NewFile? = null, get: suspend () -> CoverImage?) {
        if (isGettingCover) return
        isGettingCover = true
        hasCoverFailed = false
        scope.launch {
            val image = get()
            if (image != null) {
                cover = image
                chosenImage = from
            }
            hasCoverFailed = image == null
            isGettingCover = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) setCover { viewModel.readImage(uri) }
    }
    val images = remember { state.imagesOf(songs) }
    var isAdvanced by remember { mutableStateOf(false) }
    var coverSearch by remember { mutableStateOf<CoverSearch?>(null) }
    var lookup by remember { mutableStateOf<SongLookup?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    fun shared(field: SongField): String? = songs.map { state.infos[it.id]?.text(field).orEmpty() }.distinct().singleOrNull()
    fun now(field: SongField): String = changed[field] ?: shared(field).orEmpty()
    fun searchCovers(artist: String, album: String) {
        job?.cancel()
        coverSearch = CoverSearch(artist, album)
        if (artist.isBlank() && album.isBlank()) {
            coverSearch = CoverSearch(artist, album, results = emptyList())
            return
        }
        job = scope.launch {
            val results = viewModel.searchCovers(artist, album)
            coverSearch = coverSearch?.copy(results = results.orEmpty(), hasFailed = results == null)
        }
    }
    fun lookUp(artist: String, title: String) {
        job?.cancel()
        val isReady = artist.isNotBlank() && title.isNotBlank()
        lookup = SongLookup(artist.trim(), title.trim(), isWorking = isReady)
        if (!isReady) return
        job = scope.launch {
            val results = viewModel.searchSongs(artist, title, state.infos[songs.first().id]?.durationMs ?: 0L)
            lookup = lookup?.copy(results = results.orEmpty(), isWorking = false, hasFailed = results == null)
        }
    }
    fun use(match: SongMatch) {
        job?.cancel()
        lookup = lookup?.copy(isWorking = true)
        job = scope.launch {
            val found = viewModel.details(match)
            found.allFields().filter { (field, value) ->
                // Of several songs, only what all of an album has
                (songs.size == 1 || field in OF_ALBUM) && !SongMatch.isLessExact(field, value, now(field).ifBlank { null })
            }.forEach { (field, value) -> if (value == shared(field)) changed.remove(field) else changed[field] = value }
            if (found.allFields().keys.any { it.isAdvanced }) isAdvanced = true
            lookup = null
            // Only if there is none: changing it is for the user to say
            if (cover == null && songs.none { state.infos[it.id]?.hasCover == true } && found.coverUrl.isNotBlank()) {
                setCover { viewModel.downloadCover(found.coverUrl, found.thumbnailUrl) }
            }
        }
    }
    val simple = listOf(SongField.ARTIST, SongField.ALBUM, SongField.ALBUM_ARTIST, SongField.YEAR, SongField.GENRE)
    val fields = if (isAdvanced) simple + SongField.entries.filter { it.isAdvanced } else simple
    TallSheet(
        title = pluralStringResource(R.plurals.new_music_tags_of, songs.size, songs.size),
        onDismiss = onDismiss,
        buttons = {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            Button(
                onClick = {
                    viewModel.writeTags(changed.toMap(), cover)
                    onDismiss()
                },
                enabled = (changed.isNotEmpty() || cover != null) && !isGettingCover,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.save).uppercase()) }
        }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Quiet(stringResource(R.string.new_music_tags_note))
            OutlinedButton(
                onClick = {
                    // Of several songs, the first one says which album it is
                    val first = state.infos[songs.first().id]
                    val clue = SongClue.of(first?.tags.orEmpty(), songs.first().name, songs.first().folder, first?.durationMs ?: 0L)
                    lookUp(now(SongField.ARTIST).ifBlank { clue.artists.firstOrNull().orEmpty() }, if (songs.size == 1) now(SongField.TITLE).ifBlank { clue.title } else clue.title)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.new_music_lookup).uppercase(), modifier = Modifier.padding(start = 8.dp))
            }
            if (songs.size > 1) Quiet(stringResource(R.string.new_music_lookup_several))
            // The title and the number are of a single song
            (if (songs.size == 1) listOf(SongField.TITLE, SongField.TRACK) + fields else fields).forEach { field ->
                val shared = shared(field)
                OutlinedTextField(
                    value = changed[field] ?: shared.orEmpty(),
                    onValueChange = { text -> if (text == shared) changed.remove(field) else changed[field] = text },
                    label = { Text(stringResource(field.label)) },
                    supportingText = when {
                        changed[field]?.isBlank() == true -> ({ Text(stringResource(R.string.new_music_will_remove)) })
                        shared == null && field !in changed -> ({ Text(stringResource(R.string.new_music_several)) })
                        else -> null
                    },
                    singleLine = field != SongField.COMMENT,
                    maxLines = 4,
                    keyboardOptions = if (field.isNumber) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(Modifier.fillMaxWidth().toggleable(isAdvanced, role = Role.Switch) { isAdvanced = it }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.new_music_all_tags), modifier = Modifier.weight(1f))
                Switch(checked = isAdvanced, onCheckedChange = null)
            }
            HorizontalDivider()
            Text(stringResource(R.string.missing_cover), style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val image = cover
                val shown by produceState<Bitmap?>(null, image) {
                    value = if (image == null) viewModel.coverOf(songs.first()) else withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size) }
                }
                shown?.let { Image(it.asImageBitmap(), contentDescription = stringResource(R.string.missing_cover), contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(8.dp))) }
                Column(Modifier.weight(1f)) {
                    Quiet(
                        when {
                            image != null -> stringResource(R.string.new_music_cover_new, image.width, image.height)
                            shown != null -> stringResource(if (songs.size == 1) R.string.new_music_cover_now else R.string.new_music_cover_first)
                            else -> stringResource(R.string.new_music_cover_none)
                        }
                    )
                    if (image != null) TextButton(onClick = {
                        cover = null
                        chosenImage = null
                    }) { Text(stringResource(R.string.new_music_cover_undo)) }
                }
            }
            if (isGettingCover) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (hasCoverFailed) Text(stringResource(R.string.cover_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (images.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.new_music_folder_images, images.size, images.size), style = MaterialTheme.typography.bodyMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(images, key = { it.id }) { file ->
                        FolderImage(file, isChosen = file == chosenImage, viewModel) {
                            if (file == chosenImage) {
                                cover = null
                                chosenImage = null
                            } else setCover(file) { viewModel.imageOf(file) }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.new_music_cover_gallery).uppercase(), maxLines = 1)
                }
                OutlinedButton(onClick = { searchCovers(now(SongField.ALBUM_ARTIST).ifBlank { now(SongField.ARTIST) }, now(SongField.ALBUM)) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cover_web).uppercase(), maxLines = 1)
                }
            }
        }
    }
    coverSearch?.let { search ->
        CoverSearchSheet(search, onSearch = ::searchCovers, onDismiss = {
            job?.cancel()
            coverSearch = null
        }, onAdd = {}) { result ->
            coverSearch = null
            setCover { viewModel.downloadCover(result.imageUrl, result.thumbnailUrl) }
        }
    }
    lookup?.let {
        SongLookupSheet(it, onSearch = ::lookUp, onChoose = ::use, onDismiss = {
            job?.cancel()
            lookup = null
        })
    }
}

/** What all the songs of an album have the same. */
private val OF_ALBUM = setOf(SongField.ARTIST, SongField.ALBUM, SongField.ALBUM_ARTIST, SongField.YEAR, SongField.GENRE, SongField.LABEL)

/** One of the images that came with the songs. It is only the cover if the user touches it. */
@Composable
private fun FolderImage(file: NewFile, isChosen: Boolean, viewModel: NewMusicViewModel, onClick: () -> Unit) {
    val picture by produceState<Bitmap?>(null, file.id) { value = viewModel.coverOf(file) }
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.width(104.dp).clip(shape).selectable(isChosen, role = Role.RadioButton, onClick = onClick)) {
        Box(
            Modifier.size(104.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (isChosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
        ) {
            picture?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (isChosen) {
                Icon(
                    Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
        }
        Text(file.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 4.dp))
    }
}

@Composable
internal fun FromNamesSheet(viewModel: NewMusicViewModel, state: NewMusicUiState, onDismiss: () -> Unit) {
    val naming by viewModel.naming.collectAsStateWithLifecycle()
    val saved = naming ?: return
    val pattern = saved.readPattern
    val replaces = saved.replacesTags
    val changes = remember(pattern, replaces, state.infos) { viewModel.tagsFromNames(pattern, replaces) }
    val count = changes.count { it.value.isNotEmpty() }
    TallSheet(
        title = stringResource(R.string.new_music_from_name),
        onDismiss = onDismiss,
        buttons = {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            Button(
                onClick = {
                    viewModel.writeEach(changes)
                    onDismiss()
                },
                enabled = count > 0,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.missing_save, count).uppercase(), maxLines = 1) }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Quiet(stringResource(R.string.new_music_from_name_note))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectableChip(pattern == null, stringResource(R.string.new_music_automatic)) { viewModel.saveNaming { it.copy(readPattern = null) } }
                        FileNameTags.PATTERNS.forEach { example -> SelectableChip(pattern == example, example) { viewModel.saveNaming { it.copy(readPattern = example) } } }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.new_music_replace_tags), modifier = Modifier.weight(1f))
                        Switch(checked = replaces, onCheckedChange = { isOn -> viewModel.saveNaming { it.copy(replacesTags = isOn) } })
                    }
                }
            }
            items(changes.entries.toList(), key = { it.key.id }) { (song, fields) ->
                val lines = fields.map { (field, value) -> "${stringResource(field.label)}: $value" }
                Preview(song.name, lines.joinToString(" · ").ifEmpty { stringResource(R.string.new_music_nothing_new) }, isQuiet = fields.isEmpty())
            }
        }
    }
}

/** The name of a folder, which can be made from what its songs have in common and have other folders above. */
@Composable
internal fun FolderNameSheet(viewModel: NewMusicViewModel, state: NewMusicUiState, folder: NewFolder, onDismiss: () -> Unit) {
    // Without songs there is nothing to make it from
    val hasSongs = remember { state.content.songs.any { NewMusic.isIn(it.folder, folder.path) } }
    val naming by viewModel.naming.collectAsStateWithLifecycle()
    val saved = naming ?: return
    var pattern by remember { mutableStateOf(if (hasSongs) saved.folderPattern else folder.name) }
    KeepPattern(pattern) { chosen ->
        // A name as it is only suits this folder
        if (FolderPattern.isValid(chosen) && FolderPattern.tokensIn(chosen).isNotEmpty()) viewModel.saveNaming { it.copy(folderPattern = chosen) }
    }
    val values = remember(state.infos) { state.commonIn(folder) }
    val usesTokens = FolderPattern.tokensIn(pattern).isNotEmpty()
    val target = remember(pattern, values) {
        FolderPattern.folders(pattern, values.orEmpty()).takeIf { it.isNotEmpty() && FolderPattern.isValid(pattern) }?.let { FolderPattern.target(folder.parent, it) }
    }
    val missing = if (values == null) emptyList() else FolderPattern.tokensIn(pattern).filter { it !in values }
    TallSheet(
        title = stringResource(R.string.new_music_rename_folder),
        onDismiss = onDismiss,
        buttons = {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            Button(
                onClick = {
                    viewModel.rename(folder, pattern, values.orEmpty())
                    onDismiss()
                },
                enabled = target != null && target != folder.path && (values != null || !usesTokens),
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.new_music_rename).uppercase(), maxLines = 1) }
        }
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Quiet(stringResource(R.string.new_music_folder_note))
            PatternField(
                pattern = pattern,
                tokens = FolderPattern.TOKENS.map { it.code to it.code } + (stringResource(R.string.new_music_folder_separator) to FolderPattern.SEPARATOR),
                // The name of now too, to change only a part of it
                examples = FolderPattern.EXAMPLES + folder.name,
                isValid = FolderPattern::isValid,
                resultOf = { example -> FolderPattern.folders(example, values.orEmpty()).joinToString("/").ifEmpty { null } }
            ) { pattern = it }
            if (!FolderPattern.isValid(pattern)) Text(stringResource(R.string.new_music_folder_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text(stringResource(R.string.new_music_folder_common), style = MaterialTheme.typography.titleSmall)
            if (values == null) {
                Quiet(stringResource(R.string.new_music_reading))
            } else {
                FolderPattern.TOKENS.forEach { token -> Quiet("${token.code} = ${values[token] ?: stringResource(R.string.new_music_folder_nothing)}") }
            }
            if (missing.isNotEmpty()) {
                Text(
                    stringResource(R.string.new_music_folder_missing, missing.joinToString(", ") { it.code }),
                    style = MaterialTheme.typography.bodySmall, color = LocalXpiderTokens.current.badgePlainColor
                )
            }
            HorizontalDivider()
            target?.let { path ->
                val names = listOfNotNull(state.place?.name) + NewMusic.segments(path)
                names.forEachIndexed { depth, name ->
                    Row(Modifier.padding(start = (depth * 16).dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** Not with each letter that is written, but also when its sheet is closed. */
@Composable
private fun KeepPattern(pattern: String, onKeep: (String) -> Unit) {
    val current by rememberUpdatedState(pattern)
    val keep by rememberUpdatedState(onKeep)
    val first = remember { pattern }
    DisposableEffect(Unit) { onDispose { if (current != first) keep(current) } }
}

@Composable
private fun Preview(before: String, after: String, isQuiet: Boolean = false) = Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Quiet(before)
    Text(after, style = MaterialTheme.typography.bodyMedium, color = if (isQuiet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun RenameSheet(viewModel: NewMusicViewModel, state: NewMusicUiState, onDismiss: () -> Unit) {
    val naming by viewModel.naming.collectAsStateWithLifecycle()
    val saved = naming ?: return
    var pattern by remember { mutableStateOf(saved.filePattern) }
    KeepPattern(pattern) { chosen -> if (FileNamePattern.isValid(chosen)) viewModel.saveNaming { it.copy(filePattern = chosen) } }
    val names = remember(pattern, state.infos) { viewModel.namesFor(pattern) }
    val count = names.count { it.problem == null }
    TallSheet(
        title = stringResource(R.string.rename_files),
        onDismiss = onDismiss,
        buttons = {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            Button(
                onClick = {
                    viewModel.renameAll(pattern, names)
                    onDismiss()
                },
                enabled = count > 0,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.rename_start, count).uppercase(), maxLines = 1) }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PatternField(pattern, resultOf = { example -> viewModel.exampleOf(example) }) { pattern = it }
                    if (!FileNamePattern.isValid(pattern)) Text(stringResource(R.string.rename_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            items(names, key = { it.file.id }) { change ->
                val problem = when (change.problem) {
                    MoveProblem.UNCHANGED -> R.string.organize_same
                    MoveProblem.NAME_TAKEN -> R.string.organize_name_taken
                    MoveProblem.MISSING_TAGS -> R.string.organize_missing_tags
                    null -> null
                }
                Preview(change.file.name, problem?.let { stringResource(it) } ?: "→ ${change.name}", isQuiet = problem != null)
            }
        }
    }
}

/** Nothing is written until the user has seen what was found. */
@Composable
internal fun OnlineSheet(viewModel: NewMusicViewModel, state: NewMusicUiState, onDismiss: () -> Unit) {
    val songs = remember { viewModel.incomplete() }
    // The doubtful ones have to be chosen by hand
    val chosen = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(Unit) { viewModel.search() }
    val ids = songs.filter { song -> state.found[song.id]?.info?.let { chosen[song.id] ?: it.isSure } == true }.mapTo(HashSet()) { it.id }
    val isSearching = state.work == NewMusicWork.SEARCHING
    TallSheet(
        title = stringResource(R.string.new_music_online),
        onDismiss = onDismiss,
        buttons = {
            OutlinedButton(onClick = if (isSearching) viewModel::stopSearch else onDismiss, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (isSearching) R.string.lyrics_upload_stop else R.string.cancel).uppercase())
            }
            Button(
                onClick = {
                    viewModel.writeFound(ids)
                    onDismiss()
                },
                enabled = !isSearching && ids.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.missing_save, ids.size).uppercase(), maxLines = 1) }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                if (songs.isEmpty()) Text(stringResource(R.string.new_music_complete))
                if (isSearching) {
                    Text(stringResource(R.string.missing_searching, state.done, state.total), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { state.done.toFloat() / state.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                }
            }
            items(songs, key = { it.id }) { song ->
                val search = state.found[song.id]
                val info = search?.info
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = info != null) { chosen[song.id] = song.id !in ids }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = song.id in ids, onCheckedChange = { chosen[song.id] = it }, enabled = info != null)
                    WebPicture(listOfNotNull(info?.thumbnailUrl), Icons.Outlined.MusicNote, RoundedCornerShape(8.dp), Modifier.size(48.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(song.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val missing = state.infos[song.id]?.missing.orEmpty()
                        Quiet(stringResource(R.string.missing_of, missing.map { nameOf(it) }.joinToString(", ").lowercase()))
                        if (info != null) {
                            val what = info.infos.map { kind -> listOfNotNull(nameOf(kind).lowercase(), kind.field?.let(info.fields::get)).joinToString(" ") }.joinToString(", ")
                            Text(
                                if (info.isSure) stringResource(R.string.missing_found, what) else stringResource(R.string.missing_maybe, info.title, info.artist, what),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (info.isSure) MaterialTheme.colorScheme.primary else LocalXpiderTokens.current.signal
                            )
                        } else if (search != null) {
                            Quiet(stringResource(if (search.hasFailed) R.string.missing_offline else R.string.missing_not_found))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrashSheet(items: List<TrashItem>, viewModel: NewMusicViewModel) {
    var isEmptying by remember { mutableStateOf(false) }
    TallSheet(
        title = stringResource(R.string.new_music_trash),
        onDismiss = viewModel::closeTrash,
        buttons = {
            OutlinedButton(onClick = { isEmptying = true }, enabled = items.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(stringResource(R.string.new_music_empty_trash).uppercase(), maxLines = 1) }
            Button(onClick = { viewModel.restore(items) }, enabled = items.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(stringResource(R.string.new_music_restore_all).uppercase(), maxLines = 1) }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { Quiet(stringResource(if (items.isEmpty()) R.string.new_music_trash_empty else R.string.new_music_trash_note)) }
            items(items, key = { it.stamp }) { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icon = if (item.isFolder) Icons.Outlined.Folder else when (NewFileKind.of(item.name)) {
                        NewFileKind.SONG -> Icons.Outlined.MusicNote
                        NewFileKind.ARCHIVE, NewFileKind.ARCHIVE_PART -> Icons.Outlined.FolderZip
                        else -> Icons.Outlined.Description
                    }
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val songs = if (item.isFolder) pluralStringResource(R.plurals.songs, item.songs, item.songs) else null
                        listOfNotNull(item.folder.ifEmpty { null }, songs).joinToString(" · ").ifEmpty { null }?.let { Quiet(it) }
                    }
                    TextButton(onClick = { viewModel.restore(listOf(item)) }) { Text(stringResource(R.string.new_music_restore)) }
                }
            }
        }
    }
    if (isEmptying) {
        AlertDialog(
            onDismissRequest = { isEmptying = false },
            title = { Text(stringResource(R.string.new_music_empty_trash)) },
            text = {
                val songs = items.sumOf { it.songs }
                Text(if (songs == 0) stringResource(R.string.new_music_empty_trash_no_songs) else pluralStringResource(R.plurals.new_music_empty_trash_desc, songs, songs))
            },
            confirmButton = {
                TextButton(onClick = {
                    isEmptying = false
                    viewModel.emptyTrash()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { isEmptying = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@get:StringRes
private val TakenChoice.label: Int
    get() = when (this) {
        TakenChoice.SKIP -> R.string.new_music_skip
        TakenChoice.REPLACE -> R.string.new_music_replace
        TakenChoice.KEEP_BOTH -> R.string.new_music_keep_both
    }

@Composable
internal fun MoveSheet(viewModel: NewMusicViewModel, review: MoveReview, onChangeDestination: () -> Unit) {
    val plan = review.plan
    TallSheet(
        title = stringResource(R.string.new_music_move_to),
        onDismiss = viewModel::closeReview,
        buttons = {
            OutlinedButton(onClick = viewModel::closeReview, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
            Button(onClick = viewModel::startMove, enabled = review.error == null && review.count > 0, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.new_music_move, review.count).uppercase(), maxLines = 1)
            }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlaceRow(Icons.Outlined.Folder, review.destination.path, stringResource(if (review.destination.isOnCard) R.string.new_music_card else R.string.new_music_phone), onClick = onChangeDestination)
                    OutlinedButton(onClick = onChangeDestination) { Text(stringResource(R.string.new_music_change_destination).uppercase()) }
                    MoveLayout.entries.forEach { layout ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.reviewMove(review.destination, layout) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = review.layout == layout, onClick = { viewModel.reviewMove(review.destination, layout) })
                            Text(stringResource(if (layout == MoveLayout.ARTIST_ALBUM) R.string.new_music_by_album else R.string.new_music_as_is))
                        }
                    }
                    when {
                        review.error != null -> Text(review.error, color = MaterialTheme.colorScheme.error)
                        plan == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        else -> Quiet(stringResource(R.string.new_music_move_note))
                    }
                    if (plan != null && plan.missingTags.isNotEmpty()) {
                        Text(pluralStringResource(R.plurals.new_music_without_tags, plan.missingTags.size, plan.missingTags.size), color = LocalXpiderTokens.current.badgePlainColor)
                    }
                    if (plan != null && plan.clashing.isNotEmpty()) {
                        Text(pluralStringResource(R.plurals.new_music_clashing, plan.clashing.size, plan.clashing.size), color = LocalXpiderTokens.current.badgePlainColor)
                    }
                    if (review.taken.isNotEmpty()) {
                        Text(
                            pluralStringResource(R.plurals.new_music_taken, review.taken.size, review.taken.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Quiet(stringResource(R.string.new_music_taken_note))
                        if (review.taken.size > 1) {
                            Choices(review.taken.map(review::choiceOf).distinct().singleOrNull(), stringResource(R.string.new_music_all), viewModel::chooseAll)
                        }
                    }
                }
            }
            val moves = plan?.moves.orEmpty()
            items(moves.filter { it.file.id in review.taken }, key = { it.file.id }) { move ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Preview(move.file.path, "→ ${move.folder.ifEmpty { review.destination.name }}/")
                    Choices(review.choiceOf(move.file.id), null) { viewModel.choose(move.file.id, it) }
                }
            }
            items(moves.filter { it.file.id !in review.taken }, key = { it.file.id }) { move -> Preview(move.file.path, "→ ${move.folder.ifEmpty { review.destination.name }}/") }
            items(plan?.missingTags.orEmpty(), key = { it.id }) { Preview(it.path, stringResource(R.string.organize_missing_tags), isQuiet = true) }
            items(plan?.clashing.orEmpty(), key = { it.id }) { Preview(it.path, stringResource(R.string.organize_name_taken), isQuiet = true) }
        }
    }
}

@Composable
private fun Choices(selected: TakenChoice?, title: String?, onChoose: (TakenChoice) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    title?.let { Text(it) }
    TakenChoice.entries.forEach { choice -> SelectableChip(selected == choice, stringResource(choice.label)) { onChoose(choice) } }
}
