package com.jehutyx.apps.xpidermetal.ui.tags

import androidx.compose.foundation.shape.CircleShape
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.destructiveColor
import com.jehutyx.apps.xpidermetal.ui.tags.TagEditorViewModel.Companion.MAX_PICTURES
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SuggestionChip
import androidx.compose.ui.focus.onFocusChanged
import com.jehutyx.apps.xpidermetal.core.util.TagCase
import java.nio.ByteBuffer
import coil.request.CachePolicy
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import com.jehutyx.apps.xpidermetal.data.tags.SongPicture
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.tags.CoverResult
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.ui.info.InfoScaffold
import com.jehutyx.apps.xpidermetal.ui.lyrics.SavingTagsDialog
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

@Composable
fun TagEditorScreen(viewModel: TagEditorViewModel, onBack: () -> Unit, onAuthorizeFolder: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val needsPermission by viewModel.needsPermission.collectAsStateWithLifecycle()
    // The system's own picker, so there is no need for a permission to see the photos
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::useLocalImage)
    }

    InfoScaffold(title = stringResource(R.string.tags_edit), onBack = onBack) {
        val track = state.track
        if (track == null) {
            if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth()) else Text(stringResource(R.string.tags_unreadable))
            return@InfoScaffold
        }
        if (needsPermission) {
            Text(
                text = stringResource(R.string.tags_needs_folder, track.folderPath),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onAuthorizeFolder, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.file_access_allow).uppercase())
            }
        }
        val canEdit = !needsPermission && state.working == null

        if (LocalAppMode.current.isAdvanced) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                SelectableChip(!state.isAdvanced, stringResource(R.string.tags_simple)) { viewModel.setAdvanced(false) }
                SelectableChip(state.isAdvanced, stringResource(R.string.tags_advanced)) { viewModel.setAdvanced(true) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Album, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                AsyncImage(
                    model = state.cover,
                    contentDescription = stringResource(R.string.cover_current),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CoverButton(Icons.Outlined.PhotoLibrary, R.string.cover_local, canEdit) {
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                CoverButton(Icons.Outlined.ImageSearch, R.string.cover_web, canEdit) { viewModel.openSearch() }
            }
        }
        if (state.albumTracks.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(state.isCoverForAlbum, enabled = canEdit, role = Role.Switch, onValueChange = viewModel::setCoverForAlbum)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cover_whole_album, state.albumTracks.size),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = state.isCoverForAlbum, onCheckedChange = null, enabled = canEdit)
            }
        }
        state.message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.isError) MaterialTheme.colorScheme.error else LocalXpiderTokens.current.badgeSyncedColor,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        if (state.isAdvanced) PictureList(state.pictures, canEdit, viewModel)

        Spacer(Modifier.height(8.dp))
        val suggests by viewModel.suggests.collectAsStateWithLifecycle()
        TextTools(suggests, state.isCompleting, canEdit, viewModel)
        var focused by remember { mutableStateOf<SongField?>(null) }
        SongField.entries.filter { state.isAdvanced || !it.isAdvanced }.forEach { field ->
            OutlinedTextField(
                value = state.fields[field].orEmpty(),
                onValueChange = { viewModel.setField(field, it) },
                label = { Text(stringResource(field.label)) },
                enabled = canEdit,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (field.isNumber) KeyboardType.Number else KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .onFocusChanged { if (it.isFocused) focused = field else if (focused == field) focused = null }
            )
            if (suggests && canEdit && focused == field) {
                val options = remember(state.fields) { viewModel.suggestionsFor(field, state.fields) }
                if (options.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(options) { option ->
                            SuggestionChip(onClick = { viewModel.accept(field, option) }, label = { Text(option, maxLines = 1) })
                        }
                    }
                }
            }
        }
        Button(
            onClick = viewModel::save,
            enabled = canEdit && state.canSave,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp)
        ) { Text(stringResource(R.string.save).uppercase()) }

        Text(
            text = track.fileName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
        )
        // With the names that are in the file, not those that are being written
        OutlinedButton(
            onClick = viewModel::rename,
            enabled = canEdit && state.changes.isEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.rename_file).uppercase())
        }
        Spacer(Modifier.imePadding())
    }

    state.working?.let { SavingTagsDialog(it, song = state.track?.title.orEmpty(), onBackground = onBack.takeIf { state.isSavingAlbum }) }
    state.search?.let { search ->
        CoverSearchSheet(search, onSearch = viewModel::search, onDismiss = viewModel::closeSearch, onAdd = viewModel::addWebPictures) {
            if (search.isForPictures) viewModel.toggleResult(it) else viewModel.useWebImage(it)
        }
    }
    state.lookup?.let { lookup ->
        SongLookupSheet(lookup, onSearch = viewModel::lookUp, onChoose = viewModel::useMatch, onDismiss = viewModel::closeLookup)
    }
}

