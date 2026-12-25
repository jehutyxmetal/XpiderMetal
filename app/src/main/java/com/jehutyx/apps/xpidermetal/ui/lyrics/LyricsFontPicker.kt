package com.jehutyx.apps.xpidermetal.ui.lyrics

import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.ui.theme.Doto
import com.jehutyx.apps.xpidermetal.ui.theme.SpaceGrotesk
import com.jehutyx.apps.xpidermetal.ui.theme.SpaceMono

/** Those of the phone fall back to its usual one if the maker left them out. */
private val systemFamilies: Map<LyricsFont, FontFamily> by lazy {
    mapOf(
        LyricsFont.CONDENSED to "sans-serif-condensed",
        LyricsFont.TYPEWRITER to "serif-monospace",
        LyricsFont.SMALL_CAPS to "sans-serif-smallcaps",
        LyricsFont.CASUAL to "casual"
    ).mapValues { (_, name) -> FontFamily(Typeface.create(name, Typeface.NORMAL)) }
}

internal val LyricsFont.family: FontFamily
    get() = when (this) {
        LyricsFont.GROTESK -> SpaceGrotesk
        LyricsFont.MONO -> SpaceMono
        LyricsFont.DOTO -> Doto
        LyricsFont.SANS -> FontFamily.SansSerif
        LyricsFont.SERIF -> FontFamily.Serif
        LyricsFont.CURSIVE -> FontFamily.Cursive
        else -> systemFamilies.getValue(this)
    }

@get:StringRes
internal val LyricsFont.label: Int
    get() = when (this) {
        LyricsFont.GROTESK -> R.string.font_grotesk
        LyricsFont.MONO -> R.string.font_mono
        LyricsFont.DOTO -> R.string.font_doto
        LyricsFont.SANS -> R.string.font_sans
        LyricsFont.CONDENSED -> R.string.font_condensed
        LyricsFont.SERIF -> R.string.font_serif
        LyricsFont.TYPEWRITER -> R.string.font_typewriter
        LyricsFont.SMALL_CAPS -> R.string.font_small_caps
        LyricsFont.CASUAL -> R.string.font_casual
        LyricsFont.CURSIVE -> R.string.font_cursive
    }

/** Each one shows [sample] as the lyrics will look. */
@Composable
internal fun LyricsFontPicker(selected: LyricsFont, sample: String, onSelect: (LyricsFont) -> Unit) {
    Column {
        LyricsFont.entries.forEach { font ->
            val isSelected = font == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(font) })
                    .heightIn(min = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RadioButton(selected = isSelected, onClick = null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(font.label).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = sample,
                        fontFamily = font.family,
                        fontSize = 20.sp,
                        lineHeight = 27.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsFontSheet(selected: LyricsFont, sample: String, onSelect: (LyricsFont) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.lyrics_font), style = MaterialTheme.typography.titleLarge)
            LyricsFontPicker(selected, sample, onSelect)
        }
    }
}
