package com.jehutyx.apps.xpidermetal.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PrivacyTip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.components.BirthdayField
import com.jehutyx.apps.xpidermetal.ui.components.ModePicker
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.vis.VisScene
import kotlinx.coroutines.launch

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

private enum class WelcomePage { MUSIC, SURPRISE, VIS, AI, PERMISSIONS, MODE }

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
                            WelcomePage.MUSIC -> MusicPage()
                            WelcomePage.SURPRISE -> SurprisePage()
                            WelcomePage.VIS -> VisPage()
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
}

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
