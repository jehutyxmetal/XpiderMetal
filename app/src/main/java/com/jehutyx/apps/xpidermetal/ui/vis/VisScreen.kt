package com.jehutyx.apps.xpidermetal.ui.vis

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.core.util.VisTrait
import com.jehutyx.apps.xpidermetal.ui.components.SongLabel
import com.jehutyx.apps.xpidermetal.ui.components.SongPickerSheet
import com.jehutyx.apps.xpidermetal.ui.library.SectionActions
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.roundToInt

/** The Very Important Songs, and the portrait that they make. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisScreen(viewModel: VisViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    val tokens = LocalXpiderTokens.current

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.vis_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = { showPicker = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.vis_add))
                }
            }
        )
        // Before it is read everything would look empty
        val state = current ?: return@Column
        val songs = state.songs
        LazyColumn(
            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + tokens.spaceLg)
        ) {
            item {
                val sceneLabel = stringResource(R.string.vis_scene)
                VisScene(
                    songs = songs,
                    mood = state.profile?.mood,
                    modifier = Modifier
                        .padding(horizontal = tokens.spaceMd)
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(tokens.radiusCard))
                        .semantics { contentDescription = sceneLabel }
                )
            }
            item {
                Column(modifier = Modifier.padding(tokens.spaceMd), verticalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
                    val profile = state.profile
                    if (profile != null) {
                        Profile(profile)
                    } else {
                        Text(stringResource(R.string.vis_intro), style = MaterialTheme.typography.bodyLarge)
                        val missing = VisProfile.MIN_SONGS - songs.size
                        Text(
                            text = when {
                                songs.isEmpty() -> stringResource(R.string.vis_empty)
                                missing > 0 -> pluralStringResource(R.plurals.vis_missing, missing, missing)
                                else -> stringResource(R.string.vis_unknown)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = { showPicker = true }) { Text(stringResource(R.string.vis_add).uppercase()) }
                    }
                }
            }
            if (songs.isNotEmpty()) {
                item {
                    SectionActions(
                        isEnabled = true,
                        onPlay = { isShuffled ->
                            if (isShuffled) viewModel.playerController.playShuffled(songs) else viewModel.playerController.playInOrder(songs)
                            onOpenNowPlaying()
                        }
                    )
                }
            }
            itemsIndexed(songs, key = { _, track -> track.id }) { index, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.playerController.playTracks(songs, index)
                            onOpenNowPlaying()
                        }
                        .padding(start = tokens.spaceMd, end = tokens.spaceXs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SongLabel(track.title, "${track.artist} · ${track.album}", track.albumArtUri, Modifier.weight(1f).padding(vertical = tokens.spaceSm))
                    IconButton(onClick = { viewModel.remove(track) }) {
                        Icon(Icons.Filled.Diamond, contentDescription = stringResource(R.string.vis_remove, track.title), tint = VisGold)
                    }
                }
            }
        }
    }

    if (showPicker) {
        SongPickerSheet(
            choices = choices,
            chosen = current?.songs.orEmpty(),
            onDone = {
                showPicker = false
                viewModel.choose(it)
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun Profile(profile: VisProfile) {
    val tokens = LocalXpiderTokens.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
        Text(stringResource(R.string.vis_profile).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
        Text(stringResource(profile.mood.visName), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(profile.mood.visDescription), style = MaterialTheme.typography.bodyLarge)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.vis_traits).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
        VisTrait.entries.forEach { TraitBar(it, profile.traits[it] ?: 0f) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
        Text(stringResource(R.string.vis_notes).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
        notesOf(profile).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceXs)) {
        if (profile.certainty < 1f) {
            Text(stringResource(R.string.vis_certainty, profile.songs), style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(R.string.vis_disclaimer), style = MaterialTheme.typography.bodySmall, color = quiet)
    }
}

@Composable
private fun notesOf(profile: VisProfile): List<String> {
    val (first, second) = profile.strongestTraits.map { stringResource(it.label).lowercase() }
    return listOfNotNull(
        stringResource(R.string.vis_note_traits, first, second),
        profile.second?.let { stringResource(R.string.vis_note_second, stringResource(it.visName)) },
        profile.topArtist?.let { stringResource(R.string.vis_note_artist, it) },
        profile.topGenre?.let { stringResource(R.string.vis_note_genre, it) },
        profile.decade?.let { stringResource(R.string.vis_note_decade, it) },
        if (profile.isOfYouth == true) stringResource(R.string.vis_note_youth) else null
    )
}

@Composable
private fun TraitBar(trait: VisTrait, value: Float) {
    // It fills up when the screen is opened
    var target by remember { mutableStateOf(0f) }
    LaunchedEffect(value) { target = value }
    val shown by animateFloatAsState(target, tween(durationMillis = 900, delayMillis = trait.ordinal * 80), label = "trait")
    val percent = (value * 100).roundToInt()
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Row {
            Text(stringResource(trait.label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("$percent%", style = MaterialTheme.typography.labelMedium)
        }
        Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(SEGMENTS) { index ->
                val isOn = shown * SEGMENTS > index
                Box(Modifier.weight(1f).height(8.dp).background(if (isOn) VisGold else MaterialTheme.colorScheme.outlineVariant))
            }
        }
    }
}

private const val SEGMENTS = 20
