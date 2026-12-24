package com.xpidermetal.app.ui.home

import java.time.YearMonth
import com.xpidermetal.app.ui.recap.monthName
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import com.xpidermetal.app.ui.library.CoverMark
import com.xpidermetal.app.ui.components.DownloadedIcon
import com.xpidermetal.app.ui.components.SongTitle
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Album
import com.xpidermetal.app.core.model.FavoriteKind
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.ShortNumber
import com.xpidermetal.app.ui.components.SleepTimerSheet
import com.xpidermetal.app.ui.components.TrackArtwork
import com.xpidermetal.app.ui.components.grouped
import com.xpidermetal.app.ui.components.sleepTimerLabel
import com.xpidermetal.app.ui.equalizer.label
import com.xpidermetal.app.ui.library.CoverCard
import com.xpidermetal.app.ui.library.LibraryDrillDown
import com.xpidermetal.app.ui.library.LibraryTarget
import com.xpidermetal.app.ui.library.PermissionGate
import com.xpidermetal.app.ui.library.totalDuration
import com.xpidermetal.app.ui.mood.icon
import com.xpidermetal.app.ui.mood.label
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenSleepHistory: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenMix: () -> Unit,
    onOpenMood: () -> Unit,
    onOpenRecap: (YearMonth) -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenMerge: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenLibrary: (LibraryTarget) -> Unit
) {
    if (!hasAudioPermission) {
        PermissionGate(onGrant = onRequestAudioPermission)
        return
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerManager.state.collectAsStateWithLifecycle()
    val recapMonth by viewModel.recapMonth.collectAsStateWithLifecycle()
    val mood by viewModel.mood.collectAsStateWithLifecycle()
    val isAutoEq by viewModel.isAutoEq.collectAsStateWithLifecycle()
    val eqPreset by viewModel.activeEqPreset.collectAsStateWithLifecycle()
    var showSurprise by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val tokens = LocalXpiderTokens.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = tokens.floatingPlayerSpace)
    ) {
        AppHeader()
        recapMonth?.let { month ->
            RecapNotice(
                month = month,
                onOpen = { onOpenRecap(month) },
                onClose = { viewModel.closeRecap(month) }
            )
        }
        LibraryTotals(state)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spaceMd)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)
        ) {
            ActionCard(
                icon = Icons.Outlined.Casino,
                title = stringResource(R.string.surprise_me),
                isPrimary = true,
                isEnabled = state.tracks.isNotEmpty(),
                onClick = { showSurprise = true }
            )
            ActionCard(
                icon = Icons.Outlined.Search,
                title = stringResource(R.string.home_search),
                isEnabled = state.tracks.isNotEmpty(),
                onClick = { showSearch = true }
            )
            ActionCard(
                icon = Icons.Outlined.Equalizer,
                title = stringResource(R.string.nav_equalizer),
                value = if (isAutoEq) stringResource(R.string.eq_auto) else eqPreset?.label() ?: stringResource(R.string.eq_off),
                onClick = onOpenEqualizer
            )
            ActionCard(
                icon = Icons.Outlined.Bedtime,
                title = stringResource(R.string.sleep_timer),
                value = sleepTimerLabel(sleepTimer) ?: stringResource(R.string.eq_off),
                valueColor = if (sleepTimer.isActive) tokens.signal else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { if (sleepTimer.isActive) onOpenSleep() else showSleepTimer = true }
            )
        }
        Spacer(Modifier.height(tokens.spaceSm))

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

        SectionLabel(stringResource(R.string.home_modes))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spaceMd)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)
        ) {
            ModeCard(
                icon = Icons.Outlined.GraphicEq,
                title = stringResource(R.string.mix_title),
                detail = stringResource(R.string.mix_card_desc),
                onClick = onOpenMix
            )
            ModeCard(
                icon = mood?.mood.icon,
                title = stringResource(R.string.mood_title),
                detail = stringResource(R.string.mood_current, stringResource(mood?.mood.label)),
                note = stringResource(R.string.ai_badge).takeIf { mood?.source?.usesAi == true },
                onClick = onOpenMood
            )
        }

        // Before the first load everything would look empty
        if (!state.isLoading && state.tracks.isNotEmpty()) LibraryRows(state, viewModel, onOpenStats, onOpenLibrary)

        SectionLabel(stringResource(R.string.home_tools))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spaceMd)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)
        ) {
            ActionCard(
                icon = Icons.Outlined.SmartDisplay,
                title = stringResource(R.string.tool_youtube_short),
                onClick = onOpenYouTube
            )
            ActionCard(
                icon = Icons.AutoMirrored.Outlined.CallMerge,
                title = stringResource(R.string.merge_title),
                onClick = onOpenMerge
            )
            ActionCard(
                icon = Icons.Outlined.SettingsBackupRestore,
                title = stringResource(R.string.tool_backup_short),
                onClick = onOpenBackup
            )
            ActionCard(
                icon = Icons.Outlined.BarChart,
                title = stringResource(R.string.stats_title),
                value = grouped(state.totalPlays),
                onClick = onOpenStats
            )
        }
        Spacer(Modifier.height(tokens.spaceMd))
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

    if (showSearch) {
        SongSearchSheet(
            tracks = state.tracks,
            onPlay = { results, index ->
                showSearch = false
                viewModel.play(results, index)
                onOpenNowPlaying()
            },
            onDismiss = { showSearch = false }
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            onStarted = {
                showSleepTimer = false
                onOpenSleep()
            },
            onOpenHistory = {
                showSleepTimer = false
                onOpenSleepHistory()
            },
            onDismiss = { showSleepTimer = false }
        )
    }
}

