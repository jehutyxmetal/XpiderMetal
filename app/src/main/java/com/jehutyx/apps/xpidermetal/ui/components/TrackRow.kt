package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.ui.platform.LocalContext
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import coil.request.ImageRequest
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onSearchLyrics: (() -> Unit)? = null,
    onDownloadLyrics: (() -> Unit)? = null,
    onEditLyrics: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onUploadSong: (() -> Unit)? = null,
    onDownloadSong: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** Null unless several songs are being chosen. */
    isSelected: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalXpiderTokens.current
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onLongClickLabel = onLongClick?.let { stringResource(R.string.select_songs) },
                onLongClick = onLongClick,
                onClick = onClick
            )
            .then(if (isSelected == null) Modifier else Modifier.semantics { selected = isSelected })
            .background(
                if (isActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background
            )
            .drawBehind {
                if (isActive) drawRect(tokens.signal, size = Size(3.dp.toPx(), size.height))
            }
            .padding(horizontal = tokens.spaceMd, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtwork(
            uri = track.albumArtUri,
            size = 48.dp,
            cornerRadius = tokens.radiusAlbumArt
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                JellyfinIcon(track)
            }
            Text(
                text = "${track.artist} · ${track.album}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                FormatBadge(format = track.format)
                if (!track.isRemote) LyricsStatusBadge(status = track.lyricsStatus)
                OtherLyricsBadge(track.id, isShort = true)
                Text(
                    text = DurationFormatter.formatMs(track.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isSelected != null) {
            Checkbox(checked = isSelected, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            return@Row
        }

        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = stringResource(R.string.favorite),
                tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                if (onSearchLyrics != null && !track.isRemote) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.search_lyrics)) },
                        onClick = {
                            menuExpanded = false
                            onSearchLyrics()
                        }
                    )
                }
                if (onDownloadLyrics != null && !track.isRemote && !track.lyricsStatus.isSynced) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_download)) },
                        onClick = {
                            menuExpanded = false
                            onDownloadLyrics()
                        }
                    )
                }
                if (onEditLyrics != null && !track.isRemote) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_lyrics)) },
                        onClick = {
                            menuExpanded = false
                            onEditLyrics()
                        }
                    )
                }
                if (onEditTags != null && !track.isRemote) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tags_edit)) },
                        onClick = {
                            menuExpanded = false
                            onEditTags()
                        }
                    )
                }
                if (onDownloadSong != null && track.isRemote && track.isStreamed) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.download_song)) },
                        onClick = {
                            menuExpanded = false
                            onDownloadSong()
                        }
                    )
                }
                if (onUploadSong != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.upload_action)) },
                        onClick = {
                            menuExpanded = false
                            onUploadSong()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.play_next)) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.add_to_queue)) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
                if (onAddToPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_to_playlist)) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                }
                if (onRemoveFromPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.remove_from_playlist)) },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylist()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TrackArtwork(
    uri: String?,
    size: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    effect: CoverEffect? = null
) = CoverSquare(uri, cornerRadius, modifier.size(size), effect)

/** As big as [modifier] says. */
@Composable
fun CoverSquare(uri: String?, cornerRadius: androidx.compose.ui.unit.Dp, modifier: Modifier, effect: CoverEffect? = null) {
    val context = LocalContext.current
    val model = remember(uri, effect) {
        if (effect == null) uri
        else ImageRequest.Builder(context).data(uri).transformations(CoverEffectTransformation(effect)).build()
    }
    SubcomposeAsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        error = { AppLogoCover(Modifier.fillMaxSize()) }
    )
}
