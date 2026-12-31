package com.jehutyx.apps.xpidermetal.ui.vis

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.VisPlay
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.core.util.VisTrait
import com.jehutyx.apps.xpidermetal.ui.components.SongLabel
import com.jehutyx.apps.xpidermetal.ui.components.SongPickerSheet
import com.jehutyx.apps.xpidermetal.ui.library.SectionActions
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.roundToInt

/** The Very Important Songs, and the portrait that they make. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisScreen(viewModel: VisViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var showsPlay by rememberSaveable { mutableStateOf(false) }
    var commented by remember { mutableStateOf<Track?>(null) }
    val tokens = LocalXpiderTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The bar and the section below send the same one. Null until it is drawn, or if there is nothing to tell
    val picture by produceState<Bitmap?>(null, current) { value = current?.takeIf { it.canShare }?.let { VisShare.draw(context, it) } }
    val share: () -> Unit = {
        val state = current
        val ready = picture
        if (state != null && ready != null) scope.launch { context.startActivity(VisShare.chooser(context, state, ready)) }
    }

    var isSaving by remember { mutableStateOf(false) }
    val save: () -> Unit = {
        val ready = picture
        if (ready != null && !isSaving) scope.launch {
            isSaving = true
            try {
                val folder = viewModel.save(ready, context.getString(R.string.vis_picture_name))
                val told = if (folder != null) context.getString(R.string.vis_saved, folder) else context.getString(R.string.download_not_saved)
                Toast.makeText(context, told, Toast.LENGTH_LONG).show()
            } finally {
                isSaving = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.vis_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (current?.canShare == true) {
                    IconButton(onClick = share, enabled = picture != null) {
                        Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.vis_share_title))
                    }
                }
                IconButton(onClick = { showPicker = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.vis_add))
                }
            }
        )
        // Before it is read everything would look empty
        val state = current ?: return@Column
        val songs = state.songs
        TabRow(selectedTabIndex = if (showsPlay) 1 else 0, containerColor = LocalXpiderTokens.current.screen) {
            listOf(R.string.tab_songs, R.string.vis_play).forEachIndexed { index, label ->
                Tab(
                    selected = showsPlay == (index == 1),
                    onClick = { showsPlay = index == 1 },
                    text = { Text(stringResource(label).uppercase(), style = MaterialTheme.typography.labelLarge) }
                )
            }
        }
        val bottomSpace = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + tokens.spaceLg
        // The picture tells about the songs and the games, so both have it
        val ending: @Composable () -> Unit = {
            Text(
                stringResource(R.string.vis_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Share(picture, isSaving, onShare = share, onSave = save)
        }
        if (showsPlay) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = tokens.spaceMd, end = tokens.spaceMd, top = tokens.spaceMd, bottom = bottomSpace),
                verticalArrangement = Arrangement.spacedBy(tokens.spaceMd)
            ) {
                val play = state.play
                if (play == null) {
                    Text(stringResource(R.string.vis_play_empty), style = MaterialTheme.typography.bodyLarge)
                } else {
                    FunNote()
                    Play(play)
                    ending()
                }
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(top = tokens.spaceMd, bottom = bottomSpace)) {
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
                        FunNote()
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
                    if (profile != null) ending()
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
                    val comment = state.comments[track.id]
                    Column(modifier = Modifier.weight(1f).padding(vertical = tokens.spaceSm)) {
                        SongLabel(track.title, "${track.artist} · ${track.album}", track.albumArtUri)
                        if (comment != null) {
                            Text(
                                text = "“$comment”",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = tokens.spaceXs)
                            )
                        }
                    }
                    IconButton(onClick = { commented = track }) {
                        Icon(
                            imageVector = if (comment == null) Icons.Outlined.AddComment else Icons.AutoMirrored.Outlined.Comment,
                            contentDescription = stringResource(if (comment == null) R.string.vis_comment_add else R.string.vis_comment_edit, track.title)
                        )
                    }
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
    commented?.let { track ->
        VisCommentDialog(
            track = track,
            comment = current?.comments?.get(track.id).orEmpty(),
            onSave = {
                commented = null
                viewModel.comment(track, it)
            },
            onDismiss = { commented = null }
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
        VisTrait.entries.forEach { TraitBar(stringResource(it.label), profile.traits[it] ?: 0f, it.ordinal) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
        Text(stringResource(R.string.vis_notes).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
        notesOf(profile).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Text(
            text = if (profile.commented == 0) stringResource(R.string.vis_comment_invite)
            else pluralStringResource(R.plurals.vis_commented, profile.commented, profile.commented),
            style = MaterialTheme.typography.bodyMedium,
            color = quiet
        )
    }
    if (profile.certainty < 1f) {
        Text(stringResource(R.string.vis_certainty, profile.songs), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Before anything else, so that nobody takes the profile seriously. */
@Composable
private fun FunNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, VisGold, RoundedCornerShape(LocalXpiderTokens.current.radiusCard))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Outlined.TheaterComedy, contentDescription = null, tint = VisGold)
        Text(stringResource(R.string.vis_fun_note), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Whether there is a profile to tell about. */
private val VisUiState.canShare: Boolean get() = profile != null || play != null

/** Shows what is going to be sent, as it is going to be sent. */
@Composable
private fun Share(picture: Bitmap?, isSaving: Boolean, onShare: () -> Unit, onSave: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.vis_share_title).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(stringResource(R.string.vis_share_desc), style = MaterialTheme.typography.bodyMedium)
        picture?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = stringResource(R.string.vis_share_preview),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth(0.6f)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            )
        }
        Button(
            onClick = onShare,
            enabled = picture != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.share_action).uppercase(), modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            onClick = onSave,
            enabled = picture != null && !isSaving,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.vis_save).uppercase(), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** What the games add to the profile. */
@Composable
private fun Play(play: VisPlay) {
    val tokens = LocalXpiderTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        play.traits.forEach { (trait, value) -> TraitBar(stringResource(trait.label), value, trait.ordinal) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
        play.strongest?.let { Text(stringResource(it.description), style = MaterialTheme.typography.bodyLarge) }
        if (play.autoSolves > 0) {
            Text(pluralStringResource(R.plurals.vis_play_helped, play.autoSolves, play.autoSolves), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun notesOf(profile: VisProfile): List<String> {
    val (first, second) = profile.strongestTraits.map { stringResource(it.label).lowercase() }
    val themes = profile.themes.map { stringResource(it.label) }
    return listOfNotNull(
        when (themes.size) {
            0 -> null
            1 -> stringResource(R.string.vis_note_theme, themes[0])
            else -> stringResource(R.string.vis_note_themes, themes[0], themes[1])
        },
        stringResource(R.string.vis_note_traits, first, second),
        profile.second?.let { stringResource(R.string.vis_note_second, stringResource(it.visName)) },
        profile.topArtist?.let { stringResource(R.string.vis_note_artist, it) },
        profile.topGenre?.let { stringResource(R.string.vis_note_genre, it) },
        profile.decade?.let { stringResource(R.string.vis_note_decade, it) },
        if (profile.isOfYouth == true) stringResource(R.string.vis_note_youth) else null
    )
}

@Composable
private fun TraitBar(name: String, value: Float, order: Int) {
    // It fills up when the screen is opened
    var target by remember { mutableStateOf(0f) }
    LaunchedEffect(value) { target = value }
    val shown by animateFloatAsState(target, tween(durationMillis = 900, delayMillis = order * 80), label = "trait")
    val percent = (value * 100).roundToInt()
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Row {
            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
