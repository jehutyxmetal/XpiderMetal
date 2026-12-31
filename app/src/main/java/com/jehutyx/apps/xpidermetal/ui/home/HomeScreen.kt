package com.jehutyx.apps.xpidermetal.ui.home

import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Stop
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.ui.broadcast.isOf
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.data.repository.SkippedSong
import com.jehutyx.apps.xpidermetal.ui.navigation.MenuButton
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Tune
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.cardBorder
import com.jehutyx.apps.xpidermetal.ui.skin.playColor
import com.jehutyx.apps.xpidermetal.ui.skin.yarnTitle
import com.jehutyx.apps.xpidermetal.ui.theme.forSong
import com.jehutyx.apps.xpidermetal.ui.vis.visDescription
import com.jehutyx.apps.xpidermetal.ui.vis.visName
import com.jehutyx.apps.xpidermetal.ui.vis.VisGold
import com.jehutyx.apps.xpidermetal.ui.vis.VisUiState
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.core.model.HomeSection
import com.jehutyx.apps.xpidermetal.core.model.HomeAction
import java.time.YearMonth
import com.jehutyx.apps.xpidermetal.ui.recap.monthName
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import com.jehutyx.apps.xpidermetal.ui.library.CoverMark
import com.jehutyx.apps.xpidermetal.ui.components.DownloadedIcon
import com.jehutyx.apps.xpidermetal.ui.components.SongTitle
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
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.ui.broadcast.OnAirViewModel
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.FavoriteKind
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.ShortNumber
import com.jehutyx.apps.xpidermetal.ui.components.SleepTimerSheet
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.components.sleepTimerLabel
import com.jehutyx.apps.xpidermetal.ui.equalizer.label
import com.jehutyx.apps.xpidermetal.ui.library.CoverCard
import com.jehutyx.apps.xpidermetal.ui.library.LibraryDrillDown
import com.jehutyx.apps.xpidermetal.ui.library.LibraryTarget
import com.jehutyx.apps.xpidermetal.ui.library.PermissionGate
import com.jehutyx.apps.xpidermetal.ui.library.totalDuration
import com.jehutyx.apps.xpidermetal.ui.mood.icon
import com.jehutyx.apps.xpidermetal.ui.mood.label
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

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
    onOpenLibrary: (LibraryTarget) -> Unit,
    onOpenVis: () -> Unit,
    onOpenSkipped: () -> Unit,
    onOpenHeard: (BroadcastHistoryEntity) -> Unit,
    onEditHome: () -> Unit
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
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val vis by viewModel.vis.collectAsStateWithLifecycle()
    val party by viewModel.party.collectAsStateWithLifecycle()
    val yourEra by viewModel.yourEra.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) {
        viewModel.refreshDay()
        onStopOrDispose {}
    }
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
        AppHeader(onEdit = onEditHome)
        party?.let { day ->
            BirthdayCard(day) {
                viewModel.celebrate()
                onOpenNowPlaying()
            }
        }
        recapMonth?.let { month ->
            RecapNotice(
                month = month,
                onOpen = { onOpenRecap(month) },
                onClose = { viewModel.closeRecap(month) }
            )
        }
        val arranged = layout ?: return@Column
        val sections = arranged.shown(LocalAppMode.current)
        // The buttons are always there, under the number of songs when it is on top
        val skipped by viewModel.skipped.collectAsStateWithLifecycle()
        val startsWithTotals = sections.firstOrNull() == HomeSection.TOTALS
        if (startsWithTotals) LibraryTotals(state) else Spacer(Modifier.height(tokens.spaceMd))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.spaceMd)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(tokens.spaceSm)
        ) {
            arranged.actions.forEach { action ->
                when (action) {
                    HomeAction.SURPRISE -> ActionCard(
                        icon = Icons.Outlined.Casino,
                        title = stringResource(R.string.surprise_me),
                        isPrimary = true,
                        isEnabled = state.tracks.isNotEmpty(),
                        onClick = { showSurprise = true }
                    )
                    HomeAction.SEARCH -> ActionCard(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.home_search),
                        isEnabled = state.tracks.isNotEmpty(),
                        onClick = { showSearch = true }
                    )
                    HomeAction.EQUALIZER -> ActionCard(
                        icon = Icons.Outlined.Equalizer,
                        title = stringResource(R.string.nav_equalizer),
                        value = if (isAutoEq) stringResource(R.string.eq_auto) else eqPreset?.label() ?: stringResource(R.string.eq_off),
                        onClick = onOpenEqualizer
                    )
                    HomeAction.SLEEP -> ActionCard(
                        icon = Icons.Outlined.Bedtime,
                        title = stringResource(R.string.sleep_timer),
                        value = sleepTimerLabel(sleepTimer) ?: stringResource(R.string.eq_off),
                        valueColor = if (sleepTimer.isActive) tokens.signal else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { if (sleepTimer.isActive) onOpenSleep() else showSleepTimer = true }
                    )
                }
            }
        }
        Spacer(Modifier.height(tokens.spaceSm))

        // Before the first load everything would look empty
        val hasLibrary = !state.isLoading && state.tracks.isNotEmpty()
        sections.drop(if (startsWithTotals) 1 else 0).forEach { section ->
            when (section) {
                HomeSection.TOTALS -> LibraryTotals(state)
                HomeSection.CONTINUE -> ContinueSection(
                    track = state.lastPlayed,
                    onPlay = {
                        viewModel.playLast()
                        onOpenNowPlaying()
                    },
                    onOpenHeard = onOpenHeard
                )
                HomeSection.VIS -> if (hasLibrary) {
                    VisSection(vis, onOpenVis) { index ->
                        viewModel.play(vis.songs, index)
                        onOpenNowPlaying()
                    }
                }
                HomeSection.MODES -> {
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
                }
                HomeSection.RECENT -> if (hasLibrary) RecentSection(state, viewModel, onOpenLibrary)
                HomeSection.FAVORITES -> if (hasLibrary) FavoritesSection(state, viewModel, onOpenLibrary)
                HomeSection.REDISCOVER -> if (hasLibrary) RediscoverSection(state.neverPlayed, skipped, viewModel, onOpenStats, onOpenSkipped)
            }
        }
        Spacer(Modifier.height(tokens.spaceMd))
    }

    if (showSurprise) {
        SurpriseDialog(
            counts = state.eraCounts,
            yours = yourEra,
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

/** The last song, and what was heard last of the radio and the podcasts. */
@Composable
private fun ContinueSection(track: Track?, onPlay: () -> Unit, onOpenHeard: (BroadcastHistoryEntity) -> Unit) {
    val onAirVm: OnAirViewModel = hiltViewModel()
    val heard by onAirVm.lastHeard.collectAsStateWithLifecycle()
    val onAir by onAirVm.onAir.collectAsStateWithLifecycle()
    if (track == null && heard == null) return
    SectionLabel(stringResource(R.string.home_continue))
    track?.let { LastPlayedRow(track = it, onClick = onPlay) }
    heard?.let { entry ->
        LastHeardRow(
            entry = entry,
            isOn = onAir?.let { it.isOn && it.isOf(entry) } == true,
            onOpen = { onOpenHeard(entry) },
            // Its screen says that it is not there anymore
            onToggle = { onAirVm.toggle(entry, onGone = { onOpenHeard(entry) }) }
        )
    }
}

@Composable
private fun RecentSection(state: HomeUiState, viewModel: HomeViewModel, onOpenLibrary: (LibraryTarget) -> Unit) {
    var showsSongs by rememberSaveable { mutableStateOf(false) }
    SectionLabel(stringResource(R.string.home_recent))
    SectionChips(listOf(R.string.tab_albums, R.string.tab_songs), if (showsSongs) 1 else 0) { showsSongs = it == 1 }
    if (showsSongs) TrackCards(state.recentlyAdded, viewModel) else AlbumCards(state.recentAlbums, onOpenLibrary)
}

@Composable
private fun FavoritesSection(state: HomeUiState, viewModel: HomeViewModel, onOpenLibrary: (LibraryTarget) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(FavoriteKind.SONGS) }
    val kinds = listOf(FavoriteKind.SONGS, FavoriteKind.ALBUMS, FavoriteKind.ARTISTS)
    val isEmpty = when (chosen) {
        FavoriteKind.SONGS -> state.favoriteTracks.isEmpty()
        FavoriteKind.ALBUMS -> state.favoriteAlbums.isEmpty()
        FavoriteKind.ARTISTS -> state.favoriteArtists.isEmpty()
    }
    SectionLabel(stringResource(R.string.home_favorites), onSeeAll = { onOpenLibrary(LibraryTarget.Favorites(chosen)) }.takeIf { !isEmpty })
    SectionChips(listOf(R.string.tab_songs, R.string.tab_albums, R.string.tab_artists), kinds.indexOf(chosen)) { chosen = kinds[it] }
    when (chosen) {
        FavoriteKind.SONGS -> if (isEmpty) EmptyHint(R.string.home_no_favorite_songs) else TrackCards(state.favoriteTracks, viewModel)
        FavoriteKind.ALBUMS -> if (isEmpty) EmptyHint(R.string.home_no_favorite_albums) else AlbumCards(state.favoriteAlbums, onOpenLibrary)
        FavoriteKind.ARTISTS -> if (isEmpty) EmptyHint(R.string.home_no_favorite_artists) else CardRow(state.favoriteArtists, key = { it.name }) { _, artist ->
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
}

/** Nothing if there is nothing to look at again. */
@Composable
private fun RediscoverSection(
    neverPlayed: List<Track>,
    skipped: List<SkippedSong>,
    viewModel: HomeViewModel,
    onOpenStats: () -> Unit,
    onOpenSkipped: () -> Unit
) {
    if (neverPlayed.isEmpty() && skipped.isEmpty()) return
    var wantsSkipped by rememberSaveable { mutableStateOf(false) }
    val showsSkipped = skipped.isNotEmpty() && (wantsSkipped || neverPlayed.isEmpty())
    SectionLabel(stringResource(R.string.home_rediscover), onSeeAll = if (showsSkipped) onOpenSkipped else onOpenStats)
    // Also with only one of them, so that it is known which one it is
    val shown = listOfNotNull(
        R.string.stats_never_played.takeIf { neverPlayed.isNotEmpty() },
        R.string.skipped_title.takeIf { skipped.isNotEmpty() }
    )
    SectionChips(shown, shown.indexOf(if (showsSkipped) R.string.skipped_title else R.string.stats_never_played)) {
        wantsSkipped = shown[it] == R.string.skipped_title
    }
    if (!showsSkipped) return TrackCards(neverPlayed, viewModel)
    CardRow(skipped, key = { it.track.id }) { _, song ->
        CoverCard(
            title = song.track.title,
            detail = pluralStringResource(R.plurals.skipped_times, song.count, song.count),
            coverUri = song.track.albumArtUri,
            placeholder = null,
            onClick = onOpenSkipped
        )
    }
}

/** What a section shows, when it has several things. */
@Composable
private fun SectionChips(labels: List<Int>, selected: Int, onSelect: (Int) -> Unit) = LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.padding(bottom = 8.dp)
) {
    itemsIndexed(labels) { index, label -> SelectableChip(index == selected, stringResource(label)) { onSelect(index) } }
}

@Composable
private fun TrackCards(tracks: List<Track>, viewModel: HomeViewModel) = CardRow(tracks, key = { it.id }) { index, track ->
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

@Composable
private fun AlbumCards(albums: List<Album>, onOpenLibrary: (LibraryTarget) -> Unit) = CardRow(albums, key = { it.id }) { _, album ->
    CoverCard(
        title = album.name,
        detail = album.artist,
        coverUri = album.albumArtUri,
        placeholder = null,
        onClick = { onOpenLibrary(LibraryTarget.Detail(LibraryDrillDown.AlbumDetail(album))) }
    )
}

@Composable
private fun AppHeader(onEdit: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Row(
        modifier = Modifier.padding(start = tokens.spaceXs, end = tokens.spaceMd, top = tokens.spaceMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MenuButton()
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f).yarnTitle()
        )
        IconButton(onClick = onEdit) {
            Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.home_edit), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Only on the birthday of the user. */
@Composable
private fun BirthdayCard(party: BirthdayParty, onPlay: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val candle by rememberInfiniteTransition(label = "birthday").animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "swing"
    )
    Surface(
        shape = RoundedCornerShape(tokens.radiusCard),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = tokens.spaceMd, end = tokens.spaceMd, top = tokens.spaceMd)
    ) {
        Column(modifier = Modifier.padding(tokens.spaceMd), verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Cake, contentDescription = null, modifier = Modifier.size(40.dp).graphicsLayer { rotationZ = candle })
                Spacer(Modifier.width(tokens.spaceMd))
                Text(stringResource(R.string.birthday_title), style = MaterialTheme.typography.headlineSmall)
            }
            Text(pluralStringResource(R.plurals.birthday_years, party.age, party.age), style = MaterialTheme.typography.bodyLarge)
            if (party.songs.isNotEmpty()) {
                OutlinedButton(
                    onClick = onPlay,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary)
                ) { Text(stringResource(R.string.birthday_play)) }
            }
        }
    }
}

