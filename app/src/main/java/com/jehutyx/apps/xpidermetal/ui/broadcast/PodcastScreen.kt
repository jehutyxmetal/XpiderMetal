package com.jehutyx.apps.xpidermetal.ui.broadcast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.info.ForeignText
import com.jehutyx.apps.xpidermetal.ui.info.OpenPageButton
import com.jehutyx.apps.xpidermetal.ui.info.WebPicture
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** A podcast with all its episodes, the last ones first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastScreen(viewModel: PodcastViewModel, onBack: () -> Unit, onOpenEpisode: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val podcast = state.podcast
    val tokens = LocalXpiderTokens.current
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(podcast.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { BackButton(onBack) },
            actions = {
                IconButton(onClick = viewModel::refresh, enabled = !state.isLoading) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.podcast_refresh))
                }
            }
        )
        LazyColumn(contentPadding = PaddingValues(bottom = tokens.floatingPlayerSpace), modifier = Modifier.fillMaxSize()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceMd), modifier = Modifier.fillMaxWidth().padding(tokens.spaceMd)) {
                    WebPicture(listOfNotNull(podcast.coverUrl), Icons.Outlined.Podcasts, RoundedCornerShape(tokens.radiusAlbumArt), Modifier.size(112.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceXs)) {
                        Text(podcast.title, style = MaterialTheme.typography.titleMedium)
                        Text(podcast.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (podcast.isSubscribed) OutlinedButton(onClick = viewModel::toggleSubscription) { Text(stringResource(R.string.podcast_unsubscribe)) }
                        // An address that is not a podcast has no name
                        else Button(onClick = viewModel::toggleSubscription, enabled = podcast.title.isNotEmpty()) { Text(stringResource(R.string.podcast_subscribe)) }
                    }
                }
            }
            if (podcast.description.isNotEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        // The episodes are what most people come for
                        ForeignText(podcast.description, collapsedLines = 4)
                    }
                }
            }
            state.feed?.let { feed ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        feed.categories?.let { Fact(R.string.podcast_categories, it) }
                        feed.language?.let { Fact(R.string.radio_language, it) }
                        feed.homepage?.let { OpenPageButton(it, R.string.broadcast_open_site) }
                    }
                }
            }
            if (state.episodes.isNotEmpty()) {
                item { ListLabel(pluralStringResource(R.plurals.podcast_episodes, state.episodes.size, state.episodes.size)) }
            }
            // With those that are known already, it is not worth waiting for
            ending(state.isLoading && state.episodes.isEmpty(), state.hasFailed, state.episodes.isEmpty(), R.string.podcast_no_episodes, viewModel::refresh)
            items(state.episodes, key = { it.episode.id }) { EpisodeItem(it, onOpen = { onOpenEpisode(it.episode.id) }, onOpenPodcast = null) }
        }
    }
}
