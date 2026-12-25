package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.jehutyx.apps.xpidermetal.core.model.AppMode

/** The mode that the user chose, for what only the advanced one shows. */
val LocalAppMode = staticCompositionLocalOf { AppMode.ADVANCED }
