package com.jehutyx.apps.xpidermetal.ui.broadcast

import com.jehutyx.apps.xpidermetal.ui.navigation.MenuButton
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.broadcast.HeavyGenre
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastCategory
import com.jehutyx.apps.xpidermetal.data.broadcast.StationGroup
import com.jehutyx.apps.xpidermetal.data.broadcast.countryName
import com.jehutyx.apps.xpidermetal.data.broadcast.countryText
import com.jehutyx.apps.xpidermetal.data.db.EpisodeRow
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import java.text.NumberFormat

private val QUALITIES = listOf(0, 96, 128, 192, 320)
private const val FIRST_ROWS = 4
private const val NEW_MS = 7 * DateUtils.DAY_IN_MILLIS

enum class BroadcastTab(@StringRes val label: Int) {
    RADIO(R.string.broadcast_radio), PODCASTS(R.string.broadcast_podcasts), SPANISH(R.string.broadcast_spanish)
}

/** The radio and the podcasts, apart from the music. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastScreen(
    tab: BroadcastTab,
    onShowTab: (BroadcastTab) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStation: (String) -> Unit,
    onOpenPodcast: (PodcastEntity) -> Unit,
    onOpenEpisode: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.broadcast_title)) },
            navigationIcon = { MenuButton() },
            actions = {
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.broadcast_history))
                }
                BroadcastFileMenu(hiltViewModel())
            }
        )
        TabRow(selectedTabIndex = tab.ordinal, containerColor = LocalXpiderTokens.current.screen) {
            BroadcastTab.entries.forEach { one ->
                Tab(
                    selected = tab == one,
                    onClick = { onShowTab(one) },
                    text = { Text(stringResource(one.label).uppercase(), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                )
            }
        }
        when (tab) {
            BroadcastTab.RADIO -> RadioTab(hiltViewModel(), onOpenStation)
            BroadcastTab.PODCASTS -> PodcastsTab(hiltViewModel(), onOpenPodcast, onOpenEpisode)
            BroadcastTab.SPANISH -> SpanishTab(hiltViewModel(), onOpenStation, onOpenPodcast)
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) = IconButton(onClick = onBack) {
    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
}

@Composable
private fun RadioTab(viewModel: RadioViewModel, onOpenStation: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mine by viewModel.mine.collectAsStateWithLifecycle()
    val onAir by viewModel.player.onAir.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val isAdding by viewModel.isAdding.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf<GroupKind?>(null) }
    var showsAdd by rememberSaveable { mutableStateOf(false) }
    val favorites = remember(mine) { mine.filter { it.isFavorite }.mapTo(HashSet()) { it.id } }
    val choose = { kind: GroupKind ->
        viewModel.loadGroups(kind)
        choosing = kind
    }
    val open = { station: RadioStationEntity ->
        viewModel.open(station)
        onOpenStation(station.id)
    }
    val row: @Composable (RadioStationEntity) -> Unit = { station ->
        StationRow(
            station = station,
            isOnAir = onAir?.stationId == station.id,
            isFavorite = station.id in favorites,
            onClick = { open(station) },
            onPlay = { viewModel.player.play(station) },
            onFavorite = { viewModel.toggleFavorite(station) }
        )
    }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace), modifier = Modifier.fillMaxSize()) {
        item { SearchField(state.query, stringResource(R.string.radio_search), viewModel::setQuery) }
        if (state.query.isBlank()) {
            item {
                ListLabel(stringResource(R.string.radio_mine)) {
                    IconButton(onClick = { showsAdd = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.radio_add))
                    }
                }
            }
            if (mine.isEmpty()) item { Hint(stringResource(R.string.radio_mine_empty)) }
            else item {
                Cards {
                    items(mine, key = { it.id }) { station ->
                        PictureCard(station.name, station.countryText.ifEmpty { station.tags }, station.coverUrl, Icons.Outlined.Radio) {
                            open(station)
                        }
                    }
                }
            }
            item { ListLabel(stringResource(R.string.radio_genre)) }
            item {
                Chips {
                    // One that is not among the first ones has to be seen too
                    if (HeavyGenre.ofRadio.none { it.radioTag == state.tag }) {
                        item { SelectableChip(true, state.tag) { choose(GroupKind.GENRE) } }
                    }
                    items(HeavyGenre.ofRadio) { genre -> SelectableChip(genre.radioTag == state.tag, genre.label) { viewModel.setTag(genre.radioTag) } }
                    item { SelectableChip(false, stringResource(R.string.radio_more_genres)) { choose(GroupKind.GENRE) } }
                }
            }
        }
        item {
            val filter = state.filter
            Chips {
                item {
                    SelectableChip(
                        filter.countryCode.isNotEmpty(),
                        if (filter.countryCode.isEmpty()) stringResource(R.string.radio_whole_world) else countryName(filter.countryCode)
                    ) { choose(GroupKind.COUNTRY) }
                }
                item {
                    SelectableChip(filter.language.isNotEmpty(), filter.language.ifEmpty { stringResource(R.string.radio_any_language) }) { choose(GroupKind.LANGUAGE) }
                }
                item { QualityChip(filter.minKbps) { viewModel.setFilter(filter.copy(minKbps = it)) } }
            }
        }
        if (state.near.isNotEmpty()) {
            item { ListLabel(stringResource(R.string.radio_near, countryName(state.phoneCountry))) }
            items(state.near, key = { "near ${it.id}" }) { row(it) }
        }
        if (state.stations.isNotEmpty()) {
            item { ListLabel(stringResource(if (state.filter.countryCode.isEmpty()) R.string.radio_world else R.string.radio_popular)) }
            items(state.stations, key = { it.id }) { row(it) }
        }
        ending(
            isLoading = state.isLoading,
            hasFailed = state.hasFailed,
            isEmpty = state.near.isEmpty() && state.stations.isEmpty(),
            emptyText = R.string.radio_none,
            onRetry = { viewModel.search() }
        )
        if (state.hasMore && !state.isLoading) {
            item {
                TextButton(onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.show_more).uppercase())
                }
            }
        }
    }

    choosing?.let { kind ->
        GroupSheet(
            kind = kind,
            groups = groups,
            onSelect = { group ->
                choosing = null
                when (kind) {
                    GroupKind.GENRE -> group?.let { viewModel.setTag(it.name) }
                    GroupKind.COUNTRY -> viewModel.setFilter(state.filter.copy(countryCode = group?.code.orEmpty()))
                    GroupKind.LANGUAGE -> viewModel.setFilter(state.filter.copy(language = group?.name.orEmpty()))
                }
            },
            onRetry = { viewModel.loadGroups(kind) },
            onDismiss = { choosing = null }
        )
    }
    if (showsAdd) AddStationDialog(isAdding, viewModel::addStation) { showsAdd = false }
}

/** Those of the directory with how many stations each one has. The first row takes the choice away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupSheet(kind: GroupKind, groups: RadioGroups, onSelect: (StationGroup?) -> Unit, onRetry: () -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val named = remember(groups) {
        groups.groups?.map { it to if (kind == GroupKind.COUNTRY) countryName(it.code) else it.name.replaceFirstChar(Char::titlecase) }
    }
    val shown = named?.filter { (_, name) -> name.contains(query.trim(), ignoreCase = true) }.orEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxHeight(0.9f).imePadding()) {
            Text(stringResource(kind.title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
            SearchField(query, stringResource(R.string.search)) { query = it }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (kind != GroupKind.GENRE && query.isBlank()) {
                    item { GroupRow(stringResource(if (kind == GroupKind.COUNTRY) R.string.radio_whole_world else R.string.radio_any_language), null) { onSelect(null) } }
                }
                items(shown, key = { (group, _) -> "${group.code} ${group.name}" }) { (group, name) -> GroupRow(name, group.stationCount) { onSelect(group) } }
                ending(named == null && !groups.hasFailed, groups.hasFailed, shown.isEmpty(), R.string.radio_group_none, onRetry)
            }
        }
    }
}

@Composable
private fun GroupRow(name: String, count: Int?, onClick: () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp)
) {
    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    if (count != null) {
        Text(NumberFormat.getIntegerInstance().format(count), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun QualityChip(minKbps: Int, onSelect: (Int) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val nameOf: @Composable (Int) -> String = { if (it == 0) stringResource(R.string.radio_any_quality) else stringResource(R.string.radio_min_quality, it) }
    Box {
        SelectableChip(minKbps > 0, nameOf(minKbps)) { isOpen = true }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            QUALITIES.forEach { quality ->
                DropdownMenuItem(
                    text = { Text(nameOf(quality)) },
                    onClick = {
                        isOpen = false
                        onSelect(quality)
                    }
                )
            }
        }
    }
}

@Composable
private fun AddStationDialog(isAdding: Boolean, onAdd: (String, String, (Int?) -> Unit) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var failure by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.radio_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.radio_add_desc), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.radio_add_name)) }, singleLine = true)
                OutlinedTextField(
                    address,
                    {
                        address = it
                        failure = null
                    },
                    label = { Text(stringResource(R.string.radio_add_address)) },
                    singleLine = true,
                    isError = failure != null,
                    supportingText = failure?.let { { Text(stringResource(it)) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name, address) { if (it == null) onDismiss() else failure = it } }, enabled = address.isNotBlank() && !isAdding) {
                Text(stringResource(if (isAdding) R.string.radio_adding else R.string.add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
internal fun StationRow(station: RadioStationEntity, isOnAir: Boolean, isFavorite: Boolean, onClick: () -> Unit, onPlay: () -> Unit, onFavorite: () -> Unit) = ItemRow(
    title = station.name,
    detail = listOfNotNull(
        station.countryText.takeIf { it.isNotEmpty() },
        station.codec.takeIf { it.isNotEmpty() },
        station.bitrateKbps.takeIf { it > 0 }?.let { "$it kbps" }
    ).joinToString(" · "),
    note = station.tags,
    coverUrl = station.coverUrl,
    placeholder = Icons.Outlined.Radio,
    isOnAir = isOnAir,
    onClick = onClick
) {
    PlayIcon(station.name, onPlay)
    IconButton(onClick = onFavorite) {
        Icon(
            if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite)
        )
    }
}

/** Without opening its screen. */
@Composable
private fun PlayIcon(name: String, onClick: () -> Unit) = IconButton(onClick = onClick) {
    Icon(Icons.Outlined.PlayArrow, contentDescription = stringResource(R.string.broadcast_play, name))
}

