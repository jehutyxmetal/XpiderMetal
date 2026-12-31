package com.jehutyx.apps.xpidermetal.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import com.jehutyx.apps.xpidermetal.ui.components.LocalUserProfile
import com.jehutyx.apps.xpidermetal.ui.components.ProfilePicture
import com.jehutyx.apps.xpidermetal.ui.settings.GroupLabel
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Opens the side menu, from the screens of the bar at the bottom. */
val LocalOpenMenu = staticCompositionLocalOf<() -> Unit> { {} }

/** With the photo of the user, or the logo if there is none. */
@Composable
fun MenuButton() {
    val open = LocalOpenMenu.current
    val label = stringResource(R.string.menu_open)
    IconButton(onClick = open, modifier = Modifier.semantics { contentDescription = label }) { ProfilePicture(36.dp) }
}

class MenuGroup(@StringRes val title: Int, val modules: List<MenuModule>)

class MenuModule(
    val icon: ImageVector,
    @StringRes val title: Int,
    /** Whether it stays in the short menu of the simple mode. What is not there is still in its screen or in Settings. */
    val isSimple: Boolean = false,
    val onOpen: () -> Unit
)

/** The screens with the menu at their side. They open it with [MenuButton]. */
@Composable
internal fun WithMenu(groups: List<MenuGroup>, onOpenProfile: () -> Unit, content: @Composable () -> Unit) {
    // A new one for each width. The place of a closed menu in the floating window is almost that of an open one in the whole
    // screen, so the same one would be open when the user comes back
    val drawer = remember(LocalConfiguration.current.screenWidthDp) { DrawerState(DrawerValue.Closed) }
    val scope = rememberCoroutineScope()
    val open: () -> Unit = remember(drawer) { { scope.launch { drawer.open() } } }
    CompositionLocalProvider(LocalOpenMenu provides open) {
        ModalNavigationDrawer(
            drawerState = drawer,
            // Closed, the side of the screen belongs to the gesture to go back, and the rows of Home also move sideways
            gesturesEnabled = drawer.isOpen,
            drawerContent = {
                AppMenu(groups, onOpenProfile) { onOpen ->
                    scope.launch { drawer.close() }
                    onOpen()
                }
            }
        ) {
            content()
            // Only there while it is open: the last one to come goes first, before the one that leaves the screen
            if (drawer.targetValue == DrawerValue.Open) BackHandler { scope.launch { drawer.close() } }
        }
    }
}

/** Who uses the app. It opens their information. */
@Composable
private fun MenuHeader(onClick: () -> Unit) {
    val profile = LocalUserProfile.current
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(LocalConfiguration.current.locales[0])
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfilePicture(64.dp)
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(
                text = profile.name.ifEmpty { stringResource(R.string.app_name) },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            profile.birthday?.let { day ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Cake,
                        contentDescription = stringResource(R.string.birthday_label),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 6.dp).size(16.dp)
                    )
                    Text(day.format(format), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Everything that the app can do, apart from what is always in the bar at the bottom. */
@Composable
private fun AppMenu(groups: List<MenuGroup>, onOpenProfile: () -> Unit, onOpen: (() -> Unit) -> Unit) {
    val isAdvanced = LocalAppMode.current.isAdvanced
    ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp)) {
            MenuHeader { onOpen(onOpenProfile) }
            if (!isAdvanced) HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            groups.forEach { group ->
                val shown = group.modules.filter { isAdvanced || it.isSimple }
                // So few need no titles
                if (isAdvanced) GroupLabel(stringResource(group.title), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp))
                shown.forEach { module ->
                    NavigationDrawerItem(
                        icon = { Icon(module.icon, contentDescription = null) },
                        label = { Text(stringResource(module.title), style = MaterialTheme.typography.bodyLarge) },
                        selected = false,
                        onClick = { onOpen(module.onOpen) },
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent)
                    )
                }
            }
        }
    }
}
