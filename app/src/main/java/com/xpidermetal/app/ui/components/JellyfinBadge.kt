package com.xpidermetal.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Album
import com.xpidermetal.app.core.model.JellyfinMatch
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

/** With its name, for the player. Nothing is drawn for a song that is not in Jellyfin. */
@Composable
fun JellyfinBadge(track: Track) {
    val tokens = LocalXpiderTokens.current
    val possible = stringResource(R.string.jellyfin_icon_possible)
    if (track.isStreamed) {
        CompactPill(stringResource(R.string.jellyfin_streaming), tokens.badgeSyncedColor)
        return
    }
    when (track.jellyfin) {
        JellyfinMatch.SAME -> CompactPill(stringResource(R.string.settings_jellyfin), tokens.badgeSyncedColor)
        JellyfinMatch.POSSIBLE -> CompactPill(
            text = stringResource(R.string.settings_jellyfin) + "?",
            accent = tokens.badgePlainColor,
            modifier = Modifier.semantics { contentDescription = possible }
        )
        JellyfinMatch.NONE -> Unit
    }
}

/** Only an icon, for the lists: next to the title there is no room for more. */
@Composable
fun JellyfinIcon(match: JellyfinMatch, isRemote: Boolean = false) {
    val tokens = LocalXpiderTokens.current
    val (icon, description, tint) = when {
        match == JellyfinMatch.SAME -> Triple(Icons.Outlined.CloudDone, R.string.jellyfin_icon_same, tokens.badgeSyncedColor)
        isRemote -> Triple(Icons.Filled.Cloud, R.string.jellyfin_icon_remote, MaterialTheme.colorScheme.onSurfaceVariant)
        match == JellyfinMatch.POSSIBLE ->
            Triple(Icons.Outlined.CloudQueue, R.string.jellyfin_icon_possible, tokens.badgePlainColor)
        else -> return
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(description),
        tint = tint,
        modifier = Modifier
            .padding(start = 6.dp)
            .size(16.dp)
    )
}

/** Also says how many songs are there when some are missing. */
@Composable
fun JellyfinAlbumIcon(album: Album) {
    if (album.jellyfinCount == 0) return
    if (album.jellyfinCount >= album.trackCount) {
        val isRemote = album.remoteCount == album.trackCount
        JellyfinIcon(if (isRemote) JellyfinMatch.NONE else JellyfinMatch.SAME, isRemote)
        return
    }
    Icon(
        imageVector = Icons.Outlined.CloudQueue,
        contentDescription = stringResource(R.string.jellyfin_icon_album, album.jellyfinCount, album.trackCount),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = 6.dp, end = 3.dp)
            .size(16.dp)
    )
    Text(
        text = "${album.jellyfinCount}/${album.trackCount}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}
