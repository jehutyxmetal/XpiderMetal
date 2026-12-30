package com.jehutyx.apps.xpidermetal.ui.broadcast

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.RadioFilter
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.broadcast.HeavyGenre
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastCategory
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastDirectory
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastFeed
import com.jehutyx.apps.xpidermetal.data.broadcast.RadioDirectory
import com.jehutyx.apps.xpidermetal.data.broadcast.StationGroup
import com.jehutyx.apps.xpidermetal.data.broadcast.StationQuery
import com.jehutyx.apps.xpidermetal.data.broadcast.isWebAddress
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryEntity
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryRow
import com.jehutyx.apps.xpidermetal.data.db.BroadcastSongEntity
import com.jehutyx.apps.xpidermetal.data.db.EpisodeRow
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEpisodeEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import com.jehutyx.apps.xpidermetal.player.BroadcastPlayer
import com.jehutyx.apps.xpidermetal.player.OnAir
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private const val KEEP_MS = 5_000L

/** Time to write the next letter before looking for it. */
private const val TYPING_MS = 600L

data class RadioUiState(
    val query: String = "",
    val tag: String = HeavyGenre.METAL.radioTag,
    val filter: RadioFilter = RadioFilter(),
    val phoneCountry: String = "",
    /** Those of the country of the phone. Empty if another one was chosen. */
    val near: List<RadioStationEntity> = emptyList(),
    val stations: List<RadioStationEntity> = emptyList(),
    val isLoading: Boolean = true,
    val hasMore: Boolean = false,
    val hasFailed: Boolean = false
)

/** What a list to choose from offers. Null while it is being read. */
data class RadioGroups(val groups: List<StationGroup>? = null, val hasFailed: Boolean = false)

