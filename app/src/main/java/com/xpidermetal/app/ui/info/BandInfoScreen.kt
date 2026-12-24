package com.xpidermetal.app.ui.info

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.SimilarArtist
import com.xpidermetal.app.data.band.AudioDbArtist
import com.xpidermetal.app.data.band.BandLookup
import com.xpidermetal.app.data.band.BandMediaSource
import com.xpidermetal.app.data.band.BandMember
import com.xpidermetal.app.data.band.BandPhoto
import com.xpidermetal.app.data.band.BandRelease
import com.xpidermetal.app.data.band.BandVideo
import com.xpidermetal.app.data.band.MetalArchivesBand
import com.xpidermetal.app.data.band.MetalArchivesRef
import com.xpidermetal.app.data.band.WikipediaArticle
import com.xpidermetal.app.data.lyrics.HttpHeaders
import com.xpidermetal.app.ui.library.CoverCard
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

@Composable
fun BandInfoScreen(
    viewModel: BandInfoViewModel,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    /** With the band whose lineup they are in. */
    onOpenMember: (BandMember, bandId: Long) -> Unit,
    onOpenAlbum: (BandRelease, bandId: Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InfoScaffold(title = state.artist.ifBlank { stringResource(R.string.band_info) }, onBack = onBack) {
        SourceSection("Wikipedia", state.artist, state.wikipedia, viewModel::loadWikipedia) { article ->
            WikipediaContent(article, state.translations[article.extract]) {
                viewModel.toggleTranslation(article.extract, article.language)
            }
        }
        Spacer(Modifier.height(32.dp))
        SourceSection("TheAudioDB", state.artist, state.audioDb, viewModel::loadAudioDb) { artist ->
            AudioDbContent(artist, artist.biography?.let(state.translations::get)) {
                viewModel.toggleTranslation(artist.biography.orEmpty(), artist.language)
            }
        }
        state.photos?.takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(32.dp))
            SectionTitle(stringResource(R.string.band_photos))
            PhotoRow(it)
        }
        if (state.artist.isNotBlank() && state.videos != null) {
            Spacer(Modifier.height(32.dp))
            SectionTitle(stringResource(R.string.band_videos))
            VideoRow(state.artist, state.videos.orEmpty())
        }
        state.similar?.takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(32.dp))
            SectionTitle(stringResource(R.string.band_similar))
            SimilarRow(it, onOpenArtist)
        }
        Spacer(Modifier.height(32.dp))
        SourceSection("Encyclopaedia Metallum", state.artist, state.metalArchives, viewModel::loadMetalArchives) {
            MetalArchivesContent(it, onSelectBand = viewModel::selectBand, onOpenMember = onOpenMember, onOpenAlbum = onOpenAlbum)
        }
    }
}

@Composable
internal fun <T> SourceSection(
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
private fun WikipediaContent(article: WikipediaArticle, translation: TextTranslation?, onTranslate: () -> Unit) {
    if (article.imageUrl != null) {
        WebImage(
            url = article.imageUrl,
            description = article.title,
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
    TranslatableText(article.extract, article.language, translation, onTranslate)
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.band_wikipedia_license),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OpenPageButton(article.pageUrl)
}

@Composable
private fun AudioDbContent(artist: AudioDbArtist, translation: TextTranslation?, onTranslate: () -> Unit) {
    InfoRow(R.string.info_genre, artist.genre)
    InfoRow(R.string.band_formed, artist.formedYear)
    artist.biography?.let {
        Spacer(Modifier.height(12.dp))
        TranslatableText(it, artist.language, translation, onTranslate)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenPageButton(artist.pageUrl)
        artist.website?.let { OpenPageButton(it, R.string.band_website) }
    }
}

@Composable
private fun TranslatableText(text: String, language: String, translation: TextTranslation?, onTranslate: () -> Unit) {
    val translated = (translation as? TextTranslation.Ready)?.text
    // Biographies can be very long
    var isExpanded by rememberSaveable(text) { mutableStateOf(false) }
    var isCut by remember(text) { mutableStateOf(false) }
    Text(
        text = translated ?: text,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = if (isExpanded) Int.MAX_VALUE else 14,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow) isCut = true }
    )
    when (translation) {
        is TextTranslation.Working ->
            Message(stringResource(if (translation.isDownloading) R.string.translation_downloading else R.string.translation_working))
        TextTranslation.Failed -> Message(stringResource(R.string.translation_failed))
        is TextTranslation.Ready -> Message(stringResource(R.string.translation_credit))
        null -> Unit
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onTranslate, enabled = translation !is TextTranslation.Working) {
            Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(
                    when {
                        translated != null -> R.string.translation_show_original
                        language == "es" -> R.string.translate_to_english
                        else -> R.string.translate_to_spanish
                    }
                ).uppercase()
            )
        }
        if (isCut) {
            TextButton(onClick = { isExpanded = !isExpanded }) {
                Text(stringResource(if (isExpanded) R.string.show_less else R.string.show_more).uppercase())
            }
        }
    }
}

