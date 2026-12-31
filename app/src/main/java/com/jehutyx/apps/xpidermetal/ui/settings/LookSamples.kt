package com.jehutyx.apps.xpidermetal.ui.settings

import android.os.Build
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.BackgroundEffect
import com.jehutyx.apps.xpidermetal.core.model.BackgroundSettings
import com.jehutyx.apps.xpidermetal.core.model.CoverMotion
import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.DarkModePreference
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.Look
import com.jehutyx.apps.xpidermetal.core.model.LyricsFont
import com.jehutyx.apps.xpidermetal.core.model.PresetBuild
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.model.ThemeConfig
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.core.model.TitleFont
import com.jehutyx.apps.xpidermetal.core.model.VisualizerStyle
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import com.jehutyx.apps.xpidermetal.ui.components.TrackArtwork
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsIconsPicker
import com.jehutyx.apps.xpidermetal.ui.lyrics.LyricsSample
import com.jehutyx.apps.xpidermetal.ui.lyrics.family
import com.jehutyx.apps.xpidermetal.ui.lyrics.label
import com.jehutyx.apps.xpidermetal.ui.player.FramePicker
import com.jehutyx.apps.xpidermetal.ui.player.MovingCover
import com.jehutyx.apps.xpidermetal.ui.player.NamedStylePicker
import com.jehutyx.apps.xpidermetal.ui.player.PlayerBackground
import com.jehutyx.apps.xpidermetal.ui.player.ProgressTrack
import com.jehutyx.apps.xpidermetal.ui.player.drawFrameStyle
import com.jehutyx.apps.xpidermetal.ui.player.drawSpectrum
import com.jehutyx.apps.xpidermetal.ui.player.label
import com.jehutyx.apps.xpidermetal.ui.player.sampleLevels
import com.jehutyx.apps.xpidermetal.ui.player.width
import com.jehutyx.apps.xpidermetal.ui.theme.AlbumArtPaletteExtractor
import com.jehutyx.apps.xpidermetal.ui.theme.DynamicArtColors
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.XpiderMetalTheme
import com.jehutyx.apps.xpidermetal.ui.theme.forSong
import kotlin.math.sin

/** For when nothing plays. */
internal const val SAMPLE_COVER = "android.resource://${BuildConfig.APPLICATION_ID}/drawable/about_logo"

/** The parts of a look, in the order in which it is made. */
internal enum class LookPart(@StringRes val title: Int, @StringRes val hint: Int) {
    BASE(R.string.build_part_base, R.string.build_part_base_hint),
    COLORS(R.string.build_part_colors, R.string.build_part_colors_hint),
    COVER(R.string.build_part_cover, R.string.build_part_cover_hint),
    MUSIC(R.string.build_part_music, R.string.build_part_music_hint),
    LYRICS(R.string.build_part_lyrics, R.string.build_part_lyrics_hint)
}

/**
 * What a look has, each option as it would be seen.
 *
 * @param only one of its parts. Null for all of them
 * @param first the look that it was before choosing anything, to be able to go back to it
 */
internal fun LazyListScope.lookOptions(look: Look, cover: String, only: LookPart? = null, first: Look? = null, onChange: (Look) -> Unit) {
    val now = look.normalized()
    if (only == null || only == LookPart.BASE) baseOptions(now, cover, first?.normalized(), onChange)
    if (only == null || only == LookPart.COLORS) colorOptions(look, cover, onChange)
    if (only == null || only == LookPart.COVER) coverOptions(look, cover, onChange)
    if (only == null || only == LookPart.MUSIC) musicOptions(look, cover, onChange)
    if (only == null || only == LookPart.LYRICS) lyricsOptions(look, cover, onChange)
}