/** The songs that matter most, and who they say that the user is. */
@Composable
private fun VisSection(vis: VisUiState, onOpen: () -> Unit, onPlay: (Int) -> Unit) {
    val tokens = LocalXpiderTokens.current
    SectionLabel(stringResource(R.string.vis_title), onSeeAll = onOpen)
    val profile = vis.profile
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(tokens.radiusCard),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, VisGold),
        modifier = Modifier.fillMaxWidth().padding(horizontal = tokens.spaceMd)
    ) {
        Row(modifier = Modifier.padding(tokens.spaceMd), verticalAlignment = Alignment.CenterVertically) {
            Icon(profile?.mood?.icon ?: Icons.Outlined.Diamond, contentDescription = null, tint = VisGold, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(tokens.spaceMd))
            Column {
                if (profile != null) Text(stringResource(profile.mood.visName), style = MaterialTheme.typography.titleMedium)
                val missing = VisProfile.MIN_SONGS - vis.songs.size
                Text(
                    text = when {
                        profile != null -> stringResource(profile.mood.visDescription)
                        vis.songs.isEmpty() -> stringResource(R.string.vis_empty)
                        missing > 0 -> pluralStringResource(R.plurals.vis_missing, missing, missing)
                        else -> stringResource(R.string.vis_unknown)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (vis.songs.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    CardRow(vis.songs, key = { it.id }) { index, track ->
        CoverCard(title = track.title, detail = track.artist, coverUri = track.albumArtUri, placeholder = null, onClick = { onPlay(index) })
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
        border = cardBorder(BorderStroke(1.dp, colors.onSurface)),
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
        color = if (isPrimary) playColor() else colors.surface,
        contentColor = if (isPrimary) colors.onPrimary else colors.onSurface,
        border = if (isPrimary) null else cardBorder(BorderStroke(1.dp, colors.outlineVariant), isSmall = true),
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
        border = cardBorder(BorderStroke(1.dp, colors.outlineVariant), isSmall = true),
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

/** Opens its information, as in the lists of the radio and the podcasts. Its button plays it. */
@Composable
private fun LastHeardRow(entry: BroadcastHistoryEntity, isOn: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val kind = stringResource(if (entry.isPodcast) R.string.broadcast_podcasts else R.string.broadcast_radio)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = tokens.spaceMd, end = tokens.spaceXs, top = tokens.spaceXs, bottom = tokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WebPicture(
            listOfNotNull(entry.coverUrl), if (entry.isPodcast) Icons.Outlined.Podcasts else Icons.Outlined.Radio,
            RoundedCornerShape(tokens.radiusAlbumArt), Modifier.size(72.dp)
        )
        Spacer(Modifier.width(tokens.spaceMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.titleLarge.forSong(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = listOf(kind, entry.subtitle).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (!isOn) Icons.Outlined.PlayArrow else if (entry.isPodcast) Icons.Outlined.Pause else Icons.Outlined.Stop,
                contentDescription = if (!isOn) stringResource(R.string.broadcast_play, entry.title)
                else stringResource(if (entry.isPodcast) R.string.pause else R.string.radio_stop),
                tint = MaterialTheme.colorScheme.onBackground
            )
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