@Composable
private fun PodcastsTab(viewModel: PodcastsViewModel, onOpenPodcast: (PodcastEntity) -> Unit, onOpenEpisode: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val latest by viewModel.latest.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    var showsAllLatest by rememberSaveable { mutableStateOf(false) }
    val openOf = { row: EpisodeRow -> onOpenPodcast(PodcastEntity(row.episode.feedUrl, row.podcastTitle, coverUrl = row.podcastCoverUrl)) }

    LazyColumn(contentPadding = PaddingValues(bottom = LocalXpiderTokens.current.floatingPlayerSpace), modifier = Modifier.fillMaxSize()) {
        item { SearchField(state.query, stringResource(R.string.podcast_search), viewModel::setQuery) }
        state.feedUrl?.let { feed ->
            item {
                TextButton(onClick = { onOpenPodcast(PodcastEntity(feed, "")) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.podcast_open_feed).uppercase())
                }
            }
            return@LazyColumn
        }
        if (state.query.isBlank()) {
            if (subscriptions.isEmpty()) item { Hint(stringResource(R.string.podcast_mine_empty)) }
            else {
                item {
                    ListLabel(stringResource(R.string.podcast_latest)) {
                        if (state.isRefreshing) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                        else IconButton(onClick = { viewModel.refresh() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.podcast_refresh))
                        }
                    }
                }
                if (state.failedFeeds > 0) item { Hint(pluralStringResource(R.plurals.podcast_refresh_failed, state.failedFeeds, state.failedFeeds)) }
                items(if (showsAllLatest) latest else latest.take(FIRST_ROWS), key = { "latest ${it.episode.id}" }) { EpisodeItem(it, onOpen = { onOpenEpisode(it.episode.id) }, onOpenPodcast = { openOf(it) }) }
                if (!showsAllLatest && latest.size > FIRST_ROWS) {
                    item { TextButton(onClick = { showsAllLatest = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.show_more).uppercase()) } }
                }
                item { ListLabel(stringResource(R.string.podcast_mine)) }
                item {
                    Cards {
                        items(subscriptions, key = { it.feedUrl }) { podcast ->
                            PictureCard(podcast.title, podcast.author, podcast.coverUrl, Icons.Outlined.Podcasts) { onOpenPodcast(podcast) }
                        }
                    }
                }
            }
            if (downloads.isNotEmpty()) {
                item { ListLabel(stringResource(R.string.podcast_downloaded)) }
                items(downloads, key = { "saved ${it.episode.id}" }) { EpisodeItem(it, onOpen = { onOpenEpisode(it.episode.id) }, onOpenPodcast = { openOf(it) }) }
            }
            item { ListLabel(stringResource(R.string.podcast_explore)) }
            item {
                Chips {
                    items(HeavyGenre.ofPodcasts) { genre ->
                        SelectableChip(state.topic == PodcastTopic.Heavy(genre), genre.label) { viewModel.setTopic(PodcastTopic.Heavy(genre)) }
                    }
                    items(PodcastCategory.entries) { category ->
                        SelectableChip(state.topic == PodcastTopic.Category(category), stringResource(category.label)) { viewModel.setTopic(PodcastTopic.Category(category)) }
                    }
                }
            }
        }
        items(state.results, key = { it.feedUrl }) { podcast ->
            ItemRow(podcast.title, podcast.author, "", podcast.coverUrl, Icons.Outlined.Podcasts, isOnAir = false, onClick = { onOpenPodcast(podcast) })
        }
        ending(state.isLoading, state.hasFailed, state.results.isEmpty(), R.string.podcast_none) { viewModel.search() }
    }
}