private fun LazyListScope.baseOptions(now: Look, cover: String, first: Look?, onChange: (Look) -> Unit) = item {
    val presets = PresetBuild.entries.map { it.look.normalized() }
    val all = (listOfNotNull(first) + presets).distinct()
    Samples(R.string.build_from, all, now, { look -> stringResource(PresetBuild.entries.getOrNull(presets.indexOf(look))?.label ?: R.string.build_from_now) }, onChange) {
        LookMiniature(it, cover)
    }
}

private fun LazyListScope.colorOptions(look: Look, cover: String, onChange: (Look) -> Unit) {
    val now = look.normalized()
    item {
        Samples(R.string.settings_theme_section, ThemeMode.entries, look.theme, { stringResource(it.label) }, { onChange(look.copy(theme = it)) }) {
            ThemeSample(look.copy(theme = it).normalized(), cover)
        }
    }
    if (look.theme.hasDarkMode) {
        item {
            Samples(null, DarkModePreference.entries, look.darkMode, { stringResource(it.label) }, { onChange(look.copy(darkMode = it)) }) {
                ThemeSample(look.copy(darkMode = it), cover)
            }
        }
    }
    if (look.theme == ThemeMode.HUICHOL) {
        item {
            Samples(R.string.title_font, TitleFont.entries, look.titleFont, { stringResource(it.label) }, { onChange(look.copy(titleFont = it)) }) {
                TitleSample(look.copy(titleFont = it), cover)
            }
        }
    }
    if (look.theme == ThemeMode.CUSTOM) {
        // One that the user mixed in the theme stays among them
        item {
            Samples(R.string.preset_palettes, (CustomThemePalette.Presets + listOfNotNull(now.palette)).distinct(), now.palette, { it.name }, { onChange(look.copy(palette = it)) }) {
                ThemeSample(look.copy(palette = it), cover)
            }
        }
    }
}

private fun LazyListScope.coverOptions(look: Look, cover: String, onChange: (Look) -> Unit) {
    item {
        Section(R.string.cover_frame) { FramePicker(look.frame) { onChange(look.copy(frame = it)) } }
    }
    item {
        Samples(R.string.cover_effects, listOf<CoverEffect?>(null) + CoverEffect.entries, look.effect, { stringResource(it.label) }, { onChange(look.copy(effect = it)) }) {
            TrackArtwork(cover, size = 76.dp, cornerRadius = 0.dp, effect = it)
        }
    }
    item {
        Samples(R.string.cover_motion, CoverMotion.entries, look.motion, { stringResource(it.label) }, { onChange(look.copy(motion = it)) }) {
            MovingCover(it, isMoving = true, Modifier.fillMaxSize()) { TrackArtwork(cover, size = 76.dp, cornerRadius = 0.dp, effect = look.effect) }
        }
    }
}

private fun LazyListScope.musicOptions(look: Look, cover: String, onChange: (Look) -> Unit) {
    val now = look.normalized()
    item {
        Samples(
            R.string.visualizer, listOf<VisualizerStyle?>(null) + VisualizerStyle.entries, look.visualizer.takeIf { look.hasVisualizer },
            { stringResource(it?.label ?: R.string.build_none) },
            { onChange(if (it == null) look.copy(hasVisualizer = false) else look.copy(hasVisualizer = true, visualizer = it)) }
        ) { style ->
            val signal = LocalXpiderTokens.current.signal
            if (style != null) Canvas(Modifier.fillMaxSize()) { drawSpectrum(style, look.visualizerSize, sampleLevels, Color.White, signal) }
        }
    }
    item {
        Samples(R.string.player_background, BackgroundEffect.entries, look.background, { stringResource(it.label) }, { onChange(look.copy(background = it)) }) {
            LookTheme(now, cover) { PlayerBackground(cover, BackgroundSettings(it, visibility = 0.6f)) }
        }
    }
    item {
        Samples(R.string.progress_effect, ProgressEffect.entries, look.progress, { stringResource(it.label) }, { onChange(look.copy(progress = it)) }) {
            LookTheme(now, cover) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                    ProgressTrack(0.6f, it, seed = 7L, animate = true, Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(28.dp))
                }
            }
        }
    }
}

