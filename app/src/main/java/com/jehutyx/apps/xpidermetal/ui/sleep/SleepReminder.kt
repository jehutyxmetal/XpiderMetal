package com.jehutyx.apps.xpidermetal.ui.sleep

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.player.SleepNotification
import com.jehutyx.apps.xpidermetal.player.SleepTimerManager
import com.jehutyx.apps.xpidermetal.ui.components.sleepTimerLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
class SleepReminderViewModel @Inject constructor(
    val manager: SleepTimerManager,
    val notification: SleepNotification
) : ViewModel()

/**
 * Comes down over the toolbar for a few seconds when the user is back in the app and the sleep timer still runs.
 * @param isAllowed false where the timer is already on the screen
 */
@Composable
internal fun SleepReminder(manager: SleepTimerManager, isAllowed: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val timer by manager.state.collectAsStateWithLifecycle()
    var isShown by remember { mutableStateOf(false) }
    var returns by remember { mutableIntStateOf(0) }
    var leftAtMs by remember { mutableLongStateOf(Long.MIN_VALUE) }
    LifecycleStartEffect(manager) {
        // Not after a look at a permission or at another app that takes a moment
        val wasAway = leftAtMs == Long.MIN_VALUE || SystemClock.elapsedRealtime() - leftAtMs > SHORT_ABSENCE_MS
        if (wasAway && manager.state.value.isActive) returns++
        onStopOrDispose { leftAtMs = SystemClock.elapsedRealtime() }
    }
    LaunchedEffect(returns) {
        if (returns == 0) return@LaunchedEffect
        // Once the screen is in its place, so that it is seen to come in
        delay(SETTLE_MS)
        isShown = true
        delay(SHOWN_MS)
        isShown = false
    }
    AnimatedVisibility(
        visible = isShown && isAllowed && timer.isActive,
        enter = slideInVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) { -2 * it } + fadeIn(),
        exit = slideOutVertically { -2 * it } + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            onClick = {
                isShown = false
                onOpen()
            },
            shape = CircleShape,
            color = NightColors.skyTop,
            contentColor = NightColors.text,
            border = BorderStroke(1.dp, NightColors.moon),
            shadowElevation = 6.dp,
            modifier = Modifier.heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Row(modifier = Modifier.padding(start = 12.dp, end = 20.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SleepingMoon()
                Column(modifier = Modifier.padding(start = 8.dp)) {
                    Text(stringResource(R.string.sleep_notice_title), style = MaterialTheme.typography.labelLarge)
                    // It is empty for an instant when the timer ends
                    Text(
                        text = sleepTimerLabel(timer).orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = NightColors.moon
                    )
                }
            }
        }
    }
}

/** It rocks, and the letters of its sleep go up. */
@Composable
private fun SleepingMoon() {
    val transition = rememberInfiniteTransition(label = "sleeping")
    val swing by transition.animateFloat(-14f, 14f, infiniteRepeatable(tween(1_100), RepeatMode.Reverse), label = "swing")
    val breath by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2_200, easing = LinearEasing)), label = "breath")
    Box(modifier = Modifier.size(40.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Icon(
            Icons.Outlined.Bedtime,
            contentDescription = null,
            tint = NightColors.moon,
            modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = swing }
        )
        repeat(2) { index ->
            Text(
                text = "z",
                style = MaterialTheme.typography.labelSmall,
                color = NightColors.text,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-4).dp, y = 8.dp)
                    .graphicsLayer {
                        val at = (breath + index * 0.5f) % 1f
                        translationY = -14.dp.toPx() * at
                        translationX = 6.dp.toPx() * at
                        alpha = 1f - at
                    }
            )
        }
    }
}

private const val SHORT_ABSENCE_MS = 5_000L
private const val SETTLE_MS = 600L
private const val SHOWN_MS = 8_000L