/** What is done with all the texts at once. Nothing is written in the file until it is saved. */
@Composable
private fun TextTools(suggests: Boolean, isCompleting: Boolean, canEdit: Boolean, viewModel: TagEditorViewModel) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(suggests, role = Role.Switch, onValueChange = viewModel::setSuggests)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.tags_suggest), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.tags_suggest_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = suggests, onCheckedChange = null)
    }
    Column(modifier = Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CoverButton(
            Icons.Outlined.AutoFixHigh, if (isCompleting) R.string.tags_completing else R.string.tags_complete,
            canEdit && !isCompleting, viewModel::complete
        )
        CoverButton(Icons.Outlined.ManageSearch, R.string.tags_lookup, canEdit && !isCompleting, viewModel::openLookup)
        Box {
            CoverButton(Icons.Outlined.TextFields, R.string.tags_case, canEdit) { isMenuOpen = true }
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                TagCase.entries.forEach { case ->
                    DropdownMenuItem(
                        text = { Text(stringResource(case.label)) },
                        onClick = {
                            isMenuOpen = false
                            viewModel.changeCase(case)
                        }
                    )
                }
            }
        }
    }
}

/** Each one is written the way that it leaves the texts. */
private val TagCase.label: Int
    get() = when (this) {
        TagCase.WORDS -> R.string.tags_case_words
        TagCase.SENTENCE -> R.string.tags_case_sentence
        TagCase.UPPER -> R.string.tags_case_upper
        TagCase.LOWER -> R.string.tags_case_lower
    }

internal val SongField.label: Int
    get() = when (this) {
        SongField.TITLE -> R.string.info_title
        SongField.ARTIST -> R.string.info_artist
        SongField.ALBUM -> R.string.info_album
        SongField.ALBUM_ARTIST -> R.string.tags_album_artist
        SongField.YEAR -> R.string.info_year
        SongField.TRACK -> R.string.info_track_number
        SongField.GENRE -> R.string.info_genre
        SongField.DISC -> R.string.tags_disc
        SongField.COMPOSER -> R.string.tags_composer
        SongField.LYRICIST -> R.string.tags_lyricist
        SongField.LABEL -> R.string.tags_label
        SongField.BPM -> R.string.tags_bpm
        SongField.COMMENT -> R.string.tags_comment
    }