private fun LazyListScope.lyricsOptions(look: Look, cover: String, onChange: (Look) -> Unit) {
    val now = look.normalized()
    item {
        Samples(R.string.lyrics_font, LyricsFont.entries, look.lyricsFont, { stringResource(it.label) }, { onChange(look.copy(lyricsFont = it)) }) {
            LookTheme(now, cover) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                    Text("Aa", fontFamily = it.family, fontSize = 32.sp, color = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
    }
    item {
        LyricsIconsPicker(look.lyricsIcons) { onChange(look.copy(lyricsIcons = it)) }
    }
}

@Composable
private fun Section(@StringRes title: Int?, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (title != null) Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    content()
}

@Composable
private fun <T> Samples(
    @StringRes title: Int?, all: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit, sample: @Composable BoxScope.(T) -> Unit
) = Section(title) { NamedStylePicker(all, selected, label, onSelect, sample) }

/** The theme of a [look] only for its [content]. */
@Composable
private fun LookTheme(look: Look, cover: String, ownsSystemBars: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val colors by produceState<DynamicArtColors?>(null, cover, look.theme) {
        value = if (look.theme == ThemeMode.AMOLED_DYNAMIC) AlbumArtPaletteExtractor.extract(context, cover) else null
    }
    XpiderMetalTheme(ThemeConfig(look.theme, look.darkMode, look.palette ?: CustomThemePalette.Presets.first(), titleFont = look.titleFont), colors, ownsSystemBars) {
        // There is nothing behind a sample
        CompositionLocalProvider(LocalXpiderTokens provides LocalXpiderTokens.current.copy(screen = MaterialTheme.colorScheme.background), content = content)
    }
}

/** A tiny screen of the app: a title, two songs and a button. */
@Composable
private fun ThemeSample(look: Look, cover: String) = LookTheme(look, cover) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(scheme.background).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.width(34.dp).height(6.dp).background(scheme.onBackground, CircleShape))
        listOf(scheme.secondary, LocalXpiderTokens.current.signal).forEach { color ->
            Row(
                Modifier.fillMaxWidth().background(scheme.surfaceVariant, RoundedCornerShape(3.dp)).padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.size(8.dp).background(color, RoundedCornerShape(2.dp)))
                Box(Modifier.width(30.dp).height(3.dp).background(scheme.onSurfaceVariant, CircleShape))
            }
        }
        Box(Modifier.align(Alignment.End).width(28.dp).height(10.dp).background(scheme.primary, CircleShape))
    }
}

/** A title and a song under it. */
@Composable
private fun TitleSample(look: Look, cover: String) = LookTheme(look, cover) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(scheme.background).padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Xpider", style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp), color = scheme.secondary, maxLines = 1)
        Text("Metal", style = MaterialTheme.typography.titleLarge.forSong().copy(fontSize = 15.sp), color = scheme.onBackground, maxLines = 1)
    }
}

/** A tiny player. It doesn't move, because there are many together. */
@Composable
internal fun LookMiniature(look: Look, cover: String) = LookTheme(look, cover) {
    Box(Modifier.fillMaxSize()) {
        PlayerBackground(cover, BackgroundSettings(look.background, look.backgroundVisibility))
        Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            SampleCover(look, cover, remember { mutableFloatStateOf(0f) }, frameWidth = 7.dp, corner = 3.dp, isMoving = false, Modifier.weight(1f).fillMaxWidth())
            ProgressTrack(0.6f, look.progress, seed = 7L, animate = false, Modifier.fillMaxWidth().height(12.dp))
        }
    }
}

