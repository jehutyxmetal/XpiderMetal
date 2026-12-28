package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.jehutyx.apps.xpidermetal.R

/** How many more lyrics were found for each song, see [com.jehutyx.apps.xpidermetal.data.lyrics.OtherLyrics]. */
val LocalOtherLyrics = staticCompositionLocalOf<Map<Long, Int>> { emptyMap() }

/** Tells that there are more lyrics to choose from. Nothing if there are not. */
@Composable
fun OtherLyricsBadge(
    trackId: Long,
    modifier: Modifier = Modifier,
    /** Only a number, where there is little room. */
    isShort: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val count = LocalOtherLyrics.current[trackId] ?: return
    val label = pluralStringResource(R.plurals.lyrics_others, count, count)
    CompactPill(
        text = if (isShort) "+$count" else label,
        accent = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .semantics { contentDescription = label }
    )
}
