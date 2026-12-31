package com.jehutyx.apps.xpidermetal.ui.broadcast

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.broadcast.IcyTitle
import com.jehutyx.apps.xpidermetal.data.broadcast.StationDetails
import com.jehutyx.apps.xpidermetal.data.broadcast.countryText
import com.jehutyx.apps.xpidermetal.data.db.BroadcastSongEntity
import com.jehutyx.apps.xpidermetal.data.db.EpisodeRow
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.BroadcastPlayer
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.home.SongSearchSheet
import com.jehutyx.apps.xpidermetal.ui.info.ForeignText
import com.jehutyx.apps.xpidermetal.ui.info.OpenPageButton
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.youtube.Question
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.NumberFormat
import javax.inject.Inject

private const val KEEP_MS = 5_000L

data class StationUiState(
    val station: RadioStationEntity? = null,
    val details: StationDetails? = null,
    val songs: List<BroadcastSongEntity> = emptyList(),
    /** Before it is read it would look like one that doesn't exist. */
    val isLoading: Boolean = true
)

@HiltViewModel
class StationViewModel @Inject constructor(
    private val repository: BroadcastRepository,
    libraryRepository: LibraryRepository,
    private val playerController: PlayerController,
    val player: BroadcastPlayer,
    saved: SavedStateHandle
) : ViewModel() {
    private val id: String = saved.get<String>(ID).orEmpty()

    /** One that only comes from the directory is not in the phone until it is played or marked. */
    private val opened = MutableStateFlow(repository.openedStation(id))
    private val details = MutableStateFlow<StationDetails?>(null)

    val state: StateFlow<StationUiState> = combine(repository.observeStation(id), opened, details, repository.songsOf(id)) { kept, opened, details, songs ->
        StationUiState(kept ?: opened, details, songs, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), StationUiState(opened.value))
    val tracks: StateFlow<List<Track>> = libraryRepository.allTracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())

    init {
        viewModelScope.launch {
            try {
                details.value = repository.detailsOf(id)
            } catch (_: IOException) {
                // What is known already is enough to play it
            }
        }
    }

    /** Stops it if it is the one that sounds. */
    fun toggle() {
        val station = state.value.station ?: return
        if (player.onAir.value?.stationId == station.id) player.toggle() else player.play(station)
    }

    fun toggleFavorite() {
        val station = state.value.station ?: return
        viewModelScope.launch { repository.toggleFavorite(station) }
    }

    fun delete() {
        val station = state.value.station ?: return
        if (player.onAir.value?.stationId == station.id) player.close()
        viewModelScope.launch { repository.deleteStation(station) }
    }

    fun playSongs(tracks: List<Track>, index: Int) = playerController.playTracks(tracks, index)

    companion object {
        const val ID = "station"
    }
}

data class EpisodeUiState(val row: EpisodeRow? = null, val isLoading: Boolean = true)

@HiltViewModel
class EpisodeInfoViewModel @Inject constructor(repository: BroadcastRepository, val player: BroadcastPlayer, saved: SavedStateHandle) : ViewModel() {
    val state: StateFlow<EpisodeUiState> = repository.observeEpisode(saved.get<String>(ID).orEmpty()).map { EpisodeUiState(it, isLoading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), EpisodeUiState())

    /** Pauses it if it is the one that sounds. */
    fun toggle() {
        val row = state.value.row ?: return
        if (player.onAir.value?.episodeId == row.episode.id) player.toggle() else player.play(row)
    }

    companion object {
        const val ID = "episode"
    }
}