/** With its frame and what is drawn on it. [seconds] move the music that is not heard. */
@Composable
private fun SampleCover(look: Look, cover: String, seconds: State<Float>, frameWidth: Dp, corner: Dp, isMoving: Boolean, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val outline = MaterialTheme.colorScheme.outline
    val signal = LocalXpiderTokens.current.signal
    val colors by produceState(AlbumArtPaletteExtractor.lastColorsOf(cover), cover) { value = AlbumArtPaletteExtractor.extractAll(context, cover) }
    val brush = remember(colors, look.frame, outline) {
        val shown = colors.take(4).ifEmpty { listOf(outline) }
        if (look.frame == FrameStyle.PLAIN || shown.size == 1) SolidColor(shown.first()) else Brush.sweepGradient(shown + shown.first())
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(minOf(maxWidth, maxHeight))
                .drawBehind { drawFrameStyle(look.frame, levelsAt(seconds.value), brush, frameWidth.toPx(), corner.toPx()) }
                .padding(frameWidth)
                .clip(RoundedCornerShape(corner))
        ) {
            MovingCover(look.motion, isMoving, Modifier.fillMaxSize()) {
                TrackArtwork(cover, size = 300.dp, cornerRadius = 0.dp, modifier = Modifier.fillMaxSize().scale(1.03f), effect = look.effect)
            }
            if (look.hasVisualizer) {
                Canvas(Modifier.matchParentSize()) {
                    val alpha = look.visualizerOpacity
                    drawRect(Color.Black.copy(alpha = 0.38f * alpha))
                    drawSpectrum(look.visualizer, look.visualizerSize, levelsAt(seconds.value), Color.White.copy(alpha = alpha), signal.copy(alpha = alpha))
                }
            }
        }
    }
}

/** What would be heard at that moment: each band goes at its own pace. */
internal fun levelsAt(seconds: Float): FloatArray =
    if (seconds == 0f) sampleLevels
    else FloatArray(sampleLevels.size) { (sampleLevels[it] * (0.65f + 0.35f * sin(seconds * (5f + it * 0.6f) + it * 1.3f))).coerceIn(0f, 1f) }

/** The player as it would be with the [look], which is not applied. */
@Composable
internal fun LookPreview(look: Look, cover: String, name: String, onDismiss: () -> Unit) {
    // Those of the app, since the window of a dialog is not always told of them
    val bars = WindowInsets.systemBars.asPaddingValues()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Android fits the window between the bars but what is in it is as tall as the screen, so its end would not be seen
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) window?.apply { attributes = attributes.apply { fitInsetsTypes = 0 } }
            else window?.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        }
        LookTheme(look, cover) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                val seconds = remember { mutableFloatStateOf(0f) }
                LaunchedEffect(Unit) {
                    val start = withFrameNanos { it }
                    while (true) withFrameNanos { seconds.floatValue = (it - start) / 1e9f }
                }
                PlayerBackground(cover, BackgroundSettings(look.background, look.backgroundVisibility))
                Column(Modifier.fillMaxSize().padding(bars).padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.build_preview), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(onDismiss) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
                    }
                    SampleCover(look, cover, seconds, look.frame.width, corner = 10.dp, isMoving = true, Modifier.weight(1f).fillMaxWidth())
                    Text(
                        name.ifEmpty { stringResource(R.string.build_sample_title) },
                        style = MaterialTheme.typography.headlineSmall.forSong(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                    )
                    Text(
                        stringResource(R.string.build_sample_artist),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth()
                    )
                    ProgressTrack(0.4f, look.progress, seed = 7L, animate = true, Modifier.padding(top = 12.dp).fillMaxWidth().height(28.dp))
                    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        // They are only a picture of the buttons
                        Icon(Icons.Outlined.SkipPrevious, contentDescription = null, modifier = Modifier.size(36.dp))
                        Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Pause, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp))
                        }
                        Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(36.dp))
                    }
                    LyricsSample(look.lyricsFont, look.lyricsIcons, stringResource(R.string.build_sample_line_1))
                }
            }
        }
    }
}
