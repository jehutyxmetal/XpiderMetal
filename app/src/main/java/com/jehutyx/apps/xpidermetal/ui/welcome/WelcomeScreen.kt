package com.jehutyx.apps.xpidermetal.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.game.PuzzleSolver
import com.jehutyx.apps.xpidermetal.core.game.SlidingPuzzle
import com.jehutyx.apps.xpidermetal.ui.components.BirthdayField
import com.jehutyx.apps.xpidermetal.ui.components.ModePicker
import com.jehutyx.apps.xpidermetal.ui.game.LaneColors
import com.jehutyx.apps.xpidermetal.ui.game.PuzzleBoard
import com.jehutyx.apps.xpidermetal.ui.settings.LanguagePicker
import com.jehutyx.apps.xpidermetal.ui.settings.ThemePicker
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.vis.VisScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the user has allowed, and how to ask for the rest. */
class WelcomePermissions(
    val hasAudio: Boolean,
    val hasNotifications: Boolean,
    val hasFiles: Boolean,
    val onAskAudio: () -> Unit,
    /** Null where Android doesn't ask for it. */
    val onAskNotifications: (() -> Unit)?,
    val onAskFiles: () -> Unit
)

private enum class WelcomePage { LOOK, MUSIC, SURPRISE, VIS, GAMES, AI, PERMISSIONS, MODE }

/** Once, the first time: what the app does, what it needs and how much of it to show. */
@Composable
fun WelcomeScreen(permissions: WelcomePermissions) {
    val viewModel: WelcomeViewModel = hiltViewModel()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val birthday by viewModel.birthday.collectAsStateWithLifecycle()
    val pager = rememberPagerState { WelcomePage.entries.size }
    val scope = rememberCoroutineScope()
    val tokens = LocalXpiderTokens.current
    val isLast = pager.currentPage == WelcomePage.entries.lastIndex
    var sawPermissions by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pager.settledPage) { if (pager.settledPage == WelcomePage.PERMISSIONS.ordinal) sawPermissions = true }

    BackHandler(enabled = pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.End) {
                // Whoever is in a hurry still chooses the mode
                if (!isLast) {
                    TextButton(onClick = { scope.launch { pager.scrollToPage(WelcomePage.MODE.ordinal) } }) {
                        Text(stringResource(R.string.welcome_skip).uppercase())
                    }
                }
            }
            HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = tokens.spaceLg),
                        verticalArrangement = Arrangement.spacedBy(tokens.spaceMd)
                    ) {
                        when (WelcomePage.entries[index]) {
                            WelcomePage.LOOK -> {
                                val theme by viewModel.theme.collectAsStateWithLifecycle()
                                Heading(R.string.welcome_look_title, R.string.welcome_look_desc)
                                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                                LanguagePicker(theme.language, viewModel::setLanguage)
                                Text(stringResource(R.string.settings_theme_section), style = MaterialTheme.typography.titleMedium)
                                ThemePicker(theme, viewModel::setThemeMode, viewModel::setDarkMode, viewModel::setPalette)
                                Point(Icons.Outlined.Style, R.string.welcome_look_builds)
                            }
                            WelcomePage.MUSIC -> MusicPage()
                            WelcomePage.SURPRISE -> SurprisePage()
                            WelcomePage.VIS -> VisPage()
                            WelcomePage.GAMES -> GamesPage()
                            WelcomePage.AI -> AiPage()
                            WelcomePage.PERMISSIONS -> PermissionsPage(permissions)
                            WelcomePage.MODE -> {
                                Heading(R.string.welcome_mode_title, R.string.welcome_mode_desc)
                                ModePicker(mode, viewModel::setMode)
                                BirthdayField(birthday, viewModel::setBirthday, Modifier.padding(vertical = tokens.spaceMd))
                            }
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(tokens.spaceLg), verticalAlignment = Alignment.CenterVertically) {
                Dots(pager.currentPage, Modifier.weight(1f))
                Button(onClick = {
                    if (isLast) viewModel.finish(sawPermissions) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }) { Text(stringResource(if (isLast) R.string.welcome_start else R.string.welcome_next).uppercase()) }
            }
        }
    }
}

@Composable
private fun Dots(current: Int, modifier: Modifier) {
    val label = stringResource(R.string.welcome_page, current + 1, WelcomePage.entries.size)
    Row(modifier = modifier.semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(WelcomePage.entries.size) { index ->
            val color = if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.size(8.dp).background(color, CircleShape))
        }
    }
}

@Composable
private fun MusicPage() {
    Image(
        painter = painterResource(R.mipmap.ic_launcher_foreground),
        contentDescription = null,
        modifier = Modifier.padding(vertical = 16.dp).size(140.dp).clip(CircleShape).scale(1.64f)
    )
    Heading(R.string.welcome_music_title, R.string.welcome_music_desc)
    Point(Icons.Outlined.Lyrics, R.string.welcome_music_1)
    Point(Icons.Outlined.Equalizer, R.string.welcome_music_2)
    Point(Icons.Outlined.Bedtime, R.string.welcome_music_3)
    Point(Icons.Outlined.DirectionsCar, R.string.welcome_music_4)
}

@Composable
private fun SurprisePage() {
    // The die rolls to one side and comes back
    val roll by rememberInfiniteTransition(label = "die").animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "roll"
    )
    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Outlined.Casino,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(96.dp).graphicsLayer {
                translationX = roll * 80.dp.toPx()
                rotationZ = roll * 180f
            }
        )
    }
    Heading(R.string.surprise_me, R.string.welcome_surprise_desc)
    Point(Icons.Outlined.CalendarMonth, R.string.welcome_surprise_1)
    Point(Icons.Outlined.Cake, R.string.welcome_surprise_2)
}

