package com.xpidermetal.app.ui.tags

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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.xpidermetal.app.R
import com.xpidermetal.app.data.lyrics.HttpHeaders
import com.xpidermetal.app.data.tags.CoverResult
import com.xpidermetal.app.data.tags.SongField
import com.xpidermetal.app.ui.info.InfoScaffold
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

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
                Text(stringResource(R.string.settings_saf_add).uppercase())
            }
        }
        val canEdit = !needsPermission && state.working == null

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
                CoverButton(Icons.Outlined.ImageSearch, R.string.cover_web, canEdit, viewModel::openSearch)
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
        state.working?.let {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 8.dp))
        }
        state.message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.isError) MaterialTheme.colorScheme.error else LocalXpiderTokens.current.badgeSyncedColor,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(8.dp))
        SongField.entries.forEach { field ->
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
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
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

    state.search?.let { search ->
        CoverSearchSheet(search, onSearch = viewModel::search, onChoose = viewModel::useWebImage, onDismiss = viewModel::closeSearch)
    }
}

private val SongField.label: Int
    get() = when (this) {
        SongField.TITLE -> R.string.info_title
        SongField.ARTIST -> R.string.info_artist
        SongField.ALBUM -> R.string.info_album
        SongField.ALBUM_ARTIST -> R.string.tags_album_artist
        SongField.YEAR -> R.string.info_year
        SongField.TRACK -> R.string.info_track_number
        SongField.GENRE -> R.string.info_genre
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
private fun CoverSearchSheet(
    search: CoverSearch,
    onSearch: (artist: String, album: String) -> Unit,
    onChoose: (CoverResult) -> Unit,
    onDismiss: () -> Unit
) {
    var artist by remember { mutableStateOf(search.artist) }
    var album by remember { mutableStateOf(search.album) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.cover_search_title), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(R.string.cover_search_hint),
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
                modifier = Modifier.fillMaxWidth()
            ) {
                items(results.orEmpty(), key = { it.imageUrl }) { CoverOption(it) { onChoose(it) } }
            }
        }
    }
}

@Composable
private fun CoverOption(result: CoverResult, onClick: () -> Unit) {
    val shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt)
    Column(modifier = Modifier.clip(shape).clickable(onClick = onClick)) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(result.thumbnailUrl)
                .addHeader("User-Agent", HttpHeaders.APP_USER_AGENT)
                .crossfade(true)
                .build(),
            contentDescription = stringResource(R.string.cover_use, result.album),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
        )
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
