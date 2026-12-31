package com.jehutyx.apps.xpidermetal.ui.lyrics

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.ui.components.CompactPill
import com.jehutyx.apps.xpidermetal.ui.components.SongLabel
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import java.io.File

/** The lyrics of the songs that the user chooses, in one ZIP file to save or to share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsZipScreen(viewModel: LyricsZipViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val tokens = LocalXpiderTokens.current
    val context = LocalContext.current
    val isIdle = state.done == null

    // Android can close the app while the user chooses the folder
    var toSave by rememberSaveable { mutableStateOf<String?>(null) }
    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val file = toSave
        if (uri != null && file != null) viewModel.save(File(file), uri)
        toSave = null
    }
    LaunchedEffect(state.ready) {
        val (file, use) = state.ready ?: return@LaunchedEffect
        viewModel.onAsked()
        when (use) {
            LyricsZipUse.SHARE -> share(context, file)
            LyricsZipUse.SAVE -> try {
                toSave = file.path
                creator.launch(file.name)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.lyrics_file_no_picker, Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = if (state.chosen.isEmpty()) stringResource(R.string.lyrics_zip_title)
                    else pluralStringResource(R.plurals.selected_songs, state.chosen.size, state.chosen.size),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = viewModel::toggleAll, enabled = isIdle && state.shown.isNotEmpty()) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
            }
        )
        val songs = state.songs
        if (songs != null && songs.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spaceMd)
            )
            Filters(songs, state.isSynced, viewModel::setFilter)
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Column(modifier = Modifier.padding(tokens.spaceMd), verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                    state.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    if (songs != null) {
                        Text(
                            text = stringResource(if (songs.isEmpty()) R.string.lyrics_zip_none else R.string.lyrics_zip_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(state.shown, key = { it.id }) { song ->
                SongRow(song, isChosen = song.id !in state.excluded, isEnabled = isIdle) { viewModel.toggle(song.id) }
            }
        }
        Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = tokens.spaceMd, vertical = tokens.spaceSm)) {
            val done = state.done
            if (done != null) {
                Working(done, state.chosen.size, viewModel::cancel)
            } else if (state.chosen.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
                    val button = Modifier.weight(1f).heightIn(min = 48.dp)
                    OutlinedButton(onClick = { viewModel.create(LyricsZipUse.SHARE) }, modifier = button) {
                        Text(stringResource(R.string.lyrics_zip_share).uppercase(), maxLines = 1)
                    }
                    Button(onClick = { viewModel.create(LyricsZipUse.SAVE) }, modifier = button) {
                        Text(stringResource(R.string.lyrics_zip_save).uppercase(), maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/zip")
        .putExtra(Intent.EXTRA_SUBJECT, file.name)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.lyrics_zip_title)))
}

@Composable
private fun Filters(songs: List<Track>, isSynced: Boolean?, onFilter: (Boolean?) -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        .padding(horizontal = LocalXpiderTokens.current.spaceMd, vertical = 4.dp)
) {
    val synced = songs.count { it.lyricsStatus.isSynced }
    SelectableChip(isSynced == null, "${stringResource(R.string.filter_all)} ${songs.size}") { onFilter(null) }
    SelectableChip(isSynced == true, "${stringResource(R.string.lyrics_zip_synced)} $synced") { onFilter(true) }
    SelectableChip(isSynced == false, "${stringResource(R.string.lyrics_zip_plain)} ${songs.size - synced}") { onFilter(false) }
}

@Composable
private fun SongRow(song: Track, isChosen: Boolean, isEnabled: Boolean, onToggle: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isChosen, enabled = isEnabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = tokens.spaceMd, vertical = tokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = isChosen, onCheckedChange = null, enabled = isEnabled, modifier = Modifier.padding(end = 12.dp))
        SongLabel(song.title, "${song.artist} · ${song.album}", song.albumArtUri, Modifier.weight(1f))
        if (song.lyricsStatus.isSynced) CompactPill(stringResource(R.string.lyrics_zip_synced), tokens.badgeSyncedColor)
        else CompactPill(stringResource(R.string.lyrics_zip_plain), tokens.badgePlainColor)
    }
}

@Composable
private fun Working(done: Int, total: Int, onStop: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
        Text(stringResource(R.string.lyrics_zip_working, done, total), style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
    }
    TextButton(onClick = onStop) { Text(stringResource(R.string.cancel).uppercase()) }
}
