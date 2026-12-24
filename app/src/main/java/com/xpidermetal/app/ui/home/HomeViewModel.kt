package com.xpidermetal.app.ui.home

import kotlinx.coroutines.launch
import java.time.YearMonth
import com.xpidermetal.app.data.repository.RecapRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.core.model.Album
import com.xpidermetal.app.core.model.Artist
import com.xpidermetal.app.core.model.EqPreset
import com.xpidermetal.app.core.model.SurpriseEra
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.UnifiedLibrary
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.DetectedMood
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.repository.MoodRepository
import com.xpidermetal.app.player.PlayerController
import com.xpidermetal.app.player.SleepTimerManager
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

@HiltViewModel
class HomeViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
    settingsRepository: AppSettingsRepository,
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