/** All that is known about a station, and the songs that were heard on it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationScreen(viewModel: StationViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val onAir by viewModel.player.onAir.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    var isDeleting by remember { mutableStateOf(false) }
    var searched by rememberSaveable { mutableStateOf<String?>(null) }
    val station = state.station
    val current = onAir?.takeIf { it.stationId == station?.id }
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.radio_station)) },
            navigationIcon = { BackButton(onBack) },
            actions = {
                if (station == null) return@TopAppBar
                if (station.isOwn) {
                    IconButton(onClick = { isDeleting = true }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.radio_delete)) }
                }
                IconButton(onClick = viewModel::toggleFavorite) {
                    Icon(
                        if (station.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(if (station.isFavorite) R.string.favorite_remove else R.string.favorite)
                    )
                }
            }
        )
        if (station == null) {
            if (!state.isLoading) Hint(stringResource(R.string.broadcast_gone))
            return@Column
        }
        InfoColumn {
            val details = state.details
            InfoHeader(station.name, listOfNotNull(details?.state, station.countryText.takeIf { it.isNotEmpty() }).joinToString(", "), station.coverUrl, Icons.Outlined.Radio)
            PlayInfoButton(isOn = current?.isOn == true, isStation = true, label = stringResource(R.string.radio_listen), onClick = viewModel::toggle)
            if (current != null) {
                Status(current)
                current.status.song?.let { Fact(R.string.radio_song_now, it) }
            }
            if (station.tags.isNotEmpty()) Fact(R.string.radio_genre, station.tags)
            details?.languages?.let { Fact(R.string.radio_language, it) }
            val quality = listOfNotNull(
                station.codec.takeIf { it.isNotEmpty() }, station.bitrateKbps.takeIf { it > 0 }?.let { "$it kbps" }, "HLS".takeIf { station.isHls }
            )
            if (quality.isNotEmpty()) Fact(R.string.radio_quality, quality.joinToString(" · "))
            if (details != null) {
                val numbers = NumberFormat.getIntegerInstance()
                Fact(R.string.radio_popularity, stringResource(R.string.radio_popularity_value, numbers.format(details.clicks), numbers.format(details.votes)))
            }
            if (station.isOwn) Fact(R.string.radio_add_address, station.streamUrl)
            details?.homepage?.let { OpenPageButton(it, R.string.broadcast_open_site) }
            if (state.songs.isNotEmpty()) {
                Text(
                    stringResource(R.string.radio_songs_here).uppercase(), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)
                )
                state.songs.forEach { song ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { searched = IcyTitle.searchText(song.title) }.heightIn(min = 48.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.bodyMedium)
                            Text(dayOf(song.heardAtMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.radio_find_song), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
    if (isDeleting && station != null) {
        Question(
            text = stringResource(R.string.radio_delete_question, station.name),
            accept = stringResource(R.string.delete),
            onAccept = {
                isDeleting = false
                viewModel.delete()
                onBack()
            },
            onDismiss = { isDeleting = false }
        )
    }
    searched?.let { query ->
        SongSearchSheet(
            tracks = tracks,
            startingQuery = query,
            onPlay = { found, index ->
                searched = null
                viewModel.playSongs(found, index)
                onOpenNowPlaying()
            },
            onDismiss = { searched = null }
        )
    }
}

/** An episode with its whole description. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeScreen(viewModel: EpisodeInfoViewModel, onBack: () -> Unit, onOpenPodcast: (PodcastEntity) -> Unit) {
    val actions: EpisodeViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val onAir by viewModel.player.onAir.collectAsStateWithLifecycle()
    val downloading by actions.downloading.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.episode_title)) }, navigationIcon = { BackButton(onBack) })
        val row = state.row
        if (row == null) {
            if (!state.isLoading) Hint(stringResource(R.string.broadcast_gone))
            return@Column
        }
        val episode = row.episode
        val current = onAir?.takeIf { it.episodeId == episode.id }
        InfoColumn {
            InfoHeader(episode.title, row.podcastTitle, row.coverUrl, Icons.Outlined.Podcasts)
            PlayInfoButton(
                isOn = current?.isOn == true,
                isStation = false,
                label = if (episode.positionMs > 0L) stringResource(R.string.episode_go_on, DurationFormatter.formatMs(episode.positionMs)) else stringResource(R.string.play),
                onClick = viewModel::toggle
            )
            if (current != null) Status(current)
            if (episode.positionMs > 0L && episode.durationMs > 0L) {
                LinearProgressIndicator(progress = { (episode.positionMs.toFloat() / episode.durationMs).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
            if (episode.publishedAtMs > 0L) Fact(R.string.episode_date, dayOf(episode.publishedAtMs))
            if (episode.durationMs > 0L) Fact(R.string.episode_duration, DurationFormatter.formatMs(episode.durationMs))
            if (episode.isPlayed) Text(stringResource(R.string.episode_played), style = MaterialTheme.typography.bodyMedium)
            val isDownloading = episode.id in downloading
            TextButton(
                onClick = { if (episode.filePath != null) actions.deleteDownload(episode) else actions.download(row) },
                enabled = !isDownloading
            ) {
                Icon(if (episode.filePath != null) Icons.Outlined.Delete else Icons.Outlined.Download, contentDescription = null)
                Text(
                    when {
                        isDownloading -> stringResource(R.string.episode_downloading, ((downloading[episode.id] ?: 0f) * 100).toInt())
                        episode.filePath != null -> stringResource(R.string.episode_delete_download)
                        else -> stringResource(R.string.episode_download)
                    },
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            TextButton(onClick = { actions.setPlayed(episode, !episode.isPlayed) }) {
                Text(stringResource(if (episode.isPlayed) R.string.episode_mark_unplayed else R.string.episode_mark_played))
            }
            TextButton(onClick = { onOpenPodcast(PodcastEntity(episode.feedUrl, row.podcastTitle, coverUrl = row.podcastCoverUrl)) }) {
                Text(stringResource(R.string.podcast_open))
            }
            if (episode.description.isNotEmpty()) {
                Column {
                    Text(
                        stringResource(R.string.episode_description).uppercase(), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ForeignText(episode.description, collapsedLines = Int.MAX_VALUE)
                }
            }
        }
    }
}

@Composable
private fun InfoColumn(content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalXpiderTokens.current
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = tokens.spaceMd, end = tokens.spaceMd, top = tokens.spaceSm, bottom = tokens.floatingPlayerSpace),
        content = content
    )
}

@Composable
private fun InfoHeader(title: String, detail: String, coverUrl: String?, placeholder: ImageVector) {
    val tokens = LocalXpiderTokens.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
        WebPicture(listOfNotNull(coverUrl), placeholder, RoundedCornerShape(tokens.radiusAlbumArt), Modifier.size(120.dp))
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceXs), modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 5, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlayInfoButton(isOn: Boolean, isStation: Boolean, label: String, onClick: () -> Unit) =
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Icon(if (!isOn) Icons.Outlined.PlayArrow else if (isStation) Icons.Outlined.Stop else Icons.Outlined.Pause, contentDescription = null)
        Text(
            (if (!isOn) label else stringResource(if (isStation) R.string.radio_stop else R.string.pause)).uppercase(),
            modifier = Modifier.padding(start = 8.dp)
        )
    }

/** A piece of information under its name. */
@Composable
internal fun Fact(@StringRes label: Int, value: String) = Column {
    Text(stringResource(label).uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodyMedium)
}
