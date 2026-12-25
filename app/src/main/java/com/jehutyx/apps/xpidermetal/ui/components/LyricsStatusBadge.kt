package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.LyricsStatus
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

@Composable
fun LyricsStatusBadge(
    status: LyricsStatus,
    modifier: Modifier = Modifier
) {
    val tokens = LocalXpiderTokens.current
    val (label, color) = when (status) {
        LyricsStatus.BOTH_SYNCED -> "LRC+TAG" to tokens.badgeSyncedColor
        LyricsStatus.SYNCED_LRC -> "LRC" to tokens.badgeSyncedColor
        LyricsStatus.SYNCED_EMBEDDED -> "SYNC TAG" to tokens.badgeSyncedColor
        LyricsStatus.PLAIN_LRC -> "TXT .LRC" to tokens.badgePlainColor
        LyricsStatus.PLAIN_EMBEDDED -> "TXT TAG" to tokens.badgePlainColor
        LyricsStatus.NONE -> stringResource(R.string.badge_no_lyrics) to tokens.badgeMissingColor
    }
    CompactPill(text = label, accent = color, modifier = modifier)
}

@Composable
fun FormatBadge(
    format: AudioFormat,
    modifier: Modifier = Modifier
) {
    val tokens = LocalXpiderTokens.current
    val color = if (format.isLossless) tokens.badgeLosslessColor else MaterialTheme.colorScheme.secondary
    CompactPill(text = format.displayLabel, accent = color, modifier = modifier)
}

@Composable
internal fun CompactPill(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalXpiderTokens.current
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(tokens.radiusBadge))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}
