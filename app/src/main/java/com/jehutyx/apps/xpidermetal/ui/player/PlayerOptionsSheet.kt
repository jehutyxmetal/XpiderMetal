package com.jehutyx.apps.xpidermetal.ui.player

import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import com.jehutyx.apps.xpidermetal.core.model.CoverMotion
import com.jehutyx.apps.xpidermetal.core.model.CoverLook
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.BackgroundEffect
import com.jehutyx.apps.xpidermetal.core.model.BackgroundSettings
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.model.VisualizerSettings
import com.jehutyx.apps.xpidermetal.core.model.VisualizerStyle
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.roundToInt
import kotlin.math.sin

/** Picks how the song is shown without leaving it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerOptionsSheet(
    isMix: Boolean,
    onChangeMix: (Boolean) -> Unit,
    effect: ProgressEffect,
    isPlaying: Boolean,
    onSelectEffect: (ProgressEffect) -> Unit,
    visualizer: VisualizerSettings,
    onChangeVisualizer: (VisualizerSettings) -> Unit,
    albumArtUri: String?,
    look: CoverLook,
    onChangeLook: (CoverLook) -> Unit,
    background: BackgroundSettings,
    onChangeBackground: (BackgroundSettings) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        // It stays in view while the rest moves
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.player_options), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
        }
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            // One that is already on can always be turned off
            if (LocalAppMode.current.isAdvanced || isMix) {
                SwitchRow(R.string.mix_title, isMix, onChangeMix)
                Spacer(Modifier.height(16.dp))
            }
            SectionTitle(R.string.player_background)
            StylePicker(BackgroundEffect.entries, background.effect, BackgroundEffect::label, {
                onChangeBackground(background.copy(effect = it))
            }) { option ->
                // Clearer than behind the text, to tell them apart in such a small place
                PlayerBackground(albumArtUri, background.copy(effect = option, visibility = 0.6f))
            }
            if (background.effect.showsPicture) {
                Spacer(Modifier.height(8.dp))
                PercentSlider(R.string.background_visibility, background.visibility, BackgroundSettings.VISIBILITIES) {
                    onChangeBackground(background.copy(visibility = it))
                }
            }
            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.cover_effects)
            StylePicker(listOf(null) + CoverEffect.entries, look.effect, { it.label }, { onChangeLook(look.copy(effect = it)) }) { option ->
                TrackArtwork(albumArtUri, size = 76.dp, cornerRadius = 0.dp, effect = option)
            }
            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.cover_motion)
            StylePicker(CoverMotion.entries, look.motion, CoverMotion::label, { onChangeLook(look.copy(motion = it)) }) { option ->
                MovingCover(option, isMoving = true, Modifier.fillMaxSize()) {
                    TrackArtwork(albumArtUri, size = 76.dp, cornerRadius = 0.dp, effect = look.effect)
                }
            }
            Spacer(Modifier.height(24.dp))
            SectionTitle(R.string.cover_frame)
            FramePicker(visualizer.frame) { onChangeVisualizer(visualizer.copy(frame = it)) }
            Spacer(Modifier.height(24.dp))
            SwitchRow(R.string.visualizer, visualizer.isEnabled) { onChangeVisualizer(visualizer.copy(isEnabled = it)) }
            if (visualizer.isEnabled) {
                VisualizerPicker(visualizer) { onChangeVisualizer(visualizer.copy(style = it)) }
                Spacer(Modifier.height(8.dp))
                PercentSlider(R.string.visualizer_opacity, visualizer.opacity, VisualizerSettings.OPACITIES) {
                    onChangeVisualizer(visualizer.copy(opacity = it))
                }
                PercentSlider(R.string.visualizer_size, visualizer.size, VisualizerSettings.SIZES) {
                    onChangeVisualizer(visualizer.copy(size = it))
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle(R.string.progress_effect)
            StylePicker(ProgressEffect.entries, effect, ProgressEffect::label, onSelectEffect) { option ->
                ProgressTrack(
                    fraction = 0.6f,
                    effect = option,
                    seed = 7L,
                    animate = isPlaying,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 8.dp)
                        .fillMaxWidth()
                        .height(28.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun SwitchRow(label: Int, isChecked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isChecked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Switch(checked = isChecked, onCheckedChange = null)
    }
}

@Composable
private fun PercentSlider(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    // Its own copy, since the saved one arrives later than the finger
    var percent by remember { mutableIntStateOf((value * 100).roundToInt()) }
    val name = stringResource(label)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name.uppercase(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(88.dp))
        Slider(
            value = percent / 100f,
            onValueChange = {
                // In steps of ten, without drawing a mark for each
                val chosen = (it * 10).roundToInt() * 10
                if (chosen != percent) {
                    percent = chosen
                    onChange(chosen / 100f)
                }
            },
            valueRange = range,
            modifier = Modifier.weight(1f).semantics { contentDescription = name }
        )
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp)
        )
    }
}

/** Always the same moment of a song, enough to tell the styles apart. */
internal val sampleLevels = FloatArray(16) { (0.85f - it * 0.035f) * (0.55f + 0.45f * sin(it * 1.7f)) }