@Composable
private fun VisPage() {
    VisScene(
        songs = emptyList(),
        mood = null,
        modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(LocalXpiderTokens.current.radiusCard))
    )
    Heading(R.string.vis_title, R.string.welcome_vis_desc)
    Point(Icons.Outlined.Home, R.string.welcome_vis_1)
    Point(Icons.Outlined.PersonSearch, R.string.welcome_vis_2)
    Point(Icons.Outlined.PhoneAndroid, R.string.welcome_vis_3)
    Point(Icons.Outlined.TheaterComedy, R.string.welcome_vis_4, tint = MaterialTheme.colorScheme.primary)
}

@Composable
private fun GamesPage() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).height(168.dp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)
    ) {
        FallingNotes(Modifier.width(120.dp).fillMaxHeight())
        PuzzleThatSolvesItself(Modifier.size(168.dp))
    }
    Heading(R.string.games_title, R.string.welcome_games_desc)
    Point(Icons.Outlined.MusicNote, R.string.welcome_games_1)
    Point(Icons.Outlined.Extension, R.string.welcome_games_2)
    Point(Icons.Outlined.PersonSearch, R.string.welcome_games_3)
    Point(Icons.Outlined.Settings, R.string.welcome_games_4)
}

/** As in Metal Hero: a note for each lane, one after the other. */
@Composable
private fun FallingNotes(modifier: Modifier) {
    val fall by rememberInfiniteTransition(label = "notes").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing)),
        label = "fall"
    )
    val line = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val lane = size.width / LaneColors.size
        val radius = lane * 0.36f
        val target = size.height - radius * 1.5f
        LaneColors.forEachIndexed { index, color ->
            val x = lane * (index + 0.5f)
            drawLine(line, Offset(x, 0f), Offset(x, target), strokeWidth = 1.dp.toPx())
            drawCircle(color, radius, Offset(x, target), style = Stroke(2.dp.toPx()))
            // They don't come in the order of the lanes
            val part = (fall + index * 2 % LaneColors.size / LaneColors.size.toFloat()) % 1f
            drawCircle(color, radius * (0.5f + 0.4f * part), Offset(x, target * part))
        }
    }
}

/** The icon of the app in pieces, which go to their places again and again. */
@Composable
private fun PuzzleThatSolvesItself(modifier: Modifier) {
    val painter = painterResource(R.mipmap.ic_launcher_foreground)
    val density = LocalDensity.current
    val picture = remember(painter) {
        ImageBitmap(PICTURE_SIZE, PICTURE_SIZE).also { bitmap ->
            val whole = Size(PICTURE_SIZE.toFloat(), PICTURE_SIZE.toFloat())
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), whole) {
                // Without the margin that the icons have
                scale(1.64f) { with(painter) { draw(whole) } }
            }
        }
    }
    var puzzle by remember { mutableStateOf(SlidingPuzzle.shuffled(3)) }
    LaunchedEffect(Unit) {
        while (true) {
            val steps = withContext(Dispatchers.Default) { PuzzleSolver.solve(puzzle) }
            for (place in steps) {
                delay(280)
                puzzle = puzzle.move(place)
            }
            delay(2_500)
            puzzle = SlidingPuzzle.shuffled(3)
        }
    }
    PuzzleBoard(puzzle, picture, showsNumbers = false, showsAll = puzzle.isSolved, onMove = null, modifier = modifier)
}

private const val PICTURE_SIZE = 480

@Composable
private fun AiPage() {
    Icon(
        Icons.Outlined.AutoAwesome,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 16.dp).size(80.dp)
    )
    Heading(R.string.welcome_ai_title, R.string.welcome_ai_desc)
    Point(Icons.Outlined.Lyrics, R.string.welcome_ai_1)
    Point(Icons.Outlined.Mood, R.string.welcome_ai_2)
    Point(Icons.Outlined.Brush, R.string.welcome_ai_3)
    Point(Icons.Outlined.PrivacyTip, R.string.welcome_ai_4)
}

@Composable
private fun ColumnScope.PermissionsPage(permissions: WelcomePermissions) {
    Heading(R.string.welcome_permissions_title, R.string.welcome_permissions_desc)
    Permission(Icons.Outlined.MusicNote, R.string.welcome_audio, R.string.welcome_audio_desc, permissions.hasAudio, permissions.onAskAudio)
    permissions.onAskNotifications?.let { ask ->
        Permission(
            Icons.Outlined.Notifications, R.string.welcome_notifications, R.string.welcome_notifications_desc, permissions.hasNotifications, ask
        )
    }
    Permission(Icons.Outlined.FolderOpen, R.string.welcome_files, R.string.welcome_files_desc, permissions.hasFiles, permissions.onAskFiles)
}

@Composable
private fun Permission(icon: ImageVector, @StringRes title: Int, @StringRes reason: Int, isAllowed: Boolean, onAsk: () -> Unit) {
    val tokens = LocalXpiderTokens.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = tokens.spaceSm), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null)
        Column(modifier = Modifier.weight(1f).padding(horizontal = tokens.spaceMd)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(reason), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isAllowed) {
            Icon(Icons.Outlined.Check, contentDescription = stringResource(R.string.welcome_allowed), tint = tokens.badgeSyncedColor)
        } else {
            OutlinedButton(onClick = onAsk) { Text(stringResource(R.string.welcome_allow)) }
        }
    }
}

@Composable
private fun Heading(@StringRes title: Int, @StringRes text: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Point(icon: ImageVector, @StringRes text: Int, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
    }
}