@Composable
private fun PhotoRow(photos: List<BandPhoto>) {
    var opened by remember { mutableStateOf<BandPhoto?>(null) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(photos) { photo ->
            WebImage(
                url = photo.imageUrl,
                description = photo.credit,
                modifier = Modifier
                    .size(width = 200.dp, height = 150.dp)
                    .clip(RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { opened = photo }
            )
        }
    }
    opened?.let { photo ->
        val uriHandler = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { opened = null },
            text = {
                Column {
                    WebImage(
                        url = photo.imageUrl,
                        description = photo.credit,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 480.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Message(photo.credit)
                }
            },
            confirmButton = { TextButton(onClick = { opened = null }) { Text(stringResource(R.string.close)) } },
            dismissButton = {
                TextButton(onClick = { runCatching { uriHandler.openUri(photo.pageUrl) } }) {
                    Text(stringResource(R.string.band_open_photo))
                }
            }
        )
    }
}

@Composable
private fun VideoRow(artist: String, videos: List<BandVideo>) {
    val uriHandler = LocalUriHandler.current
    if (videos.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos) { video ->
                Column(modifier = Modifier.width(200.dp).clickable { runCatching { uriHandler.openUri(video.watchUrl) } }) {
                    Box(
                        modifier = Modifier
                            .size(width = 200.dp, height = 112.dp)
                            .clip(RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        WebImage(url = video.thumbnailUrl, description = null, modifier = Modifier.fillMaxSize())
                        Icon(
                            Icons.Outlined.PlayCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        )
                    }
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
    OpenPageButton(BandMediaSource.youTubeSearch(artist, "official video"), R.string.band_search_youtube)
}

@Composable
private fun SimilarRow(similar: List<SimilarArtist>, onOpen: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(similar, key = { it.artist.name }) { (artist, isRecommended) ->
            CoverCard(
                title = artist.name,
                detail = stringResource(if (isRecommended) R.string.band_similar_recommended else R.string.band_similar_genre),
                coverUri = artist.sampleArtUri,
                placeholder = Icons.Outlined.Person,
                shape = CircleShape,
                modifier = Modifier.width(120.dp),
                onClick = { onOpen(artist.name) }
            )
        }
    }
}

/** Wikimedia rejects requests that don't say which app they come from. */
@Composable
private fun WebImage(
    url: String?,
    description: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onError: () -> Unit = {}
) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(url)
            .addHeader("User-Agent", HttpHeaders.APP_USER_AGENT)
            .crossfade(true)
            .build(),
        contentDescription = description,
        contentScale = contentScale,
        onError = { onError() },
        modifier = modifier
    )
}

@Composable
private fun MetalArchivesContent(
    band: MetalArchivesBand,
    onSelectBand: (MetalArchivesRef) -> Unit,
    onOpenMember: (BandMember, bandId: Long) -> Unit,
    onOpenAlbum: (BandRelease, bandId: Long) -> Unit
) {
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
        band.lineup.forEach { member ->
            MemberRow(member) { onOpenMember(member, band.ref.id) }
        }
    }

    // The studio albums, or everything there is when the band has none
    val releases = band.releases.filter { it.type == "Full-length" }.ifEmpty { band.releases }
    if (releases.isNotEmpty()) {
        Spacer(Modifier.height(24.dp))
        SectionTitle(stringResource(R.string.band_discography))
        releases.forEach { release ->
            PictureRow(
                urls = release.coverUrls,
                placeholder = Icons.Outlined.Album,
                shape = RoundedCornerShape(LocalXpiderTokens.current.radiusAlbumArt),
                title = release.title,
                detail = "${release.year} · ${release.type}",
                action = Icons.Outlined.Info,
                actionLabel = stringResource(R.string.album_info_of, release.title),
                onAction = { onOpenAlbum(release, band.ref.id) }.takeIf { release.pageUrl != null }
            )
        }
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
internal fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
internal fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Someone who plays, with their photo and the way to their other bands. */
@Composable
internal fun MemberRow(member: BandMember, onOpen: () -> Unit) {
    PictureRow(
        urls = member.photoUrls,
        placeholder = Icons.Outlined.Person,
        shape = CircleShape,
        title = member.name,
        detail = member.role,
        action = Icons.Outlined.Groups,
        actionLabel = stringResource(R.string.member_other_bands, member.name),
        onAction = onOpen.takeIf { member.pageUrl != null }
    )
}

@Composable
private fun PictureRow(
    urls: List<String>,
    placeholder: ImageVector,
    shape: Shape,
    title: String,
    detail: String,
    action: ImageVector,
    actionLabel: String,
    onAction: (() -> Unit)?
) {
    Row(modifier = Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        WebPicture(urls, placeholder, shape, Modifier.size(56.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotBlank()) Message(detail)
        }
        if (onAction != null) {
            IconButton(onClick = onAction) {
                Icon(action, contentDescription = actionLabel, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The first of [urls] that exists, over an icon that stays when there is none. */
@Composable
internal fun WebPicture(urls: List<String>, placeholder: ImageVector, shape: Shape, modifier: Modifier = Modifier) {
    var attempt by remember(urls) { mutableIntStateOf(0) }
    Box(
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(placeholder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        urls.getOrNull(attempt)?.let { url ->
            WebImage(url = url, description = null, modifier = Modifier.fillMaxSize(), onError = { attempt++ })
        }
    }
}

@Composable
internal fun OpenPageButton(url: String, label: Int = R.string.band_open_page) {
    val uriHandler = LocalUriHandler.current
    OutlinedButton(
        // Throws when no app can open web pages
        onClick = { runCatching { uriHandler.openUri(url) } },
        modifier = Modifier.padding(top = 16.dp)
    ) {
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label).uppercase())
    }
}
