package com.jehutyx.apps.xpidermetal.ui.recap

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.MonthRecap
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.data.repository.RecapRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import com.jehutyx.apps.xpidermetal.ui.components.grouped
import com.jehutyx.apps.xpidermetal.ui.library.SectionActions
import com.jehutyx.apps.xpidermetal.ui.mood.icon
import com.jehutyx.apps.xpidermetal.ui.mood.label
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.sleep.sleepDuration
import com.jehutyx.apps.xpidermetal.ui.stats.Entry
import com.jehutyx.apps.xpidermetal.ui.stats.Figure
import com.jehutyx.apps.xpidermetal.ui.stats.Title
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

private const val TOP = 10
private const val MOODS = 4

/** @param previous the closest month before this one with something to tell */
data class RecapUiState(val recap: MonthRecap, val previous: YearMonth?, val next: YearMonth?)

@HiltViewModel
class RecapViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    recapRepository: RecapRepository,
    val playerController: PlayerController
) : ViewModel() {
    private val month = saved.getStateFlow(MONTH, YearMonth.now().toString())

    /** Null while it loads. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<RecapUiState?> = month.flatMapLatest { text ->
        val shown = runCatching { YearMonth.parse(text) }.getOrDefault(YearMonth.now())
        combine(recapRepository.recapOf(shown), recapRepository.months) { recap, months ->
            val current = YearMonth.now()
            val all = (months + current).filter { it <= current }
            RecapUiState(recap, previous = all.filter { it < shown }.maxOrNull(), next = all.filter { it > shown }.minOrNull())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun show(month: YearMonth) {
        saved[MONTH] = month.toString()
    }

    companion object {
        const val MONTH = "month"
    }
}

/** Such as "December 2026". */
@Composable
internal fun monthName(month: YearMonth): String {
    val locale: Locale = LocalConfiguration.current.locales[0]
    return month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapScreen(
    viewModel: RecapViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSleepHistory: () -> Unit
) {
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.recap_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        )
        val state = loaded ?: return@Column
        MonthHeader(state, viewModel::show)
        Recap(
            recap = state.recap,
            onPlay = { tracks, index ->
                viewModel.playerController.playTracks(tracks, index)
                onOpenNowPlaying()
            },
            onPlayAll = { tracks, isShuffled ->
                if (isShuffled) viewModel.playerController.playShuffled(tracks) else viewModel.playerController.playInOrder(tracks)
                onOpenNowPlaying()
            },
            onOpenArtist = onOpenArtist,
            onOpenSleepHistory = onOpenSleepHistory
        )
    }
}

@Composable
private fun MonthHeader(state: RecapUiState, onShow: (YearMonth) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { state.previous?.let(onShow) }, enabled = state.previous != null) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = stringResource(R.string.recap_previous_month))
        }
        Text(
            text = monthName(state.recap.month),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = { state.next?.let(onShow) }, enabled = state.next != null) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(R.string.recap_next_month))
        }
    }
}

@Composable
private fun Recap(
    recap: MonthRecap,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayAll: (List<Track>, isShuffled: Boolean) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSleepHistory: () -> Unit
) {
    val stats = recap.stats
    val songs = stats.topTracks.take(TOP)
    val tracks = songs.map { it.first }
    LazyColumn(contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp)) {
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(grouped(stats.totalPlays), style = MaterialTheme.typography.displaySmall)
                Text(
                    text = stringResource(R.string.stats_total_plays).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.padding(top = 20.dp)) {
                    Figure(stats.playedSongs, R.string.stats_songs, Modifier.weight(1f))
                    Figure(stats.playedArtists, R.string.stats_artists, Modifier.weight(1f))
                }
                if (stats.totalPlays == 0) {
                    Text(
                        text = stringResource(R.string.recap_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
            }
        }

        if (recap.moods.isNotEmpty()) {
            item { Title(stringResource(R.string.recap_moods)) }
            items(recap.moods.take(MOODS), key = { it.first }) { (mood, share) -> MoodShare(mood, share) }
            item {
                Text(
                    text = stringResource(R.string.mood_phone_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        item { Title(stringResource(R.string.recap_sleep)) }
        item {
            OptionRow(
                icon = Icons.Outlined.Bedtime,
                title = sleepDuration(recap.sleepMs),
                detail = pluralStringResource(R.plurals.recap_sleep_times, recap.sleepTimes, recap.sleepTimes),
                onClick = onOpenSleepHistory
            )
        }

        if (songs.isNotEmpty()) {
            item { Title(stringResource(R.string.stats_top_songs)) }
            item { SectionActions(isEnabled = true, onPlay = { onPlayAll(tracks, it) }) }
            itemsIndexed(songs, key = { _, (track) -> "song:${track.id}" }) { index, (track, count) ->
                Entry(track.title, track.artist, track.albumArtUri, track, rank = index + 1, count = count) { onPlay(tracks, index) }
            }
            item { Title(stringResource(R.string.stats_top_artists)) }
            itemsIndexed(stats.topArtists.take(TOP), key = { _, artist -> "artist:${artist.name}" }) { index, artist ->
                Entry(artist.name, null, artist.coverUri, rank = index + 1, count = artist.playCount) { onOpenArtist(artist.name) }
            }
        }
    }
}

@Composable
private fun MoodShare(mood: Mood, share: Float) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(mood.icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row {
                Text(stringResource(mood.label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${(share * 100).roundToInt()} %", style = MaterialTheme.typography.labelLarge)
            }
            LinearProgressIndicator(
                progress = { share },
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
}
