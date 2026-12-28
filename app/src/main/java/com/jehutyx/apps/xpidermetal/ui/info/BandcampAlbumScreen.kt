package com.jehutyx.apps.xpidermetal.ui.info

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.band.BandSource
import com.jehutyx.apps.xpidermetal.data.band.BandcampPrice
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency

/** An album as the band sells it in Bandcamp. */
@Composable
fun BandcampAlbumScreen(viewModel: BandcampAlbumViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val lookup by viewModel.album.collectAsStateWithLifecycle()
    InfoScaffold(title = viewModel.title, onBack = onBack, onOpenNowPlaying = onOpenNowPlaying) {
        SourceSection(BandSource.BANDCAMP.siteName, viewModel.title, lookup, viewModel::load) { album ->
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
            InfoRow(R.string.album_released, album.releaseDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)))
            InfoRow(R.string.band_label, album.label)
            InfoRow(R.string.bandcamp_price, album.price?.let { priceText(it) })

            if (album.tracks.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                SectionTitle(stringResource(R.string.album_songs))
                album.tracks.forEach { TrackRow(it) }
            }
            LongText(R.string.bandcamp_about, album.about)
            LongText(R.string.bandcamp_credits, album.credits)
        }
        // Also when it could not be read
        OpenBandcampButton(viewModel.pageUrl, viewModel.title, isAlbum = true)
    }
}

@Composable
private fun LongText(title: Int, text: String?) {
    if (text == null) return
    Spacer(Modifier.height(24.dp))
    SectionTitle(stringResource(title))
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun priceText(price: BandcampPrice): String {
    if (price.amount.signum() == 0) return stringResource(R.string.bandcamp_price_free)
    val format = NumberFormat.getCurrencyInstance()
    val isKnown = runCatching { format.currency = Currency.getInstance(price.currency) }.isSuccess
    return if (isKnown) format.format(price.amount) else "${price.amount} ${price.currency}"
}