@HiltViewModel
class RadioViewModel @Inject constructor(
    private val repository: BroadcastRepository,
    private val directory: RadioDirectory,
    private val settingsRepository: AppSettingsRepository,
    val player: BroadcastPlayer
) : ViewModel() {
    private val _state = MutableStateFlow(RadioUiState(phoneCountry = repository.phoneCountry))
    val state: StateFlow<RadioUiState> = _state.asStateFlow()

    /** The favorites, and those that the user added. */
    val mine: StateFlow<List<RadioStationEntity>> = combine(repository.favoriteStations, repository.ownStations) { favorites, own ->
        (favorites + own).distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())

    private val _groups = MutableStateFlow(RadioGroups())
    val groups: StateFlow<RadioGroups> = _groups.asStateFlow()

    private val _isAdding = MutableStateFlow(false)
    val isAdding: StateFlow<Boolean> = _isAdding.asStateFlow()

    private var searchJob: Job? = null
    private var groupsJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.radioFilter.collect { filter ->
                _state.update { it.copy(filter = filter) }
                search()
            }
        }
    }

    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
        search(afterMs = TYPING_MS)
    }

    fun setTag(tag: String) {
        _state.update { it.copy(tag = tag, query = "") }
        search()
    }

    fun setFilter(filter: RadioFilter) {
        viewModelScope.launch { settingsRepository.setRadioFilter(filter) }
    }

    fun search(afterMs: Long = 0L) {
        searchJob?.cancel()
        _state.update { it.copy(near = emptyList(), stations = emptyList(), isLoading = true, hasFailed = false, hasMore = false) }
        searchJob = viewModelScope.launch {
            delay(afterMs)
            try {
                coroutineScope {
                    val here = _state.value.phoneCountry
                    val query = queryOf(_state.value)
                    // The country of the phone goes first, and then the whole world
                    val near = if (query.countryCode.isEmpty()) async { directory.search(query.copy(countryCode = here), NEAR) } else null
                    val all = directory.search(query, PAGE)
                    _state.update { state ->
                        state.copy(
                            near = near?.await().orEmpty(),
                            stations = if (near == null) all else all.filter { it.countryCode != here },
                            isLoading = false,
                            // The repeated ones are already out, so a page can come shorter
                            hasMore = all.size > PAGE / 2
                        )
                    }
                }
                offset = PAGE
            } catch (_: IOException) {
                _state.update { it.copy(isLoading = false, hasFailed = true) }
            }
        }
    }

    private var offset = 0

    fun loadMore() {
        val state = _state.value
        if (state.isLoading || !state.hasMore) return
        _state.update { it.copy(isLoading = true) }
        searchJob = viewModelScope.launch {
            try {
                val more = directory.search(queryOf(state), PAGE, offset)
                offset += PAGE
                _state.update { now ->
                    val known = (now.near + now.stations).flatMapTo(HashSet()) { listOf(it.id, it.streamUrl) }
                    now.copy(
                        stations = now.stations + more.filter { it.id !in known && it.streamUrl !in known },
                        isLoading = false,
                        hasMore = more.size > PAGE / 2
                    )
                }
            } catch (_: IOException) {
                _state.update { it.copy(isLoading = false, hasMore = false, hasFailed = true) }
            }
        }
    }

    /** A name is looked for in all the genres. */
    private fun queryOf(state: RadioUiState) = StationQuery(
        name = state.query, tag = if (state.query.isBlank()) state.tag else "", countryCode = state.filter.countryCode,
        language = state.filter.language, minKbps = state.filter.minKbps
    )

    /** Its screen shows it at once with what is known here. */
    fun open(station: RadioStationEntity) = repository.open(station)

    fun loadGroups(kind: GroupKind) {
        groupsJob?.cancel()
        _groups.value = RadioGroups()
        groupsJob = viewModelScope.launch {
            _groups.value = try {
                RadioGroups(
                    when (kind) {
                        GroupKind.GENRE -> directory.genres()
                        GroupKind.COUNTRY -> directory.countries()
                        GroupKind.LANGUAGE -> directory.languages()
                    }
                )
            } catch (_: IOException) {
                RadioGroups(hasFailed = true)
            }
        }
    }

    fun toggleFavorite(station: RadioStationEntity) {
        viewModelScope.launch { repository.toggleFavorite(station) }
    }

    /** @param onDone null if it was added, or why it was not */
    fun addStation(name: String, address: String, onDone: (Int?) -> Unit) {
        if (_isAdding.value) return
        _isAdding.value = true
        viewModelScope.launch {
            val failure = try {
                repository.addStation(name, address)
                null
            } catch (_: IOException) {
                R.string.radio_add_failed
            }
            _isAdding.value = false
            onDone(failure)
        }
    }

    private companion object {
        const val PAGE = 60
        const val NEAR = 30
    }
}

enum class GroupKind(@StringRes val title: Int) { GENRE(R.string.radio_genre), COUNTRY(R.string.radio_country), LANGUAGE(R.string.radio_language) }

/** What is shown of the directory of podcasts. */
sealed interface PodcastTopic {
    data class Heavy(val genre: HeavyGenre) : PodcastTopic
    data class Category(val category: PodcastCategory) : PodcastTopic
}

data class PodcastsUiState(
    val query: String = "",
    val topic: PodcastTopic = PodcastTopic.Heavy(HeavyGenre.METAL),
    val results: List<PodcastEntity> = emptyList(),
    val isLoading: Boolean = true,
    val hasFailed: Boolean = false,
    val isRefreshing: Boolean = false,
    /** Podcasts of the user that didn't answer. */
    val failedFeeds: Int = 0
) {
    /** The address of a feed, if that is what was written. */
    val feedUrl: String? get() = query.trim().takeIf { isWebAddress(it) && ' ' !in it && it.substringAfter("://").contains('.') }
}

