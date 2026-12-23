package com.xpidermetal.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.ui.components.OptionRow
import com.xpidermetal.app.ui.components.SleepTimerSheet
import com.xpidermetal.app.ui.components.TrackArtwork
import com.xpidermetal.app.ui.components.sleepTimerLabel
import com.xpidermetal.app.ui.equalizer.label
import com.xpidermetal.app.ui.library.PermissionGate
import com.xpidermetal.app.ui.library.totalDuration
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    if (!hasAudioPermission) {
        PermissionGate(onGrant = onRequestAudioPermission)
        return
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerManager.state.collectAsStateWithLifecycle()
    val eqPreset by viewModel.activeEqPreset.collectAsStateWithLifecycle()
    var showSurprise by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    val tokens = LocalXpiderTokens.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = tokens.floatingPlayerSpace)
    ) {
        AppHeader()
        LibraryTotals(state.tracks)

        Button(
            onClick = { showSurprise = true },
            enabled = state.tracks.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spaceMd)
                .heightIn(min = 56.dp)
        ) {
            Icon(Icons.Outlined.Casino, contentDescription = null)
            Spacer(Modifier.width(tokens.spaceSm))
            Text(stringResource(R.string.surprise_me).uppercase())
        }

        Spacer(Modifier.height(tokens.spaceSm))
        OutlinedButton(
            onClick = onOpenEqualizer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spaceMd)
                .heightIn(min = 56.dp)
        ) {
            Icon(Icons.Outlined.Equalizer, contentDescription = null)
            Spacer(Modifier.width(tokens.spaceSm))
            Text(stringResource(R.string.nav_equalizer).uppercase())
            Spacer(Modifier.width(tokens.spaceMd))
            Text(
                text = (eqPreset?.label() ?: stringResource(R.string.eq_off)).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(tokens.spaceMd))
        OptionRow(
            icon = Icons.Outlined.Bedtime,
            title = stringResource(R.string.sleep_timer),
            value = sleepTimerLabel(sleepTimer) ?: stringResource(R.string.sleep_timer_off),
            valueColor = if (sleepTimer.isActive) tokens.signal else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { if (sleepTimer.isActive) onOpenSleep() else showSleepTimer = true }
        )

        state.lastPlayed?.let { track ->
            SectionLabel(stringResource(R.string.home_last_played))
            LastPlayedRow(
                track = track,
                onClick = {
                    viewModel.playLast()
                    onOpenNowPlaying()
                }
            )
        }

        if (state.recentlyAdded.isNotEmpty()) {
            SectionLabel(stringResource(R.string.home_recently_added))
            LazyRow(
                contentPadding = PaddingValues(horizontal = tokens.spaceMd),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(state.recentlyAdded, key = { _, track -> track.id }) { index, track ->
                    RecentlyAddedItem(track, onClick = { viewModel.playRecentlyAdded(index) })
                }
            }
        }
    }

    if (showSurprise) {
        SurpriseDialog(
            counts = state.eraCounts,
            onSelect = { era ->
                showSurprise = false
                viewModel.surprise(era)
                onOpenNowPlaying()
            },
            onDismiss = { showSurprise = false }
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            manager = viewModel.sleepTimerManager,
            onStarted = {
                showSleepTimer = false
                onOpenSleep()
            },
            onDismiss = { showSleepTimer = false }
        )
    }
}

@Composable
private fun AppHeader() {
    val tokens = LocalXpiderTokens.current
    Row(
        modifier = Modifier.padding(start = tokens.spaceMd, end = tokens.spaceMd, top = tokens.spaceMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The launcher art leaves an empty margin around the circle, so it is scaled to fill it
        Image(
            painter = painterResource(R.mipmap.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .scale(1.64f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun LibraryTotals(tracks: List<Track>) {
    val tokens = LocalXpiderTokens.current
    Column(modifier = Modifier.padding(start = tokens.spaceMd, end = tokens.spaceMd, top = 24.dp, bottom = 32.dp)) {
        Text(
            text = tracks.size.toString(),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 96.sp, lineHeight = 96.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.tab_songs).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = totalDuration(tracks).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp)
    )
}

@Composable
private fun LastPlayedRow(track: Track, onClick: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = tokens.spaceMd, vertical = tokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtwork(uri = track.albumArtUri, size = 72.dp, cornerRadius = tokens.radiusAlbumArt)
        Spacer(Modifier.width(tokens.spaceMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${track.artist} · ${track.album}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Outlined.PlayArrow,
            contentDescription = stringResource(R.string.play),
            tint = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun RecentlyAddedItem(track: Track, onClick: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Column(
        modifier = Modifier
            .width(120.dp)
            .clickable(onClick = onClick)
    ) {
        TrackArtwork(uri = track.albumArtUri, size = 120.dp, cornerRadius = tokens.radiusAlbumArt)
        Spacer(Modifier.height(tokens.spaceSm))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
