package com.jehutyx.apps.xpidermetal.ui.broadcast

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.broadcast.HeavyGenre
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastDirectory
import com.jehutyx.apps.xpidermetal.data.broadcast.RadioDirectory
import com.jehutyx.apps.xpidermetal.data.broadcast.StationQuery
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.player.BroadcastPlayer
import com.jehutyx.apps.xpidermetal.ui.library.SelectableChip
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private const val FIRST_STATIONS = 6

/** A list that comes from a directory. */
data class Found<T>(val items: List<T> = emptyList(), val isLoading: Boolean = true, val hasFailed: Boolean = false)

data class SpanishUiState(
    val genre: HeavyGenre = HeavyGenre.METAL,
    val stations: Found<RadioStationEntity> = Found(),
    val podcasts: Found<PodcastEntity> = Found()
)

/** The stations and the podcasts in Spanish. Each directory goes on its own: one can fail, or take longer, without the other. */
@HiltViewModel
class SpanishViewModel @Inject constructor(
    private val repository: BroadcastRepository,
    private val radio: RadioDirectory,
    private val podcasts: PodcastDirectory,
    val player: BroadcastPlayer
) : ViewModel() {
    private val _state = MutableStateFlow(SpanishUiState())
    val state: StateFlow<SpanishUiState> = _state.asStateFlow()
    val favorites: StateFlow<Set<String>> = repository.favoriteStations.map { all -> all.mapTo(HashSet()) { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())
    private var stationsJob: Job? = null
    private var podcastsJob: Job? = null

    init {
        loadStations()
        loadPodcasts()
    }

    fun setGenre(genre: HeavyGenre) {
        if (genre == _state.value.genre) return
        _state.update { it.copy(genre = genre) }
        loadStations()
        loadPodcasts()
    }

    fun loadStations() {
        stationsJob?.cancel()
        val genre = _state.value.genre
        stationsJob = load({ found -> _state.update { it.copy(stations = found) } }) {
            radio.search(StationQuery(tag = genre.radioTag, language = RadioDirectory.SPANISH), STATIONS)
        }
    }

    fun loadPodcasts() {
        podcastsJob?.cancel()
        val genre = _state.value.genre
        podcastsJob = load({ found -> _state.update { it.copy(podcasts = found) } }) {
            podcasts.inSpanish(genre.spanishTerm.orEmpty(), repository.phoneCountry)
        }
    }

    private fun <T> load(show: (Found<T>) -> Unit, read: suspend () -> List<T>): Job {
        show(Found())
        return viewModelScope.launch {
            show(
                try {
                    Found(read(), isLoading = false)
                } catch (_: IOException) {
                    // Stopping a request also fails, and that must not cover what came after it
                    ensureActive()
                    Found(isLoading = false, hasFailed = true)
                }
            )
        }
    }

    /** Its screen shows it at once with what is known here. */
    fun open(station: RadioStationEntity) = repository.open(station)

    fun toggleFavorite(station: RadioStationEntity) {
        viewModelScope.launch { repository.toggleFavorite(station) }
    }

    private companion object {
        const val STATIONS = 100
    }
}

@Composable
internal fun SpanishTab(viewModel: SpanishViewModel, onOpenStation: (String) -> Unit, onOpenPodcast: (PodcastEntity) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val onAir by viewModel.player.onAir.collectAsStateWithLifecycle()
    var showsAll by rememberSaveable(state.genre) { mutableStateOf(false) }
    val stations = state.stations.items

    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = LocalXpiderTokens.current.floatingPlayerSpace), modifier = Modifier.fillMaxSize()) {
        item {
            Chips {
                items(HeavyGenre.inSpanish) { genre -> SelectableChip(genre == state.genre, genre.label) { viewModel.setGenre(genre) } }
            }
        }
        item { ListLabel(stringResource(R.string.broadcast_radio)) }
        items(if (showsAll) stations else stations.take(FIRST_STATIONS), key = { it.id }) { station ->
            StationRow(
                station = station,
                isOnAir = onAir?.stationId == station.id,
                isFavorite = station.id in favorites,
                onClick = {
                    viewModel.open(station)
                    onOpenStation(station.id)
                },
                onPlay = { viewModel.player.play(station) },
                onFavorite = { viewModel.toggleFavorite(station) }
            )
        }
        if (!showsAll && stations.size > FIRST_STATIONS) {
            item { TextButton(onClick = { showsAll = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.show_more).uppercase()) } }
        }
        endingOf(state.stations, R.string.radio_none, viewModel::loadStations)
        item { ListLabel(stringResource(R.string.broadcast_podcasts)) }
        items(state.podcasts.items, key = { it.feedUrl }) { podcast ->
            ItemRow(podcast.title, podcast.author, "", podcast.coverUrl, Icons.Outlined.Podcasts, isOnAir = false, onClick = { onOpenPodcast(podcast) })
        }
        endingOf(state.podcasts, R.string.podcast_none, viewModel::loadPodcasts)
    }
}

private fun LazyListScope.endingOf(found: Found<*>, emptyText: Int, onRetry: () -> Unit) =
    ending(found.isLoading, found.hasFailed, found.items.isEmpty(), emptyText, onRetry)
