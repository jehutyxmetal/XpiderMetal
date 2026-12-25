package com.jehutyx.apps.xpidermetal.ui.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.band.MemberBand
import com.jehutyx.apps.xpidermetal.data.band.MemberBandGroup
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** The other bands and projects of someone. Those of the library open there, and the others in their web page. */
@Composable
fun MemberInfoScreen(
    viewModel: MemberInfoViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    InfoScaffold(title = viewModel.name, onBack = onBack, onOpenNowPlaying = onOpenNowPlaying) {
        SourceSection("Encyclopaedia Metallum", viewModel.name, state.page, viewModel::load) { (photoUrl, bands) ->
            if (photoUrl != null) {
                WebPicture(
                    urls = listOf(photoUrl),
                    placeholder = Icons.Outlined.Person,
                    shape = RoundedCornerShape(LocalXpiderTokens.current.radiusCard),
                    modifier = Modifier.size(200.dp)
                )
            }
            if (bands.isEmpty()) Message(stringResource(R.string.member_no_other_bands))
            MemberBandGroup.entries.forEach { group ->
                val inGroup = bands.filter { it.group == group }
                if (inGroup.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    SectionTitle(stringResource(group.titleRes))
                    inGroup.forEach { band ->
                        val libraryName = state.inLibrary[band.name]
                        BandRow(
                            band = band,
                            isInLibrary = libraryName != null,
                            onClick = when {
                                libraryName != null -> ({ onOpenArtist(libraryName) })
                                // Throws when no app can open web pages
                                band.pageUrl != null -> ({ runCatching { uriHandler.openUri(band.pageUrl) } })
                                else -> null
                            }
                        )
                    }
                }
            }
            OpenPageButton(viewModel.pageUrl)
        }
    }
}

private val MemberBandGroup.titleRes: Int
    get() = when (this) {
        MemberBandGroup.ACTIVE -> R.string.member_bands_active
        MemberBandGroup.PAST -> R.string.member_bands_past
        MemberBandGroup.LIVE -> R.string.member_bands_live
        MemberBandGroup.GUEST -> R.string.member_bands_guest
    }

@Composable
private fun BandRow(band: MemberBand, isInLibrary: Boolean, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(band.name, style = MaterialTheme.typography.titleMedium)
            if (band.role.isNotBlank()) Message(band.role)
            if (isInLibrary) {
                Text(
                    text = stringResource(R.string.member_in_library).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (onClick != null) {
            Icon(
                if (isInLibrary) Icons.AutoMirrored.Outlined.KeyboardArrowRight else Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = stringResource(if (isInLibrary) R.string.member_open_in_library else R.string.band_open_page),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp).size(20.dp)
            )
        }
    }
}
