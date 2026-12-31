package com.jehutyx.apps.xpidermetal.ui.youtube

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.History
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.outlined.HighQuality
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeAudioQuality
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideoQuality
import android.content.ActivityNotFoundException
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import com.jehutyx.apps.xpidermetal.ui.web.LocalWebPages
import com.jehutyx.apps.xpidermetal.ui.web.openInItsApp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeDownload
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeKind
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeOutcome
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideo
import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import java.text.NumberFormat

@Composable
fun YouTubeScreen(viewModel: YouTubeViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val folder by viewModel.folderName.collectAsStateWithLifecycle()
    val pickFolder = rememberFolderPicker(viewModel)
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus()
        viewModel.search()
    }

    var showsHistory by rememberSaveable { mutableStateOf(false) }
    val playing = state.playing
    when {
        playing != null -> {
            val close = if (viewModel.isForVideo) onBack else viewModel::closeVideo
            BackHandler(onBack = close)
            VideoPage(playing, state, downloads, viewModel, onBack = close)
        }
        showsHistory -> {
            BackHandler { showsHistory = false }
            YouTubeHistoryPage(viewModel, onBack = { showsHistory = false })
        }
        else -> SearchPage(
            state, downloads, folder, viewModel, onSearch = search, onPickFolder = pickFolder, onOpenHistory = { showsHistory = true }, onBack = onBack
        )
    }

    when (state.question) {
        YouTubeQuestion.FOLDER -> Question(
            text = stringResource(R.string.youtube_folder_needed),
            accept = stringResource(R.string.youtube_folder_choose),
            onAccept = {
                viewModel.closeQuestion(keepWanted = true)
                pickFolder()
            },
            onDismiss = viewModel::closeQuestion
        )
        YouTubeQuestion.MOBILE_DATA -> Question(
            text = stringResource(R.string.youtube_mobile_data),
            accept = stringResource(R.string.download_action),
            onAccept = viewModel::acceptMobileData,
            onDismiss = viewModel::closeQuestion
        )
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchPage(
    state: YouTubeUiState,
    downloads: List<YouTubeDownload>,
    folder: String?,
    viewModel: YouTubeViewModel,
    onSearch: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text("YouTube") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.youtube_history))
                }
            }
        )
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            singleLine = true,
            label = { Text(stringResource(R.string.youtube_search_or_url)) },
            trailingIcon = {
                Row {
                    IconButton(onClick = { clipboard.getText()?.text?.let(viewModel::paste) }) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = stringResource(R.string.youtube_paste))
                    }
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.band_search_youtube))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        FolderRow(folder, PaddingValues(horizontal = 16.dp, vertical = 12.dp), onPickFolder)
        QualityRow(viewModel, PaddingValues(horizontal = 16.dp, vertical = 12.dp))
        when {
            state.isSearching -> Searching()
            state.error != null -> Column(modifier = Modifier.padding(16.dp)) {
                Note(stringResource(R.string.youtube_search_failed))
                state.error?.takeIf { it.isNotBlank() }?.let { Note(it) }
                TextButton(onClick = onSearch) { Text(stringResource(R.string.retry).uppercase()) }
            }
            else -> LazyColumn(contentPadding = WindowInsets.navigationBars.asPaddingValues(), modifier = Modifier.fillMaxSize()) {
                if (state.results?.isEmpty() == true) {
                    item { Note(stringResource(R.string.youtube_nothing), Modifier.padding(16.dp)) }
                }
                results(state.results.orEmpty(), downloads, viewModel)
                if (!state.results.isNullOrEmpty()) {
                    item { Note(stringResource(R.string.youtube_rights), Modifier.padding(16.dp)) }
                }
            }
        }
    }
}