@HiltViewModel
class PodcastsViewModel @Inject constructor(private val repository: BroadcastRepository, private val directory: PodcastDirectory) : ViewModel() {
    private val _state = MutableStateFlow(PodcastsUiState())
    val state: StateFlow<PodcastsUiState> = _state.asStateFlow()
    val subscriptions: StateFlow<List<PodcastEntity>> = repository.subscriptions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())
    val latest: StateFlow<List<EpisodeRow>> = repository.latestEpisodes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())
    val downloads: StateFlow<List<EpisodeRow>> = repository.downloads.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())
    private var searchJob: Job? = null

    init {
        search()
        refresh(isForced = false)
    }

    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
        search(TYPING_MS)
    }

    fun setTopic(topic: PodcastTopic) {
        _state.update { it.copy(topic = topic, query = "") }
        search()
    }

    fun search(afterMs: Long = 0L) {
        searchJob?.cancel()
        _state.update { it.copy(results = emptyList(), isLoading = it.feedUrl == null, hasFailed = false) }
        val state = _state.value
        if (state.feedUrl != null) return
        searchJob = viewModelScope.launch {
            delay(afterMs)
            try {
                val country = repository.phoneCountry
                val found = when {
                    state.query.isNotBlank() -> directory.search(state.query, country)
                    state.topic is PodcastTopic.Heavy -> directory.search(state.topic.genre.podcastTerm.orEmpty(), country, onlyMusic = true)
                    else -> directory.top((state.topic as PodcastTopic.Category).category, country)
                }
                _state.update { it.copy(results = found, isLoading = false) }
            } catch (_: IOException) {
                _state.update { it.copy(isLoading = false, hasFailed = true) }
            }
        }
    }

    fun refresh(isForced: Boolean = true) {
        if (_state.value.isRefreshing) return
        _state.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val failed = repository.refreshSubscriptions(isForced)
            _state.update { it.copy(isRefreshing = false, failedFeeds = failed) }
        }
    }
}

/** What can be done with an episode, wherever it is. */
@HiltViewModel
class EpisodeViewModel @Inject constructor(
    private val repository: BroadcastRepository,
    val player: BroadcastPlayer,
    tasks: TaskQueue
) : ViewModel() {
    /** How far each download is, by its episode. Null until it begins. */
    val downloading: StateFlow<Map<String, Float?>> = tasks.tasks.map { all ->
        all.filter { it.kind == TaskKind.EPISODE && it.isActive }.associate { it.id.split('/')[1] to it.progress }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyMap())

    fun download(row: EpisodeRow) = repository.download(row)

    fun deleteDownload(episode: PodcastEpisodeEntity) {
        viewModelScope.launch { repository.deleteDownload(episode) }
    }

    fun setPlayed(episode: PodcastEpisodeEntity, isPlayed: Boolean) {
        viewModelScope.launch { repository.setPlayed(episode, isPlayed) }
    }
}

data class PodcastUiState(
    val podcast: PodcastEntity,
    val episodes: List<EpisodeRow>,
    val isLoading: Boolean,
    val hasFailed: Boolean,
    /** Null until its feed is read. */
    val feed: PodcastFeed.Content? = null
)

@HiltViewModel
class PodcastViewModel @Inject constructor(private val repository: BroadcastRepository, saved: SavedStateHandle) : ViewModel() {
    private val feedUrl: String = saved.get<String>(FEED).orEmpty()

    /** What the directory said, until its feed is read. */
    private val known = PodcastEntity(feedUrl, saved.get<String>(TITLE).orEmpty(), saved.get<String>(AUTHOR).orEmpty(), saved.get<String>(COVER)?.ifEmpty { null })
    private val loading = MutableStateFlow(true to false)
    private val feed = MutableStateFlow<PodcastFeed.Content?>(null)

    val state: StateFlow<PodcastUiState> = combine(repository.observePodcast(feedUrl), repository.observeEpisodes(feedUrl), loading, feed) { podcast, episodes, now, feed ->
        val shown = podcast ?: known
        PodcastUiState(shown, episodes.map { EpisodeRow(it, shown.title, shown.coverUrl) }, isLoading = now.first, hasFailed = now.second, feed = feed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), PodcastUiState(known, emptyList(), isLoading = true, hasFailed = false))