@Composable
internal fun VisualizerPicker(settings: VisualizerSettings, onSelect: (VisualizerStyle) -> Unit) {
    val signal = LocalXpiderTokens.current.signal
    StylePicker(VisualizerStyle.entries, settings.style, VisualizerStyle::label, onSelect) { style ->
        Canvas(Modifier.fillMaxSize()) {
            drawSpectrum(
                style, settings.size, sampleLevels, Color.White.copy(alpha = settings.opacity), signal.copy(alpha = settings.opacity)
            )
        }
    }
}

@Composable
internal fun FramePicker(selected: FrameStyle, onSelect: (FrameStyle) -> Unit) {
    val cover = MaterialTheme.colorScheme.surfaceVariant
    val colors = listOf(Color.White, Color(0xFF6E6E6E), Color.White, Color(0xFF6E6E6E), Color.White)
    StylePicker(FrameStyle.entries, selected, FrameStyle::label, onSelect) { style ->
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val width = (if (style.width > 6.dp) 14.dp else 4.dp).toPx()
            val corner = 4.dp.toPx()
            val brush = if (style == FrameStyle.GRADIENT) Brush.sweepGradient(colors) else SolidColor(Color.White)
            drawFrameStyle(style, sampleLevels, brush, width, corner)
            drawRoundRect(
                cover, Offset(width, width), Size(size.width - 2 * width, size.height - 2 * width), CornerRadius(corner)
            )
        }
    }
}

/** Each option with its [preview] on black. */
@Composable
private fun <T> StylePicker(
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    onSelect: (T) -> Unit,
    preview: @Composable BoxScope.(T) -> Unit
) = NamedStylePicker(options, selected, { stringResource(label(it)) }, onSelect, preview)

/** The same for those whose name is not a text of the app. Nothing is chosen if [selected] is not one of them. */
@Composable
internal fun <T> NamedStylePicker(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    preview: @Composable BoxScope.(T) -> Unit
) {
    // Begins with the chosen one in view, and only draws those that are
    val state = rememberLazyListState((options.indexOf(selected) - 1).coerceAtLeast(0))
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(options) { option ->
            val isSelected = option == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .width(76.dp)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) })
            ) {
                Box(
                    Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(8.dp)
                        )
                ) { preview(option) }
                Text(
                    text = label(option).uppercase(),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ProgressEffectPicker(
    selected: ProgressEffect,
    animate: Boolean,
    onSelect: (ProgressEffect) -> Unit
) {
    Column {
        ProgressEffect.entries.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .selectable(
                        selected = option == selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(
                    text = stringResource(option.label).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.width(88.dp)
                )
                ProgressTrack(
                    fraction = 0.6f,
                    effect = option,
                    seed = 7L,
                    animate = animate,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                )
            }
        }
    }
}

@get:StringRes
internal val ProgressEffect.label: Int
    get() = when (this) {
        ProgressEffect.LINE -> R.string.effect_line
        ProgressEffect.SEGMENTS -> R.string.effect_segments
        ProgressEffect.WAVE -> R.string.effect_wave
        ProgressEffect.BARS -> R.string.effect_bars
        ProgressEffect.DOTS -> R.string.effect_dots
        ProgressEffect.CAPSULE -> R.string.effect_capsule
        ProgressEffect.TICKS -> R.string.effect_ticks
        ProgressEffect.PULSE -> R.string.effect_pulse
        ProgressEffect.ZIGZAG -> R.string.effect_zigzag
        ProgressEffect.COMET -> R.string.effect_comet
        ProgressEffect.STRING -> R.string.effect_string
        ProgressEffect.DIAMONDS -> R.string.effect_diamonds
        ProgressEffect.TAPE -> R.string.effect_tape
        ProgressEffect.NOTHING -> R.string.effect_nothing
        ProgressEffect.BEADS -> R.string.effect_beads
    }
