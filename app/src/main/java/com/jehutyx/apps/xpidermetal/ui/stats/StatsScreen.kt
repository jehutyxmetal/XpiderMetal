package com.jehutyx.apps.xpidermetal.ui.stats

import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import androidx.compose.material.icons.outlined.CalendarMonth
import com.jehutyx.apps.xpidermetal.ui.components.SongTitle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.components.grouped
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.ListeningStats
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.library.SectionActions
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenRecap: () -> Unit
) {
    val loaded by viewModel.stats.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.stats_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        )
        val stats = loaded ?: return@Column
        val play = { tracks: List<Track>, index: Int ->
            viewModel.playerController.playTracks(tracks, index)
            onOpenNowPlaying()
        }
        StatsList(
            stats = stats,
            onPlay = play,
            onPlayAll = { tracks, isShuffled ->
                if (isShuffled) viewModel.playerController.playShuffled(tracks) else viewModel.playerController.playInOrder(tracks)
                onOpenNowPlaying()
            },
            onOpenArtist = onOpenArtist,
            onOpenRecap = onOpenRecap
        )
    }
}

@Composable
private fun StatsList(
    stats: ListeningStats,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayAll: (List<Track>, isShuffled: Boolean) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenRecap: () -> Unit
) {
    val topTracks = stats.topTracks.map { it.first }
    LazyColumn(contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp)) {
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(grouped(stats.totalPlays), style = MaterialTheme.typography.displaySmall)
                Text(
                    text = stringResource(R.string.stats_total_plays).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.padding(top = 20.dp)) {
                    Figure(stats.playedSongs, R.string.stats_songs, Modifier.weight(1f))
                    Figure(stats.playedArtists, R.string.stats_artists, Modifier.weight(1f))
                    Figure(stats.neverPlayed.size, R.string.stats_never_played_short, Modifier.weight(1f))
                }
                Text(
                    text = stringResource(R.string.stats_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }

        item {
            OptionRow(
                icon = Icons.Outlined.CalendarMonth,
                title = stringResource(R.string.recap_title),
                detail = stringResource(R.string.recap_desc),
                onClick = onOpenRecap
            )
        }

        if (stats.topTracks.isNotEmpty()) {
            item { Title(stringResource(R.string.stats_top_songs)) }
            item { SectionActions(isEnabled = true, onPlay = { onPlayAll(topTracks, it) }) }
            itemsIndexed(stats.topTracks, key = { _, (track) -> "top:${track.id}" }) { index, (track, count) ->
                Entry(track.title, track.artist, track.albumArtUri, track, rank = index + 1, count = count) { onPlay(topTracks, index) }
            }
            item { Title(stringResource(R.string.stats_top_artists)) }
            itemsIndexed(stats.topArtists, key = { _, artist -> "artist:${artist.name}" }) { index, artist ->
                Entry(artist.name, null, artist.coverUri, rank = index + 1, count = artist.playCount) { onOpenArtist(artist.name) }
            }
        }

        item { Title(stringResource(R.string.stats_never_played)) }
        if (stats.neverPlayed.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.stats_all_played),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            item { SectionActions(isEnabled = true, onPlay = { onPlayAll(stats.neverPlayed, it) }) }
            itemsIndexed(stats.neverPlayed, key = { _, track -> "never:${track.id}" }) { index, track ->
                Entry(track.title, "${track.artist} · ${track.album}", track.albumArtUri, track) { onPlay(stats.neverPlayed, index) }
            }
        }
    }
}

@Composable
internal fun Figure(value: Int, label: Int, modifier: Modifier) {
    Column(modifier) {
        Text(grouped(value), style = MaterialTheme.typography.titleLarge)
        Text(
            text = stringResource(label).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun Title(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 8.dp)
    )
}

@Composable
internal fun Entry(title: String, detail: String?, coverUri: String?, track: Track? = null, rank: Int? = null, count: Int? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp)
            )
        }
        TrackArtwork(uri = coverUri, size = 44.dp, cornerRadius = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (track != null) {
                SongTitle(track, MaterialTheme.typography.titleMedium)
            } else {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (count != null) {
            Text(
                text = pluralStringResource(R.plurals.plays, count, count),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
