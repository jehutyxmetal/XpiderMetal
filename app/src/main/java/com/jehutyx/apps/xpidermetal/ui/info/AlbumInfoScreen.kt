package com.jehutyx.apps.xpidermetal.ui.info

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.band.AlbumTrack
import com.jehutyx.apps.xpidermetal.data.band.BandMember
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** The cover, the facts, the songs and who plays in an album, whether it is in the library or not. */
@Composable
fun AlbumInfoScreen(
    viewModel: AlbumInfoViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenMember: (BandMember, bandId: Long) -> Unit
) {
    val lookup by viewModel.album.collectAsStateWithLifecycle()
    InfoScaffold(title = viewModel.title, onBack = onBack, onOpenNowPlaying = onOpenNowPlaying) {
        SourceSection("Encyclopaedia Metallum", viewModel.title, lookup, viewModel::load) { album ->
            if (album.coverUrl != null) {
                WebPicture(
                    urls = listOf(album.coverUrl),
                    placeholder = Icons.Outlined.Album,
                    shape = RoundedCornerShape(LocalXpiderTokens.current.radiusCard),
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                )
                Spacer(Modifier.height(16.dp))
            }
            InfoRow(R.string.info_artist, album.artist)
            InfoRow(R.string.album_type, album.type)
            InfoRow(R.string.album_released, album.releaseDate)
            InfoRow(R.string.band_label, album.label)
            InfoRow(R.string.info_format, album.format)
            InfoRow(R.string.info_duration, album.length)

            if (album.tracks.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                SectionTitle(stringResource(R.string.album_songs))
                album.tracks.forEachIndexed { index, track ->
                    // `Disc 2` or `Side B`
                    if (track.part != null && track.part != album.tracks.getOrNull(index - 1)?.part) {
                        Text(
                            text = track.part,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else 16.dp, bottom = 4.dp)
                        )
                    }
                    TrackRow(track)
                }
            }
            if (album.lineup.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                SectionTitle(stringResource(R.string.band_lineup))
                album.lineup.forEach { MemberRow(it) { onOpenMember(it, viewModel.bandId) } }
            }
            OpenPageButton(viewModel.pageUrl)
        }
    }
}

@Composable
internal fun TrackRow(track: AlbumTrack) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(track.number, style = MaterialTheme.typography.labelMedium, color = quiet, modifier = Modifier.width(32.dp))
        Text(track.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(track.length, style = MaterialTheme.typography.labelMedium, color = quiet, modifier = Modifier.padding(start = 12.dp))
    }
}
