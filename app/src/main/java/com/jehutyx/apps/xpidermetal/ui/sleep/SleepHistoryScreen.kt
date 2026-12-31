package com.jehutyx.apps.xpidermetal.ui.sleep

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SleepSession
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.data.repository.SleepRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.components.SongTitle
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.skin.destructiveColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@HiltViewModel
class SleepHistoryViewModel @Inject constructor(
    private val sleepRepository: SleepRepository,
    val playerController: PlayerController
) : ViewModel() {
    /** Null while it loads. */
    val sessions: StateFlow<List<SleepSession>?> = sleepRepository.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun clear() {
        viewModelScope.launch { sleepRepository.clear() }
    }
}

/** Each time that the sleep timer was used, with the songs that sounded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepHistoryScreen(viewModel: SleepHistoryViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val loaded by viewModel.sessions.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    var asksToClear by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.sleep_history)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (!loaded.isNullOrEmpty()) {
                    TextButton(onClick = { asksToClear = true }) { Text(stringResource(R.string.sleep_history_clear)) }
                }
            }
        )
        val sessions = loaded ?: return@Column
        LazyColumn(
            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (sessions.isEmpty()) {
                        Text(stringResource(R.string.sleep_history_empty), style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Text(sleepDuration(sessions.sumOf { it.listenedMs }), style = MaterialTheme.typography.displaySmall)
                        Text(
                            text = pluralStringResource(R.plurals.sleep_total, sessions.size, sessions.size).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            sessions.forEach { session ->
                val isOpen = opened == session.startedAtMs
                item(key = session.startedAtMs) {
                    SessionRow(session, isOpen) { opened = if (isOpen) null else session.startedAtMs }
                }
                if (isOpen) {
                    // A song can be there more than once
                    itemsIndexed(session.tracks, key = { index, _ -> "${session.startedAtMs}:$index" }) { index, track ->
                        SessionSong(track) {
                            viewModel.playerController.playTracks(session.tracks, index)
                            onOpenNowPlaying()
                        }
                    }
                }
            }
        }
    }

    if (asksToClear) {
        AlertDialog(
            onDismissRequest = { asksToClear = false },
            title = { Text(stringResource(R.string.sleep_history_clear_title)) },
            text = { Text(stringResource(R.string.sleep_history_clear_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    asksToClear = false
                    viewModel.clear()
                }) { Text(stringResource(R.string.sleep_history_clear), color = destructiveColor()) }
            },
            dismissButton = { TextButton(onClick = { asksToClear = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun SessionRow(session: SleepSession, isOpen: Boolean, onClick: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(session.startedAtMs).atZone(zone)
    val end = Instant.ofEpochMilli(session.endedAtMs).atZone(zone)
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    val day = start.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val plan = if (session.plannedTracks > 0) {
        pluralStringResource(R.plurals.songs, session.plannedTracks, session.plannedTracks)
    } else {
        sleepDuration(session.plannedMs)
    }
    val ending = when {
        !session.isComplete -> R.string.sleep_closed_before
        session.plannedTracks == 0 && !session.finishesSong -> R.string.sleep_ended_cut
        else -> R.string.sleep_ended_song
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = session.tracks.isNotEmpty(), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Bedtime, contentDescription = null)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("$day · ${start.format(time)} – ${end.format(time)}", style = MaterialTheme.typography.titleMedium)
            Text(
                text = listOf(
                    stringResource(R.string.sleep_planned, plan),
                    stringResource(ending)
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.sleep_listened, sleepDuration(session.listenedMs)) + " · " +
                    pluralStringResource(R.plurals.songs, session.tracks.size, session.tracks.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (session.tracks.isNotEmpty()) {
            Icon(
                if (isOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = stringResource(if (isOpen) R.string.sleep_hide_songs else R.string.sleep_show_songs)
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SessionSong(track: Track, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 56.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtwork(uri = track.albumArtUri, size = 40.dp, cornerRadius = 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            SongTitle(track, MaterialTheme.typography.bodyLarge)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text(DurationFormatter.formatMs(track.durationMs), style = MaterialTheme.typography.labelMedium)
    }
}

/** Such as "1 h 20 min". */
@Composable
internal fun sleepDuration(ms: Long): String {
    val minutes = ms / 60_000L
    return when {
        minutes == 0L && ms > 0L -> stringResource(R.string.sleep_under_a_minute)
        minutes < 60L -> "$minutes min"
        minutes % 60L == 0L -> "${minutes / 60L} h"
        else -> "${minutes / 60L} h ${minutes % 60L} min"
    }
}
