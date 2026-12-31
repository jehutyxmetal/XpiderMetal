package com.jehutyx.apps.xpidermetal.ui.player

import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.net.Uri
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.tags.SongPicture
import com.jehutyx.apps.xpidermetal.ui.lyrics.PaintingDialog
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.skin.cardBorder
import com.jehutyx.apps.xpidermetal.ui.skin.destructiveColor
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import java.nio.ByteBuffer

/** What the menu has for the images of a song. Each one only shows up when it is of use. */
@Composable
internal fun SongImageItems(track: Track, lyrics: ParsedLyrics?, viewModel: SongImagesViewModel, onClose: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state.pictures.size > 1) {
        PlayerMenuItem(Icons.Outlined.PhotoLibrary, R.string.song_images) {
            onClose()
            viewModel.openGallery()
        }
    }
    if (!LocalAppMode.current.isAdvanced) return
    val text = remember(lyrics) { lyrics?.lines?.joinToString("\n") { it.text.trim() }?.trim().orEmpty() }
    PlayerMenuItem(Icons.Outlined.Brush, R.string.song_image_create) {
        onClose()
        viewModel.writePrompt(track, text)
    }
}

/** What those items open. */
@Composable
internal fun SongImageScreens(trackId: Long?, viewModel: SongImagesViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val maker by viewModel.maker.collectAsStateWithLifecycle()
    LaunchedEffect(trackId) { trackId?.let(viewModel::follow) }
    when (val step = state.step) {
        is SongImageStep.Prompt -> PromptDialog(
            step = step,
            llmHub = remember { viewModel.llmHub() },
            onImage = viewModel::useImage,
            maker = maker,
            onCreate = viewModel::askToCreate,
            onDismiss = viewModel::closeImage
        )
        is SongImageStep.Asking -> AlertDialog(
            onDismissRequest = viewModel::closeImage,
            icon = { Icon(Icons.Outlined.Brush, contentDescription = null) },
            title = { Text(stringResource(R.string.song_image_ask)) },
            text = { Text(stringResource(R.string.song_image_ask_desc, step.track.title)) },
            confirmButton = { TextButton(onClick = viewModel::create) { Text(stringResource(R.string.song_image_accept)) } },
            dismissButton = { TextButton(onClick = viewModel::closeImage) { Text(stringResource(R.string.cancel)) } }
        )
        is SongImageStep.Working -> PaintingDialog(step.track.title, onCancel = viewModel::closeImage)
        is SongImageStep.Failed -> AlertDialog(
            onDismissRequest = viewModel::closeImage,
            text = { Text(step.message) },
            // One that was chosen can't be made again
            confirmButton = { if (step.prompt.isNotEmpty()) TextButton(onClick = viewModel::create) { Text(stringResource(R.string.retry)) } },
            dismissButton = { TextButton(onClick = viewModel::closeImage) { Text(stringResource(R.string.close)) } }
        )
        is SongImageStep.Ready -> ImageResult(step, state, viewModel)
        null -> if (state.isGalleryOpen && state.pictures.isNotEmpty()) Gallery(state, viewModel)
    }
}