/** The albums and songs of the library, in rows that move sideways. */
@Composable
private fun LibraryRows(state: HomeUiState, viewModel: HomeViewModel, onOpenStats: () -> Unit, onOpenLibrary: (LibraryTarget) -> Unit) {
    val trackCards: @Composable (List<Track>) -> Unit = { tracks ->
        CardRow(tracks, key = { it.id }) { index, track ->
            CoverCard(
                title = track.title,
                detail = track.artist,
                coverUri = track.albumArtUri,
                placeholder = null,
                onClick = { viewModel.play(tracks, index) },
                overlay = if (track.isDownloaded) {
                    { CoverMark(Modifier.align(Alignment.BottomEnd)) { DownloadedIcon(track) } }
                } else {
                    null
                }
            )
        }
    }
    val albumCards: @Composable (List<Album>) -> Unit = { albums ->
        CardRow(albums, key = { it.id }) { _, album ->
            CoverCard(
                title = album.name,
                detail = album.artist,
                coverUri = album.albumArtUri,
                placeholder = null,
                onClick = { onOpenLibrary(LibraryTarget.Detail(LibraryDrillDown.AlbumDetail(album))) }
            )
        }
    }

    SectionLabel(stringResource(R.string.home_recent_albums))
    albumCards(state.recentAlbums)

    SectionLabel(stringResource(R.string.home_recently_added))
    trackCards(state.recentlyAdded)

    if (state.neverPlayed.isNotEmpty()) {
        SectionLabel(stringResource(R.string.stats_never_played), onSeeAll = onOpenStats)
        trackCards(state.neverPlayed)
    }

    val openFavorites = { kind: FavoriteKind -> onOpenLibrary(LibraryTarget.Favorites(kind)) }
    SectionLabel(
        stringResource(R.string.home_favorite_songs),
        onSeeAll = { openFavorites(FavoriteKind.SONGS) }.takeIf { state.favoriteTracks.isNotEmpty() }
    )
    if (state.favoriteTracks.isEmpty()) EmptyHint(R.string.home_no_favorite_songs) else trackCards(state.favoriteTracks)

    SectionLabel(
        stringResource(R.string.home_favorite_albums),
        onSeeAll = { openFavorites(FavoriteKind.ALBUMS) }.takeIf { state.favoriteAlbums.isNotEmpty() }
    )
    if (state.favoriteAlbums.isEmpty()) EmptyHint(R.string.home_no_favorite_albums) else albumCards(state.favoriteAlbums)

    SectionLabel(
        stringResource(R.string.home_favorite_artists),
        onSeeAll = { openFavorites(FavoriteKind.ARTISTS) }.takeIf { state.favoriteArtists.isNotEmpty() }
    )
    if (state.favoriteArtists.isEmpty()) EmptyHint(R.string.home_no_favorite_artists)
    CardRow(state.favoriteArtists, key = { it.name }) { _, artist ->
        CoverCard(
            title = artist.name,
            detail = pluralStringResource(R.plurals.songs, artist.trackCount, artist.trackCount),
            coverUri = artist.sampleArtUri,
            placeholder = Icons.Outlined.Person,
            shape = CircleShape,
            onClick = { onOpenLibrary(LibraryTarget.Detail(LibraryDrillDown.ArtistDetail(artist))) }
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

/** Once a month, until it is closed. */
@Composable
private fun RecapNotice(month: YearMonth, onOpen: () -> Unit, onClose: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(tokens.radiusCard),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.onSurface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = tokens.spaceMd, end = tokens.spaceMd, top = tokens.spaceMd)
    ) {
        Row(modifier = Modifier.padding(start = tokens.spaceMd), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
            Spacer(Modifier.width(tokens.spaceMd))
            Column(modifier = Modifier.weight(1f).padding(vertical = 12.dp)) {
                Text(stringResource(R.string.recap_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.recap_notice, monthName(month)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
        }
    }
}

/** One of the few that share a row, all of them as tall as the tallest. */
@Composable
private fun RowScope.ActionCard(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    value: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    isPrimary: Boolean = false,
    isEnabled: Boolean = true
) {
    val tokens = LocalXpiderTokens.current
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = isEnabled,
        shape = RoundedCornerShape(tokens.radiusCard),
        color = if (isPrimary) colors.primary else colors.surface,
        contentColor = if (isPrimary) colors.onPrimary else colors.onSurface,
        border = if (isPrimary) null else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .alpha(if (isEnabled) 1f else 0.4f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = tokens.spaceXs, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.height(tokens.spaceSm))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(letterSpacing = 0.sp, lineHeight = 15.sp),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = valueColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RowScope.ModeCard(icon: ImageVector, title: String, detail: String, onClick: () -> Unit, note: String? = null) {
    val tokens = LocalXpiderTokens.current
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(tokens.radiusCard),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
    ) {
        Column(modifier = Modifier.padding(tokens.spaceMd)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
                Spacer(Modifier.weight(1f))
                if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(tokens.spaceSm))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LibraryTotals(state: HomeUiState) {
    val tokens = LocalXpiderTokens.current
    Column(modifier = Modifier.padding(start = tokens.spaceMd, end = tokens.spaceMd, top = 24.dp, bottom = 32.dp)) {
        Text(
            text = ShortNumber.of(state.tracks.size, LocalConfiguration.current.locales[0]),
            // Out loud, the exact one
            modifier = Modifier.semantics { contentDescription = state.tracks.size.toString() },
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
                text = totalDuration(state.tracks).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (state.hasJellyfin) {
            val inBoth = state.localCount + state.jellyfinCount - state.tracks.size
            Text(
                text = listOfNotNull(
                    stringResource(R.string.home_count_local, state.localCount),
                    stringResource(R.string.home_count_jellyfin, state.jellyfinCount),
                    stringResource(R.string.home_count_both, inBoth).takeIf { inBoth > 0 }
                ).joinToString(" · ").uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = tokens.spaceSm)
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 16.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) {
                Text(stringResource(R.string.see_all).uppercase(), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun EmptyHint(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun <T> CardRow(items: List<T>, key: (T) -> Any, card: @Composable (Int, T) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
            Box(Modifier.width(120.dp)) { card(index, item) }
        }
    }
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
            SongTitle(track, MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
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
