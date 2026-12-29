package com.jehutyx.apps.xpidermetal.ui.library

import androidx.compose.material.icons.outlined.ArrowDropDown
import com.jehutyx.apps.xpidermetal.ui.components.AppLogoCover
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.ui.components.JellyfinAlbumIcon
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/**
 * Plays all of the section, in order or shuffled, maybe in another way with [onChooseShuffle]. The button says which way
 * is the one of now if there is a [shuffleMethod]. [trailing] is at the other end of the row.
 */
@Composable
internal fun SectionActions(
    isEnabled: Boolean,
    onPlay: (isShuffled: Boolean) -> Unit,
    onChooseShuffle: (() -> Unit)? = null,
    shuffleMethod: ShuffleMethod? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalXpiderTokens.current.spaceSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayButton(Icons.Outlined.PlayArrow, R.string.play, isEnabled) { onPlay(false) }
        PlayButton(shuffleMethod?.icon ?: Icons.Outlined.Shuffle, R.string.shuffle, isEnabled, shuffleMethod?.label) { onPlay(true) }
        if (onChooseShuffle != null) {
            IconButton(onClick = onChooseShuffle, enabled = isEnabled) {
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = stringResource(R.string.shuffle_methods))
            }
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun PlayButton(icon: ImageVector, label: Int, isEnabled: Boolean, detail: Int? = null, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = isEnabled) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(stringResource(label).uppercase(), style = MaterialTheme.typography.labelMedium)
            if (detail != null) {
                Text(
                    text = stringResource(detail),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun GridToggle(isGrid: Boolean, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!isGrid) }) {
        Icon(
            imageVector = if (isGrid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
            contentDescription = stringResource(if (isGrid) R.string.view_list else R.string.view_grid)
        )
    }
}

@Composable
internal fun FavoriteButton(isFavorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite),
            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ArtistInfoButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.band_info),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** What is drawn over a cover, which can have any color. */
@Composable
internal fun CoverMark(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(2.dp)
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.72f))
    ) { content() }
}

/** With four covers in a row there is no room for buttons next to the text. */
@Composable
internal fun CoverButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CoverMark(modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().clickable(onClick = onClick, role = Role.Button)
        ) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun BoxScope.FavoriteCoverButton(isFavorite: Boolean, onClick: () -> Unit) {
    CoverButton(
        icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
        description = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite),
        modifier = Modifier.align(Alignment.BottomEnd),
        onClick = onClick
    )
}

@Composable
internal fun AlbumsView(albums: List<Album>, isGrid: Boolean, onOpen: (Album) -> Unit, onToggleFavorite: (Album) -> Unit) {
    if (isGrid) {
        CoverGrid {
            items(albums, key = { it.id }) { album ->
                CoverCard(
                    title = album.name,
                    detail = album.artist,
                    coverUri = album.albumArtUri,
                    placeholder = null,
                    titleLines = 2,
                    onClick = { onOpen(album) }
                ) { FavoriteCoverButton(album.isFavorite) { onToggleFavorite(album) } }
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
        items(albums, key = { it.id }) { album ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(album) }
                    .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(uri = album.albumArtUri, size = 54.dp, cornerRadius = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = album.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        JellyfinAlbumIcon(album)
                    }
                    Text(
                        text = pluralStringResource(R.plurals.tracks, album.trackCount, album.trackCount).let { count ->
                            // Nothing is known about the lyrics of what is only in Jellyfin
                            if (album.remoteCount == album.trackCount) {
                                "${album.artist} • $count"
                            } else {
                                stringResource(R.string.album_row, album.artist, count, album.syncedCount)
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FavoriteButton(album.isFavorite) { onToggleFavorite(album) }
            }
        }
    }
}

@Composable
internal fun ArtistsView(
    artists: List<Artist>,
    isGrid: Boolean,
    onOpen: (Artist) -> Unit,
    onOpenInfo: (Artist) -> Unit,
    onToggleFavorite: (Artist) -> Unit
) {
    if (isGrid) {
        CoverGrid {
            items(artists, key = { it.name }) { artist ->
                CoverCard(
                    title = artist.name,
                    detail = pluralStringResource(R.plurals.songs, artist.trackCount, artist.trackCount),
                    coverUri = artist.sampleArtUri,
                    placeholder = Icons.Outlined.Person,
                    shape = CircleShape,
                    titleLines = 2,
                    onClick = { onOpen(artist) }
                ) {
                    CoverButton(
                        icon = Icons.Outlined.Info,
                        description = stringResource(R.string.band_info),
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) { onOpenInfo(artist) }
                    FavoriteCoverButton(artist.isFavorite) { onToggleFavorite(artist) }
                }
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace)) {
        items(artists, key = { it.name }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(artist) }
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = pluralStringResource(R.plurals.albums, artist.albumCount, artist.albumCount) +
                            " • " + pluralStringResource(R.plurals.songs, artist.trackCount, artist.trackCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ArtistInfoButton { onOpenInfo(artist) }
                FavoriteButton(artist.isFavorite) { onToggleFavorite(artist) }
            }
        }
    }
}

/** Four covers in a row, or fewer if they would be too small to recognize. */
private object UpToFour : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = ((availableSize + spacing) / (72.dp.roundToPx() + spacing)).coerceIn(1, 4)
        val width = availableSize - spacing * (count - 1)
        // The pixels that are left go to the first ones
        return List(count) { width / count + if (it < width % count) 1 else 0 }
    }
}

@Composable
internal fun CoverGrid(content: LazyGridScope.() -> Unit) {
    val tokens = LocalXpiderTokens.current
    LazyVerticalGrid(
        columns = UpToFour,
        contentPadding = PaddingValues(
            start = tokens.spaceMd,
            end = tokens.spaceMd,
            top = tokens.spaceSm,
            bottom = tokens.floatingPlayerSpace
        ),
        horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm),
        verticalArrangement = Arrangement.spacedBy(tokens.spaceMd),
        content = content
    )
}

/** As wide as it is allowed to be. Without a [placeholder], the logo of the app is shown when there is no cover. */
@Composable
internal fun CoverCard(
    title: String,
    detail: String,
    coverUri: String?,
    placeholder: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt),
    titleLines: Int = 1,
    overlay: (@Composable BoxScope.() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box {
            Cover(coverUri, placeholder, Modifier.fillMaxWidth().aspectRatio(1f).clip(shape))
            overlay?.let { Box(Modifier.matchParentSize(), content = it) }
        }
        Column(modifier = Modifier.padding(top = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The placeholder stays behind, for when there is no image or it can't be loaded. */
@Composable
private fun Cover(uri: String?, placeholder: ImageVector?, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (placeholder == null) {
            AppLogoCover(Modifier.fillMaxSize())
        } else {
            Icon(
                imageVector = placeholder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
        }
        AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}