    init {
        refresh()
    }

    fun refresh() {
        loading.value = true to false
        viewModelScope.launch {
            loading.value = false to try {
                feed.value = repository.refresh(feedUrl)
                false
            } catch (_: IOException) {
                true
            }
        }
    }

    fun toggleSubscription() {
        val podcast = state.value.podcast
        viewModelScope.launch { repository.setSubscribed(podcast, !podcast.isSubscribed) }
    }

    companion object {
        const val FEED = "feed"
        const val TITLE = "title"
        const val AUTHOR = "author"
        const val COVER = "cover"
    }
}

@HiltViewModel
class BroadcastHistoryViewModel @Inject constructor(
    private val repository: BroadcastRepository,
    private val libraryRepository: LibraryRepository,
    private val playerController: PlayerController
) : ViewModel() {
    val stations: StateFlow<List<BroadcastHistoryRow>?> = repository.history(isPodcast = false).stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), null)
    val episodes: StateFlow<List<BroadcastHistoryRow>?> = repository.history(isPodcast = true).stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), null)

    /** By the entry in which they were heard. */
    val songs: StateFlow<Map<Long, List<BroadcastSongEntity>>> = repository.songs.map { all -> all.groupBy { it.historyId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyMap())
    val tracks: StateFlow<List<Track>> = libraryRepository.allTracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())

    fun playSongs(tracks: List<Track>, index: Int) = playerController.playTracks(tracks, index)

    fun delete(entry: BroadcastHistoryEntity) {
        viewModelScope.launch { repository.deleteHistory(entry.id) }
    }

    fun clear(isPodcast: Boolean) {
        viewModelScope.launch { repository.clearHistory(isPodcast) }
    }
}

/** For its full screen, its bar and the card of Home. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnAirViewModel @Inject constructor(
    private val repository: BroadcastRepository,
    private val libraryRepository: LibraryRepository,
    private val playerController: PlayerController,
    val player: BroadcastPlayer
) : ViewModel() {
    val onAir: StateFlow<OnAir?> = player.onAir
    val lastHeard: StateFlow<BroadcastHistoryEntity?> = repository.lastHeard.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), null)

    /** Goes on with [entry], or stops it if it sounds now. [onGone] is for one that can't be played anymore. */
    fun toggle(entry: BroadcastHistoryEntity, onGone: () -> Unit) {
        if (onAir.value?.isOf(entry) == true) return player.toggle()
        viewModelScope.launch {
            val station = if (entry.isPodcast) null else repository.station(entry.itemId)
            val episode = if (entry.isPodcast) repository.episode(entry.itemId) else null
            when {
                station != null -> player.play(station)
                episode != null -> player.play(episode)
                else -> onGone()
            }
        }
    }

    val station: StateFlow<RadioStationEntity?> = player.onAir.map { it?.stationId }.distinctUntilChanged()
        .flatMapLatest { id -> id?.let(repository::observeStation) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), null)
    val episode: StateFlow<EpisodeRow?> = player.onAir.map { it?.episodeId }.distinctUntilChanged()
        .flatMapLatest { id -> id?.let(repository::observeEpisode) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), null)
    val tracks: StateFlow<List<Track>> = libraryRepository.allTracks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())

    fun toggleFavorite() {
        val station = station.value ?: return
        viewModelScope.launch { repository.toggleFavorite(station) }
    }

    fun deleteStation() {
        val station = station.value ?: return
        player.close()
        viewModelScope.launch { repository.deleteStation(station) }
    }

    fun goBackToMusic() = playerController.goBackToMusic()

    fun playSongs(tracks: List<Track>, index: Int) = playerController.playTracks(tracks, index)
}

internal fun OnAir.isOf(entry: BroadcastHistoryEntity): Boolean = entry.itemId == if (entry.isPodcast) episodeId else stationId
