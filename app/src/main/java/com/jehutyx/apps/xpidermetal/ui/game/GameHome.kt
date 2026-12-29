package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.withThousands
import com.jehutyx.apps.xpidermetal.ui.components.CoverSquare

/** The first screen of the game: the last songs, and a button for any other one. */
@Composable
internal fun GameHome(recent: List<RecentGame>?, onPick: (Track) -> Unit, onPickOther: () -> Unit, onOpenRecords: () -> Unit, onExit: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onExit) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close)) }
            Text(stringResource(R.string.game_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onOpenRecords) { Icon(Icons.Outlined.EmojiEvents, contentDescription = stringResource(R.string.records_title)) }
        }
        LazyVerticalGrid(
            GridCells.Fixed(COLUMNS), Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (recent?.isEmpty() == true) Text(stringResource(R.string.game_home_empty), textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 48.dp))
                else Label(R.string.game_recent)
            }
            items(recent.orEmpty(), key = { it.track.id }) { SongCard(it) { onPick(it.track) } }
        }
        Button(onPickOther, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 52.dp)) {
            Icon(Icons.Outlined.LibraryMusic, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
            Text(stringResource(R.string.game_pick_song).uppercase())
        }
    }
}

@Composable
private fun SongCard(game: RecentGame, onClick: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick)) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    CoverSquare(game.track.albumArtUri, 8.dp, Modifier.fillMaxWidth().aspectRatio(1f))
    Text(game.track.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    val record = game.record
    if (record == null) {
        Text(stringResource(R.string.game_never_finished), style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1)
    } else {
        Text(stringResource(record.level.label), style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1)
        Text(stringResource(R.string.game_points, record.best.score.withThousands()), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val COLUMNS = 3
