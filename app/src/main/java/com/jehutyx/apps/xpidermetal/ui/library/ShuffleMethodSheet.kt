package com.jehutyx.apps.xpidermetal.ui.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton

/** The ways of shuffling. Choosing one plays the section with it, and it stays for the next times. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShuffleMethodSheet(selected: ShuffleMethod, onChoose: (ShuffleMethod) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                text = stringResource(R.string.shuffle_methods),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Text(
                text = stringResource(R.string.shuffle_methods_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp)
            )
            ShuffleMethod.entries.forEach { method ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = method == selected, role = Role.RadioButton) { onChoose(method) }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(method.icon, contentDescription = null)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(method.label), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(method.detail),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    RadioButton(selected = method == selected, onClick = null)
                }
            }
        }
    }
}

@get:StringRes
internal val ShuffleMethod.label: Int
    get() = when (this) {
        ShuffleMethod.ROUNDS -> R.string.shuffle_rounds
        ShuffleMethod.RANDOM -> R.string.shuffle_random
        ShuffleMethod.SPREAD_ARTISTS -> R.string.shuffle_artists
        ShuffleMethod.ALBUMS -> R.string.shuffle_albums
        ShuffleMethod.LEAST_PLAYED -> R.string.shuffle_least_played
        ShuffleMethod.FAVORITES -> R.string.shuffle_favorites
    }

@get:StringRes
private val ShuffleMethod.detail: Int
    get() = when (this) {
        ShuffleMethod.ROUNDS -> R.string.shuffle_rounds_desc
        ShuffleMethod.RANDOM -> R.string.shuffle_random_desc
        ShuffleMethod.SPREAD_ARTISTS -> R.string.shuffle_artists_desc
        ShuffleMethod.ALBUMS -> R.string.shuffle_albums_desc
        ShuffleMethod.LEAST_PLAYED -> R.string.shuffle_least_played_desc
        ShuffleMethod.FAVORITES -> R.string.shuffle_favorites_desc
    }

internal val ShuffleMethod.icon: ImageVector
    get() = when (this) {
        ShuffleMethod.ROUNDS -> Icons.Outlined.Shuffle
        ShuffleMethod.RANDOM -> Icons.Outlined.Casino
        ShuffleMethod.SPREAD_ARTISTS -> Icons.Outlined.Groups
        ShuffleMethod.ALBUMS -> Icons.Outlined.Album
        ShuffleMethod.LEAST_PLAYED -> Icons.Outlined.Explore
        ShuffleMethod.FAVORITES -> Icons.Outlined.FavoriteBorder
    }
