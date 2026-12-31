package com.jehutyx.apps.xpidermetal.ui.sleep

import com.jehutyx.apps.xpidermetal.ui.components.SongTitle
import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.player.SleepTimerManager
import com.jehutyx.apps.xpidermetal.player.SleepTimerState
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SleepViewModel @Inject constructor(
    val sleepTimerManager: SleepTimerManager,
    val playerController: PlayerController
) : ViewModel()

/**
 * What is shown while the sleep timer runs. It leaves by itself when the timer ends or is closed;
 * going back only hides it, and the timer goes on.
 */
@Composable
fun SleepScreen(viewModel: SleepViewModel, onExit: () -> Unit) {
    val manager = viewModel.sleepTimerManager
    val state by manager.state.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val exit by rememberUpdatedState(onExit)

    LaunchedEffect(state.isActive) { if (!state.isActive) exit() }
    LightSystemBarIcons()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val sceneLabel = stringResource(R.string.sleep_scene)
        val progress by rememberUpdatedState(state.progress)
        SleepScene(
            progress = { progress },
            wide = wide,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = sceneLabel }
        )

        val spacing = LocalXpiderTokens.current
        if (wide) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.5f)
                    .fillMaxHeight()
                    .safeDrawingPadding()
                    .padding(horizontal = spacing.spaceLg),
                verticalArrangement = Arrangement.Center
            ) {
                Countdown(state)
                playback.currentTrack?.let { CurrentSong(it) }
                Spacer(Modifier.height(spacing.spaceLg))
                Actions(onReset = manager::restart, onClose = manager::cancel)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = spacing.spaceLg, vertical = spacing.spaceMd)
            ) {
                Spacer(Modifier.weight(0.3f))
                Countdown(state)
                playback.currentTrack?.let { CurrentSong(it) }
                Spacer(Modifier.weight(0.7f))
                Actions(onReset = manager::restart, onClose = manager::cancel)
            }
        }
    }
}

@Composable
private fun Countdown(state: SleepTimerState) {
    // Already large, and it has to fit in one line whatever the font size of the system
    val heroSize = with(LocalDensity.current) { 56.dp.toSp() }
    val bySongs = state.totalTracks > 0
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (bySongs) state.remainingTracks.toString() else DurationFormatter.formatMs(state.remainingMs),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = heroSize, lineHeight = heroSize),
            color = NightColors.text,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = when {
                state.stopsAfterThisTrack -> stringResource(R.string.sleep_after_this_song)
                bySongs -> pluralStringResource(R.plurals.sleep_songs_left, state.remainingTracks)
                else -> stringResource(R.string.sleep_time_left)
            }.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = NightColors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CurrentSong(track: Track) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = LocalXpiderTokens.current.spaceLg)
    ) {
        SongTitle(track, MaterialTheme.typography.titleLarge, color = NightColors.text, iconTint = NightColors.textSecondary)
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = NightColors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Actions(onReset: () -> Unit, onClose: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(LocalXpiderTokens.current.spaceSm)) {
        OutlinedButton(
            onClick = onClose,
            border = BorderStroke(1.dp, NightColors.textSecondary),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NightColors.text),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
        ) { Text(stringResource(R.string.sleep_close).uppercase(), textAlign = TextAlign.Center) }
        Button(
            onClick = onReset,
            colors = ButtonDefaults.buttonColors(
                containerColor = NightColors.moon,
                contentColor = NightColors.skyTop
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
        ) { Text(stringResource(R.string.sleep_reset).uppercase(), textAlign = TextAlign.Center) }
    }
}

/** The sky is dark in the light theme too. Leaving gives the icons back to the theme. */
@Composable
private fun LightSystemBarIcons() {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val themeIsLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val bars = WindowCompat.getInsetsController(window, view)
    SideEffect {
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
    }
    DisposableEffect(themeIsLight) {
        onDispose {
            bars.isAppearanceLightStatusBars = themeIsLight
            bars.isAppearanceLightNavigationBars = themeIsLight
        }
    }
}
