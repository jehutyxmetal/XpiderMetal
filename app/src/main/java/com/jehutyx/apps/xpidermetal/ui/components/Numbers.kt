package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** With the thousands separated the way it is done in the user's region. */
@Composable
fun grouped(number: Int): String = String.format(LocalConfiguration.current.locales[0], "%,d", number)
