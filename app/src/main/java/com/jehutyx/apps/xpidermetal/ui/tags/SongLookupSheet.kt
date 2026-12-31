package com.jehutyx.apps.xpidermetal.ui.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** Looks for a song by its artist and its title, both needed, to fill in the rest of its tags with those of the one that is chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SongLookupSheet(
    lookup: SongLookup,
    onSearch: (artist: String, title: String) -> Unit,
    onChoose: (SongMatch) -> Unit,
    onDismiss: () -> Unit
) {
    var artist by remember { mutableStateOf(lookup.artist) }
    var title by remember { mutableStateOf(lookup.title) }
    val canSearch = artist.isNotBlank() && title.isNotBlank() && !lookup.isWorking
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).navigationBarsPadding().imePadding()) {
            Text(stringResource(R.string.tags_lookup), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(R.string.tags_lookup_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Required(artist, R.string.info_artist, ImeAction.Next, {}) { artist = it }
            Required(title, R.string.info_title, ImeAction.Search, { if (canSearch) onSearch(artist, title) }) { title = it }
            Button(
                onClick = { onSearch(artist, title) },
                enabled = canSearch,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.search).uppercase()) }
            if (lookup.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
            if (lookup.results?.isEmpty() == true) {
                Text(
                    text = stringResource(if (lookup.hasFailed) R.string.cover_search_failed else R.string.tags_lookup_empty),
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
            LazyColumn(modifier = Modifier.weight(1f, fill = false).padding(bottom = 8.dp)) {
                items(lookup.results.orEmpty()) { match -> MatchRow(match, isEnabled = !lookup.isWorking) { onChoose(match) } }
            }
        }
    }
}

@Composable
private fun Required(value: String, label: Int, action: ImeAction, onDone: () -> Unit, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("${stringResource(label)} *") },
        supportingText = if (value.isBlank()) ({ Text(stringResource(R.string.tags_required)) }) else null,
        isError = value.isBlank(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = action),
        keyboardActions = if (action == ImeAction.Search) KeyboardActions(onSearch = { onDone() }) else KeyboardActions.Default,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    )
}

@Composable
private fun MatchRow(match: SongMatch, isEnabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = isEnabled, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = match.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(match.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = listOf(match.artist, match.album).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(match.year, DurationFormatter.formatMs(match.durationSec * 1000L)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
