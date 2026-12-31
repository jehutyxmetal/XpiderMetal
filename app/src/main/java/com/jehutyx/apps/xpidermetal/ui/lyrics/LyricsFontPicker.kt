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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcon
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcons
import com.jehutyx.apps.xpidermetal.ui.player.NamedStylePicker
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton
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

/** Null for none. */
@Composable
internal fun LyricsIcon.painter(): Painter? = when (this) {
    LyricsIcon.NONE -> null
    LyricsIcon.SINGER -> painterResource(R.drawable.ic_singer)
    LyricsIcon.MIC -> rememberVectorPainter(Icons.Outlined.Mic)
    LyricsIcon.VOICE -> rememberVectorPainter(Icons.Outlined.RecordVoiceOver)
    LyricsIcon.SKULL -> painterResource(R.drawable.ic_skull)
    LyricsIcon.NOTE -> rememberVectorPainter(Icons.Outlined.MusicNote)
    LyricsIcon.EQUALIZER -> rememberVectorPainter(Icons.Outlined.GraphicEq)
    LyricsIcon.HEADPHONES -> rememberVectorPainter(Icons.Outlined.Headphones)
    LyricsIcon.VINYL -> rememberVectorPainter(Icons.Outlined.Album)
    LyricsIcon.SPEAKER -> rememberVectorPainter(Icons.Outlined.Speaker)
    LyricsIcon.PIANO -> rememberVectorPainter(Icons.Outlined.Piano)
    LyricsIcon.GUITAR -> painterResource(R.drawable.ic_guitar)
    LyricsIcon.BOLT -> rememberVectorPainter(Icons.Outlined.Bolt)
    LyricsIcon.FIRE -> rememberVectorPainter(Icons.Outlined.LocalFireDepartment)
    LyricsIcon.STAR -> rememberVectorPainter(Icons.Outlined.Star)
    LyricsIcon.MOON -> rememberVectorPainter(Icons.Outlined.NightsStay)
}

@get:StringRes
private val LyricsIcon.label: Int
    get() = when (this) {
        LyricsIcon.NONE -> R.string.build_none
        LyricsIcon.SINGER -> R.string.lyrics_icon_singer
        LyricsIcon.MIC -> R.string.lyrics_icon_mic
        LyricsIcon.VOICE -> R.string.lyrics_icon_voice
        LyricsIcon.SKULL -> R.string.lyrics_icon_skull
        LyricsIcon.NOTE -> R.string.lyrics_icon_note
        LyricsIcon.EQUALIZER -> R.string.lyrics_icon_equalizer
        LyricsIcon.HEADPHONES -> R.string.lyrics_icon_headphones
        LyricsIcon.VINYL -> R.string.lyrics_icon_vinyl
        LyricsIcon.SPEAKER -> R.string.lyrics_icon_speaker
        LyricsIcon.PIANO -> R.string.lyrics_icon_piano
        LyricsIcon.GUITAR -> R.string.lyrics_icon_guitar
        LyricsIcon.BOLT -> R.string.lyrics_icon_bolt
        LyricsIcon.FIRE -> R.string.lyrics_icon_fire
        LyricsIcon.STAR -> R.string.lyrics_icon_star
        LyricsIcon.MOON -> R.string.lyrics_icon_moon
    }

/** The icon of each moment of a song. */
@Composable
internal fun LyricsIconsPicker(icons: LyricsIcons, onChange: (LyricsIcons) -> Unit) {
    val visible = LyricsIcon.entries - LyricsIcon.NONE
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        IconRow(R.string.lyrics_icon_when_voice, LyricsIcon.entries, icons.voice) { onChange(icons.copy(voice = it)) }
        IconRow(R.string.lyrics_icon_when_music, visible, icons.music) { onChange(icons.copy(music = it)) }
        IconRow(R.string.lyrics_icon_when_solo, visible, icons.solo) { onChange(icons.copy(solo = it)) }
    }
}

@Composable
private fun IconRow(@StringRes title: Int, all: List<LyricsIcon>, selected: LyricsIcon, onSelect: (LyricsIcon) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        NamedStylePicker(all, selected, { stringResource(it.label) }, onSelect) { icon ->
            // On black in every theme
            icon.painter()?.let { Icon(it, contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(34.dp)) }
        }
    }
}

@Composable
internal fun LyricsStylePicker(font: LyricsFont, icons: LyricsIcons, sample: String, onFont: (LyricsFont) -> Unit, onIcons: (LyricsIcons) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LyricsIconsPicker(icons, onIcons)
        Text(stringResource(R.string.lyrics_font), style = MaterialTheme.typography.titleMedium)
        LyricsFontPicker(font, sample, onFont)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsStyleSheet(
    font: LyricsFont, icons: LyricsIcons, sample: String, onFont: (LyricsFont) -> Unit, onIcons: (LyricsIcons) -> Unit, onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.lyrics_style), style = MaterialTheme.typography.titleLarge)
            // It stays in sight while the options move
            LyricsSample(font, icons, sample)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                LyricsStylePicker(font, icons, sample, onFont, onIcons)
            }
        }
    }
}