/** Every image inside the file, and what can be done with each one. */
@Composable
private fun PictureList(pictures: List<SongPicture>, canEdit: Boolean, viewModel: TagEditorViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICTURES)) { uris ->
        if (uris.isNotEmpty()) viewModel.addPictures(uris)
    }
    var removed by remember { mutableStateOf<SongPicture?>(null) }
    val shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt)
    Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.tags_images), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.tags_images_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(pictures) { index, picture ->
                Column(modifier = Modifier.width(120.dp)) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(ByteBuffer.wrap(picture.image.bytes))
                            // They have no address by which to tell one from another
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .build(),
                        contentDescription = stringResource(R.string.tags_image_position, index + 1, pictures.size),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(120.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Row {
                        IconButton(onClick = { viewModel.useAsCover(picture) }, enabled = canEdit && index > 0) {
                            Icon(
                                if (index == 0) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = stringResource(if (index == 0) R.string.cover_current else R.string.tags_image_cover)
                            )
                        }
                        IconButton(onClick = { removed = picture }, enabled = canEdit) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.tags_image_remove))
                        }
                    }
                }
            }
        }
        CoverButton(Icons.Outlined.AddPhotoAlternate, R.string.tags_image_add, canEdit) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        CoverButton(Icons.Outlined.ImageSearch, R.string.tags_images_web, canEdit) { viewModel.openSearch(isForPictures = true) }
    }
    removed?.let { picture ->
        AlertDialog(
            onDismissRequest = { removed = null },
            title = { Text(stringResource(R.string.tags_image_remove)) },
            text = { Text(stringResource(R.string.tags_image_remove_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    removed = null
                    viewModel.removePicture(picture)
                }) { Text(stringResource(R.string.birthday_remove), color = destructiveColor()) }
            },
            dismissButton = { TextButton(onClick = { removed = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun CoverButton(icon: ImageVector, label: Int, isEnabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = isEnabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label).uppercase())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoverSearchSheet(
    search: CoverSearch,
    onSearch: (artist: String, album: String) -> Unit,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onChoose: (CoverResult) -> Unit
) {
    var artist by remember { mutableStateOf(search.artist) }
    var album by remember { mutableStateOf(search.album) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(stringResource(if (search.isForPictures) R.string.tags_images_web_title else R.string.cover_search_title), style = MaterialTheme.typography.titleLarge)
            Text(
                text = if (search.isForPictures) stringResource(R.string.tags_images_web_hint, MAX_PICTURES)
                else stringResource(R.string.cover_search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                val keyboard = KeyboardOptions(imeAction = ImeAction.Search)
                val actions = KeyboardActions(onSearch = { onSearch(artist, album) })
                OutlinedTextField(
                    artist, { artist = it }, label = { Text(stringResource(R.string.info_artist)) }, singleLine = true,
                    keyboardOptions = keyboard, keyboardActions = actions, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    album, { album = it }, label = { Text(stringResource(R.string.info_album)) }, singleLine = true,
                    keyboardOptions = keyboard, keyboardActions = actions, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onSearch(artist, album) }) {
                    Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cover_web))
                }
            }
            val results = search.results
            when {
                results == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 24.dp))
                results.isEmpty() -> Text(
                    text = stringResource(if (search.hasFailed) R.string.cover_search_failed else R.string.cover_search_empty),
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(140.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
            ) {
                items(results.orEmpty(), key = { it.imageUrl }) { result ->
                    CoverOption(result, isSelected = if (search.isForPictures) result in search.selected else null) { onChoose(result) }
                }
            }
            if (search.isForPictures) {
                val count = search.selected.size
                Button(
                    onClick = onAdd,
                    enabled = count > 0,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 48.dp)
                ) {
                    Text((if (count == 0) stringResource(R.string.tags_image_add) else pluralStringResource(R.plurals.tags_images_add, count, count)).uppercase())
                }
            }
        }
    }
}

@Composable
private fun CoverOption(
    result: CoverResult,
    /** Null if only one can be chosen. */
    isSelected: Boolean?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt)
    Column(
        modifier = Modifier.clip(shape).clickable(onClick = onClick)
            .then(if (isSelected == null) Modifier else Modifier.semantics { selected = isSelected })
    ) {
        Box {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(result.thumbnailUrl)
                    .addHeader("User-Agent", HttpHeaders.APP_USER_AGENT)
                    .crossfade(true)
                    .build(),
                contentDescription = if (isSelected == null) stringResource(R.string.cover_use, result.album) else result.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(if (isSelected == true) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            )
            if (isSelected == true) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
        }
        Text(result.album, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(
            text = "${result.artist} · ${result.source}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
