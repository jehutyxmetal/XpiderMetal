package com.xpidermetal.app.ui.info

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.xpidermetal.app.R
import com.xpidermetal.app.data.band.BandLookup
import com.xpidermetal.app.data.band.MetalArchivesBand
import com.xpidermetal.app.data.band.MetalArchivesRef
import com.xpidermetal.app.data.band.WikipediaArticle
import com.xpidermetal.app.data.lyrics.HttpHeaders
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@Composable
fun BandInfoScreen(viewModel: BandInfoViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InfoScaffold(title = state.artist.ifBlank { stringResource(R.string.band_info) }, onBack = onBack) {
        SourceSection("Wikipedia", state.artist, state.wikipedia, viewModel::loadWikipedia) { WikipediaContent(it) }
        Spacer(Modifier.height(32.dp))
        SourceSection("Encyclopaedia Metallum", state.artist, state.metalArchives, viewModel::loadMetalArchives) {
            MetalArchivesContent(it, onSelectBand = viewModel::selectBand)
        }
    }
}

@Composable
private fun <T> SourceSection(
    name: String,
    artist: String,
    lookup: BandLookup<T>?,
    onRetry: () -> Unit,
    content: @Composable (T) -> Unit
) {
    SectionTitle(name)
    when (lookup) {
        null -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Message(stringResource(R.string.band_loading))
        }
        BandLookup.NotFound -> Message(stringResource(R.string.band_not_found, artist))
        BandLookup.Failed -> {
            Message(stringResource(R.string.band_error))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.retry).uppercase()) }
        }
        is BandLookup.Found -> content(lookup.value)
    }
}

@Composable
private fun WikipediaContent(article: WikipediaArticle) {
    if (article.imageUrl != null) {
        AsyncImage(
            // Wikimedia rejects requests that don't say which app they come from
            model = ImageRequest.Builder(LocalContext.current)
                .data(article.imageUrl)
                .addHeader("User-Agent", HttpHeaders.APP_USER_AGENT)
                .crossfade(true)
                .build(),
            contentDescription = article.title,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .clip(RoundedCornerShape(LocalXpiderTokens.current.radiusCard))
        )
        Spacer(Modifier.height(16.dp))
    }
    article.description?.let {
        Text(it.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
    }
    Text(article.extract, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.band_wikipedia_license),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OpenPageButton(article.pageUrl)
}

@Composable
private fun MetalArchivesContent(band: MetalArchivesBand, onSelectBand: (MetalArchivesRef) -> Unit) {
    InfoRow(R.string.info_genre, band.ref.genre)
    InfoRow(R.string.band_country, band.ref.country)
    InfoRow(R.string.band_location, band.location)
    InfoRow(R.string.band_status, band.status)
    InfoRow(R.string.band_formed, band.formedIn)
    InfoRow(R.string.band_years_active, band.yearsActive)
    InfoRow(R.string.band_themes, band.themes)
    InfoRow(R.string.band_label, band.label)

    if (band.lineup.isNotEmpty()) {
        Spacer(Modifier.height(24.dp))
        SectionTitle(stringResource(R.string.band_lineup))
        band.lineup.forEach { TwoLines(it.name, it.role) }
    }

    // The studio albums, or everything there is when the band has none
    val releases = band.releases.filter { it.type == "Full-length" }.ifEmpty { band.releases }
    if (releases.isNotEmpty()) {
        Spacer(Modifier.height(24.dp))
        SectionTitle(stringResource(R.string.band_discography))
        releases.forEach { TwoLines(it.title, "${it.year} · ${it.type}") }
    }

    OpenPageButton(band.ref.pageUrl)

    if (band.sameName.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Message(stringResource(R.string.band_same_name))
        band.sameName.forEach { other ->
            TextButton(onClick = { onSelectBand(other) }, modifier = Modifier.fillMaxWidth()) {
                Text("${other.name} (${other.country}) · ${other.genre}", modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TwoLines(title: String, detail: String) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail.isNotBlank()) Message(detail)
    }
}

@Composable
private fun OpenPageButton(url: String) {
    val uriHandler = LocalUriHandler.current
    OutlinedButton(
        // Throws when no app can open web pages
        onClick = { runCatching { uriHandler.openUri(url) } },
        modifier = Modifier.padding(top = 16.dp)
    ) {
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.band_open_page).uppercase())
    }
}
