package com.jehutyx.apps.xpidermetal.ui.home

import com.jehutyx.apps.xpidermetal.data.repository.SkippedSong
import com.jehutyx.apps.xpidermetal.data.repository.SkipRepository
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import com.jehutyx.apps.xpidermetal.ui.vis.VisUiState
import com.jehutyx.apps.xpidermetal.core.util.BirthdaySongs
import com.jehutyx.apps.xpidermetal.core.model.isBirthday
import com.jehutyx.apps.xpidermetal.core.model.ageOn
import com.jehutyx.apps.xpidermetal.core.model.bornIn
import com.jehutyx.apps.xpidermetal.core.model.HomeLayout
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import kotlinx.coroutines.launch
import java.time.YearMonth
import com.jehutyx.apps.xpidermetal.data.repository.RecapRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Artist
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.core.model.SurpriseEra
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.DetectedMood
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.repository.MoodRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.player.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.random.Random

data class HomeUiState(
    val isLoading: Boolean = true,
    val tracks: List<Track> = emptyList(),
    /** A song in both places counts in both. */
    val localCount: Int = 0,
    val jellyfinCount: Int = 0,
    val hasJellyfin: Boolean = false,
    val lastPlayed: Track? = null,
    val recentlyAdded: List<Track> = emptyList(),
    val recentAlbums: List<Album> = emptyList(),
    val favoriteTracks: List<Track> = emptyList(),
    val favoriteAlbums: List<Album> = emptyList(),
    val favoriteArtists: List<Artist> = emptyList(),
    /** Some of them, always the same ones until the app is opened again. */
    val neverPlayed: List<Track> = emptyList(),
    val totalPlays: Int = 0,
    val eraCounts: Map<SurpriseEra, Int> = emptyMap()
)

data class BirthdayParty(val age: Int, val songs: List<Track>)

@HiltViewModel
class HomeViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
    settingsRepository: AppSettingsRepository,
    visRepository: VisRepository,
    skipRepository: SkipRepository,
    songAnalysis: SongAnalysisRepository,
    moodRepository: MoodRepository,
    private val recapRepository: RecapRepository,
    val playerController: PlayerController,
    val sleepTimerManager: SleepTimerManager
) : ViewModel() {

    private val seed = Random.nextLong()

    private val listening = combine(libraryRepository.recentHistory, libraryRepository.listeningStats, ::Pair)

    private val favorites = combine(libraryRepository.favorites, libraryRepository.collectionFavorites, ::Pair)

    val uiState: StateFlow<HomeUiState> = combine(
        libraryRepository.allTracks,
        libraryRepository.hasJellyfin,
        listening,
        favorites
    ) { tracks, hasJellyfin, (history, stats), (favoriteTracks, marked) ->
        val albums = marked.markAlbums(UnifiedLibrary.albums(tracks))
        val addedAt = tracks.groupingBy { it.albumId }.fold(0L) { latest, track -> maxOf(latest, track.dateAddedSec) }
        HomeUiState(
            isLoading = false,
            tracks = tracks,
            localCount = tracks.count { !it.isRemote },
            jellyfinCount = tracks.count { it.isInJellyfin },
            hasJellyfin = hasJellyfin,
            recentAlbums = albums.sortedByDescending { addedAt[it.id] }.take(CARDS),
            favoriteTracks = favoriteTracks,
            favoriteAlbums = albums.filter { it.isFavorite },
            favoriteArtists = marked.markArtists(UnifiedLibrary.artists(tracks)).filter { it.isFavorite },
            // Each song keeps its place when others leave
            neverPlayed = stats.neverPlayed.sortedBy { (it.id xor seed) * SCRAMBLE }.take(CARDS),
            totalPlays = stats.totalPlays,
            lastPlayed = history.firstOrNull(),
            recentlyAdded = tracks
                .sortedWith(compareByDescending<Track> { it.dateAddedSec }.thenByDescending { it.id })
                .take(CARDS),
            eraCounts = SurpriseEra.entries.associateWith { era -> tracks.count(era::matches) }
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Null until it is read, so that nothing jumps around. */
    val layout: StateFlow<HomeLayout?> = settingsRepository.homeLayout
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val vis: StateFlow<VisUiState> = combine(visRepository.songs, visRepository.profile, ::VisUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisUiState())

    /** Those that the user has not decided about yet. */
    val skipped: StateFlow<List<SkippedSong>> = skipRepository.songs.map { songs -> songs.filter { !it.isKept }.take(CARDS) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The generation of the user, if they told when they were born. */
    val yourEra: StateFlow<SurpriseEra?> = settingsRepository.birthday.map { day -> day?.let { SurpriseEra.bornIn(it.year) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Looked at again each time that Home is opened, because the day changes. */
    private val today = MutableStateFlow(LocalDate.now())

    /** Only on the day itself. */
    val party: StateFlow<BirthdayParty?> = combine(
        settingsRepository.birthday, today, libraryRepository.allTracks, visRepository.ids, songAnalysis.features
    ) { birthday, today, tracks, vis, features ->
        if (birthday == null || !isBirthday(birthday, today)) return@combine null
        BirthdayParty(ageOn(birthday, today), BirthdaySongs.pick(tracks, vis, features, birthday, today))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshDay() {
        today.value = LocalDate.now()
    }

    fun celebrate() {
        party.value?.songs?.let(playerController::playInOrder)
    }

    val isAutoEq: StateFlow<Boolean> = settingsRepository.audioSettings.map { it.isAuto }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** The preset in use, or null while the equalizer is off. */
    val activeEqPreset: StateFlow<EqPreset?> = settingsRepository.audioSettings
        .map { settings -> settings.eqPreset.takeIf { settings.eqEnabled } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while there is nothing to know it from. */
    val mood: StateFlow<DetectedMood?> = moodRepository.current
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The month whose summary is announced, or null. */
    val recapMonth: StateFlow<YearMonth?> = recapRepository.toAnnounce
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun closeRecap(month: YearMonth) {
        viewModelScope.launch { recapRepository.close(month) }
    }

    fun surprise(era: SurpriseEra) {
        playerController.playShuffled(uiState.value.tracks.filter(era::matches))
    }

    fun play(tracks: List<Track>, index: Int) {
        playerController.playTracks(tracks, index)
    }

    /** Goes on with the album or whatever is loaded; otherwise plays just that song. */
    fun playLast() {
        val last = uiState.value.lastPlayed ?: return
        val playback = playerController.state.value
        if (playback.currentTrack?.id != last.id) {
            playerController.playTracks(listOf(last))
        } else if (!playback.isPlaying) {
            playerController.playPause()
        }
    }

    private companion object {
        const val CARDS = 20
        const val SCRAMBLE = -7046029254386353131L
    }
}