/** @param onOpenPodcast null in the page of the podcast itself */
@Composable
internal fun EpisodeItem(row: EpisodeRow, onOpen: () -> Unit, onOpenPodcast: (() -> Unit)?) {
    val viewModel: EpisodeViewModel = hiltViewModel()
    val onAir by viewModel.player.onAir.collectAsStateWithLifecycle()
    val downloading by viewModel.downloading.collectAsStateWithLifecycle()
    val episode = row.episode
    val isDownloading = episode.id in downloading
    var isMenuOpen by remember { mutableStateOf(false) }
    val isNew = !episode.isPlayed && episode.positionMs == 0L && System.currentTimeMillis() - episode.publishedAtMs < NEW_MS
    Column {
        ItemRow(
            title = episode.title,
            detail = listOfNotNull(
                row.podcastTitle.takeIf { onOpenPodcast != null },
                episode.publishedAtMs.takeIf { it > 0L }?.let { dayOf(it) },
                episode.durationMs.takeIf { it > 0L }?.let { stringResource(R.string.broadcast_minutes, (it / 60_000L).coerceAtLeast(1L)) }
            ).joinToString(" · "),
            note = when {
                isDownloading -> stringResource(R.string.episode_downloading, ((downloading[episode.id] ?: 0f) * 100).toInt())
                episode.isPlayed -> stringResource(R.string.episode_played)
                episode.filePath != null -> stringResource(R.string.episode_downloaded)
                isNew -> stringResource(R.string.episode_new)
                else -> ""
            },
            coverUrl = row.coverUrl,
            placeholder = Icons.Outlined.Podcasts,
            isOnAir = onAir?.episodeId == episode.id,
            onClick = onOpen
        ) {
            PlayIcon(episode.title) { viewModel.player.play(row) }
            Box {
                IconButton(onClick = { isMenuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.episode_options, episode.title))
                }
                DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                    val option: @Composable (Int, () -> Unit) -> Unit = { label, action ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            onClick = {
                                isMenuOpen = false
                                action()
                            }
                        )
                    }
                    when {
                        episode.filePath != null -> option(R.string.episode_delete_download) { viewModel.deleteDownload(episode) }
                        !isDownloading -> option(R.string.episode_download) { viewModel.download(row) }
                    }
                    option(if (episode.isPlayed) R.string.episode_mark_unplayed else R.string.episode_mark_played) { viewModel.setPlayed(episode, !episode.isPlayed) }
                    if (onOpenPodcast != null) option(R.string.podcast_open, onOpenPodcast)
                }
            }
        }
        if (episode.positionMs > 0L && episode.durationMs > 0L) {
            LinearProgressIndicator(
                progress = { (episode.positionMs.toFloat() / episode.durationMs).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(start = 84.dp, end = 16.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
internal fun dayOf(atMs: Long): String = DateUtils.formatDateTime(
    LocalContext.current, atMs, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
)

@Composable
internal fun ItemRow(
    title: String,
    detail: String,
    note: String,
    coverUrl: String?,
    placeholder: ImageVector,
    isOnAir: Boolean,
    onClick: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    val tokens = LocalXpiderTokens.current
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        WebPicture(listOfNotNull(coverUrl), placeholder, RoundedCornerShape(tokens.radiusAlbumArt), Modifier.size(56.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(
                title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (isOnAir) tokens.signal else colors.onBackground
            )
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotEmpty()) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

@Composable
private fun PictureCard(title: String, detail: String, coverUrl: String?, placeholder: ImageVector, onClick: () -> Unit) = Column(
    modifier = Modifier.width(112.dp).clickable(onClick = onClick)
) {
    WebPicture(listOfNotNull(coverUrl), placeholder, RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt), Modifier.size(112.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Cards(content: LazyListScope.() -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable
internal fun Chips(content: LazyListScope.() -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
internal fun ListLabel(text: String, action: @Composable () -> Unit = {}) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp).heightIn(min = 48.dp)
) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
    )
    action()
}

@Composable
internal fun Hint(text: String) = Text(
    text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
)

@Composable
private fun SearchField(query: String, hint: String, onChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) null else {
            {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.home_search_clear))
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

/** What goes under a list that comes from the network. */
internal fun LazyListScope.ending(isLoading: Boolean, hasFailed: Boolean, isEmpty: Boolean, emptyText: Int, onRetry: () -> Unit) {
    when {
        isLoading -> item {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) { CircularProgressIndicator() }
        }
        hasFailed -> item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.broadcast_no_answer), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry).uppercase()) }
            }
        }
        isEmpty -> item { Hint(stringResource(emptyText)) }
    }
}