/** A video, what can be done with it and the others that were found. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPage(
    video: YouTubeVideo,
    state: YouTubeUiState,
    downloads: List<YouTubeDownload>,
    viewModel: YouTubeViewModel,
    onBack: () -> Unit
) {
    val openPage = LocalWebPages.current
    val context = LocalContext.current
    val openOutside = { if (!openInItsApp(context, video.watchUrl)) openPage(video.watchUrl) }
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("YouTube") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = openOutside) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.youtube_open))
                }
            }
        )
        // Not in the list, which would throw it away when it moves out of the screen
        if (state.hasPlayerFailed) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.youtube_player_failed), style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = openOutside, modifier = Modifier.padding(top = 12.dp)) {
                    Text(stringResource(R.string.youtube_open))
                }
            }
        } else {
            YouTubePlayer(
                videoId = video.id,
                onError = viewModel::onPlayerError,
                // On its side, the screen has less height than a video that takes all its width
                modifier = Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp).aspectRatio(16f / 9f)
            )
        }
        LazyColumn(contentPadding = WindowInsets.navigationBars.asPaddingValues(), modifier = Modifier.weight(1f)) {
            item { VideoDetails(video, downloads.filter { it.video.id == video.id }, viewModel) }
            val others = state.results.orEmpty().filter { it.id != video.id }
            if (others.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.youtube_more).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
                    )
                }
            }
            results(others, downloads, viewModel)
        }
    }
}

@Composable
private fun VideoDetails(video: YouTubeVideo, downloads: List<YouTubeDownload>, viewModel: YouTubeViewModel) {
    // Its file is named after the title
    val isKnown = video.title.isNotEmpty()
    fun isPending(kind: YouTubeKind) = downloads.any { it.kind == kind && it.isPending }
    Column(modifier = Modifier.padding(16.dp)) {
        Text(video.title, style = MaterialTheme.typography.titleMedium)
        detailsOf(video).takeIf { it.isNotEmpty() }?.let { Note(it, Modifier.padding(top = 4.dp)) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 16.dp)) {
            Button(
                onClick = { viewModel.download(video, YouTubeKind.VIDEO) },
                enabled = isKnown && !isPending(YouTubeKind.VIDEO),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.youtube_get_video), maxLines = 1) }
            OutlinedButton(
                onClick = { viewModel.download(video, YouTubeKind.AUDIO) },
                enabled = isKnown && !isPending(YouTubeKind.AUDIO),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.youtube_get_audio), maxLines = 1) }
        }
        QualityRow(viewModel, PaddingValues(0.dp))
        downloads.forEach { DownloadStatus(it, onCancel = { viewModel.cancel(it) }) }
        Note(stringResource(R.string.youtube_rights), Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun Searching() = Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
    Spacer(Modifier.width(12.dp))
    Note(stringResource(R.string.youtube_searching))
}

@Composable
private fun rememberFolderPicker(viewModel: YouTubeViewModel): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree(), viewModel::chooseFolder)
    return {
        try {
            launcher.launch(null)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, context.getString(R.string.youtube_no_picker), Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun FolderRow(name: String?, padding: PaddingValues, onClick: () -> Unit) = OptionRow(
    icon = Icons.Outlined.FolderOpen,
    title = stringResource(R.string.youtube_folder),
    detail = name ?: stringResource(R.string.youtube_folder_none),
    onClick = onClick,
    contentPadding = padding
)

/** How good the video and the audio are, for the downloads from now on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityRow(viewModel: YouTubeViewModel, padding: PaddingValues) {
    val quality by viewModel.quality.collectAsStateWithLifecycle()
    var isChoosing by remember { mutableStateOf(false) }
    OptionRow(
        icon = Icons.Outlined.HighQuality,
        title = stringResource(R.string.youtube_quality),
        detail = stringResource(R.string.youtube_quality_value, quality.video.height, quality.audio.kbps),
        onClick = { isChoosing = true },
        contentPadding = padding
    )
    if (!isChoosing) return
    AlertDialog(
        onDismissRequest = { isChoosing = false },
        title = { Text(stringResource(R.string.youtube_quality)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.youtube_video), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YouTubeVideoQuality.entries.forEach {
                        SelectableChip(it == quality.video, "${it.height}p") { viewModel.setQuality(quality.copy(video = it)) }
                    }
                }
                Text(stringResource(R.string.youtube_audio), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YouTubeAudioQuality.entries.forEach {
                        val label = if (it == YouTubeAudioQuality.HIGH) R.string.youtube_audio_high else R.string.youtube_audio_low
                        SelectableChip(it == quality.audio, stringResource(label)) { viewModel.setQuality(quality.copy(audio = it)) }
                    }
                }
                Note(stringResource(R.string.youtube_quality_desc))
            }
        },
        confirmButton = { TextButton(onClick = { isChoosing = false }) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
internal fun Question(text: String, accept: String, onAccept: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onAccept) { Text(accept) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
)

private fun LazyListScope.results(videos: List<YouTubeVideo>, downloads: List<YouTubeDownload>, viewModel: YouTubeViewModel) {
    items(videos, key = { it.id }) { video ->
        VideoRow(
            video = video,
            downloads = downloads.filter { it.video.id == video.id },
            onOpen = { viewModel.play(video) },
            onDownload = { viewModel.download(video, it) },
            onCancel = viewModel::cancel
        )
    }
}

@Composable
private fun detailsOf(video: YouTubeVideo): String {
    val length = video.durationSec?.let { DateUtils.formatElapsedTime(it) }
    val views = video.views?.let { stringResource(R.string.youtube_views, NumberFormat.getInstance().format(it)) }
    return listOfNotNull(video.channel.ifBlank { null }, length, views).joinToString(" · ")
}

@Composable
private fun VideoRow(
    video: YouTubeVideo,
    downloads: List<YouTubeDownload>,
    onOpen: () -> Unit,
    onDownload: (YouTubeKind) -> Unit,
    onCancel: (YouTubeDownload) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WebPicture(
                urls = listOf(video.thumbnailUrl),
                placeholder = Icons.Outlined.SmartDisplay,
                shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt),
                modifier = Modifier.size(width = 112.dp, height = 63.dp)
            )
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Note(detailsOf(video))
            }
            if (downloads.none { it.kind == YouTubeKind.AUDIO && it.isPending }) {
                IconButton(onClick = { onDownload(YouTubeKind.AUDIO) }) {
                    Icon(Icons.Outlined.MusicNote, contentDescription = stringResource(R.string.youtube_download_audio, video.title))
                }
            }
            if (downloads.none { it.kind == YouTubeKind.VIDEO && it.isPending }) {
                IconButton(onClick = { onDownload(YouTubeKind.VIDEO) }) {
                    Icon(Icons.Outlined.Videocam, contentDescription = stringResource(R.string.youtube_download_video, video.title))
                }
            }
        }
        downloads.forEach { DownloadStatus(it, onCancel = { onCancel(it) }) }
    }
}

@Composable
private fun DownloadStatus(download: YouTubeDownload, onCancel: () -> Unit) {
    val kind = stringResource(if (download.kind == YouTubeKind.AUDIO) R.string.youtube_audio else R.string.youtube_video)
    val status = when (download.outcome) {
        YouTubeOutcome.WAITING -> stringResource(R.string.youtube_waiting)
        YouTubeOutcome.DOWNLOADING -> "${(download.progress * 100).toInt()} %"
        YouTubeOutcome.SAVED -> stringResource(R.string.youtube_saved)
        YouTubeOutcome.ALREADY_THERE -> stringResource(R.string.youtube_already_there)
        YouTubeOutcome.ERROR -> download.error
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Note("$kind · $status")
            if (download.outcome == YouTubeOutcome.DOWNLOADING) {
                Spacer(Modifier.height(4.dp))
                // Until the first bytes arrive there is nothing to measure
                if (download.progress > 0f) {
                    LinearProgressIndicator(progress = { download.progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (download.isPending) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
            }
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier
)

/** In the settings: where the downloads go, and the program that makes them. */
@Composable
fun YouTubeSettings(viewModel: YouTubeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val folder by viewModel.folderName.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FolderRow(folder, PaddingValues(0.dp), rememberFolderPicker(viewModel))
        QualityRow(viewModel, PaddingValues(0.dp))
        Text(
            text = stringResource(R.string.youtube_ytdlp_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.version?.let { Text(stringResource(R.string.youtube_ytdlp_version, it), style = MaterialTheme.typography.bodyMedium) }
        OutlinedButton(onClick = viewModel::updateYtDlp, enabled = !state.isUpdating) {
            Text(stringResource(if (state.isUpdating) R.string.youtube_updating else R.string.youtube_update))
        }
        if (state.hasUpdateFailed) Note(stringResource(R.string.youtube_update_failed))
        Note(stringResource(R.string.youtube_rights))
    }
}