/** [maker] is null if the image can only be made somewhere else. */
@Composable
private fun PromptDialog(
    step: SongImageStep.Prompt,
    maker: SongImageMaker?,
    /** What opens it, null if it is not in this phone. */
    llmHub: Intent?,
    onImage: (Uri) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit
) {
    val prompt = step.prompt
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onImage) }
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Brush, contentDescription = null) },
        title = { Text(stringResource(R.string.song_image_prompt)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.song_image_prompt_desc))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = cardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)),
                    shape = RoundedCornerShape(LocalXpiderTokens.current.radiusCard),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    SelectionContainer(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        Text(prompt, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(prompt))
                        // Android 13 and later already say it themselves
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Toast.makeText(context, R.string.song_image_prompt_copied, Toast.LENGTH_SHORT).show()
                        }
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp).size(18.dp)
                    )
                    Text(stringResource(R.string.song_image_prompt_copy))
                }
                if (maker != null) {
                    OutlinedButton(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (maker == SongImageMaker.LOCAL) R.string.local_image_create else R.string.song_image_create_gemini))
                    }
                }
                if (llmHub != null) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(step.shortPrompt))
                            context.startActivity(llmHub)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.llm_hub_open)) }
                    Text(stringResource(R.string.llm_hub_open_desc), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.song_image_pick)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun ImageResult(step: SongImageStep.Ready, state: SongImagesUiState, viewModel: SongImagesViewModel) {
    var asksToLeave by remember { mutableStateOf(false) }
    val close = {
        when {
            state.working != null -> Unit
            state.isUnsaved -> asksToLeave = true
            else -> viewModel.closeImage()
        }
    }
    FullScreen(title = step.track.title, onClose = close) {
        Picture(step.image, stringResource(R.string.song_image_of, step.track.title), Modifier.weight(1f).padding(horizontal = 16.dp))
        Status(state)
        Button(
            onClick = viewModel::download,
            enabled = state.working == null && !state.isDownloaded,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
            Text(stringResource(R.string.song_image_download))
        }
        OutlinedButton(
            onClick = viewModel::addToSong,
            enabled = state.working == null && !state.isAdded,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
        ) {
            Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
            Text(stringResource(R.string.song_image_add))
        }
    }
    if (asksToLeave) {
        AlertDialog(
            onDismissRequest = { asksToLeave = false },
            text = { Text(stringResource(R.string.song_image_leave)) },
            confirmButton = { TextButton(onClick = viewModel::closeImage) { Text(stringResource(R.string.song_image_discard), color = destructiveColor()) } },
            dismissButton = { TextButton(onClick = { asksToLeave = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun Gallery(state: SongImagesUiState, viewModel: SongImagesViewModel) {
    val pager = rememberPagerState { state.pictures.size }
    var chosen by remember { mutableStateOf<SongPicture?>(null) }
    val current = state.pictures.getOrNull(pager.currentPage) ?: return
    FullScreen(title = stringResource(R.string.song_images), onClose = { if (state.working == null || state.albumSongs > 1) viewModel.closeGallery() }) {
        HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = state.working == null) { page ->
            state.pictures.getOrNull(page)?.let { picture ->
                val label = stringResource(R.string.song_image_position, page + 1, state.pictures.size)
                Picture(picture.image.bytes, label, Modifier.padding(horizontal = 16.dp))
            }
        }
        Text(
            text = listOfNotNull(
                stringResource(R.string.song_image_position, pager.currentPage + 1, state.pictures.size),
                stringResource(R.string.song_image_front).takeIf { pager.currentPage == 0 }
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Status(state)
        Button(
            onClick = { chosen = current },
            enabled = state.working == null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
        ) { Text(stringResource(R.string.song_image_set_cover)) }
    }
    chosen?.let { picture ->
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(stringResource(R.string.song_image_set_cover)) },
            text = { Text(pluralStringResource(R.plurals.song_image_set_cover_desc, state.albumSongs, state.albumSongs)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        chosen = null
                        viewModel.useAsAlbumCover(picture)
                    }
                ) { Text(stringResource(R.string.song_image_set_cover_accept)) }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    // The chosen one is now the first
    LaunchedEffect(state.pictures) { pager.scrollToPage(0) }
}

/** Over the player, and not in a window of its own, which on some versions of Android ends out of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreen(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
                }
            )
            content()
        }
    }
}

@Composable
private fun Picture(bytes: ByteArray, description: String, modifier: Modifier) =
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(ByteBuffer.wrap(bytes))
                // They have no address by which to tell one from another
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build(),
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt))
        )
    }

@Composable
private fun Status(state: SongImagesUiState) {
    val text = state.working ?: state.message ?: return
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = cardBorder(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)),
        shape = RoundedCornerShape(LocalXpiderTokens.current.radiusCard),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (state.working != null) CircularProgressIndicator(Modifier.padding(bottom = 8.dp).size(20.dp), strokeWidth = 2.dp)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.isError && state.working == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
