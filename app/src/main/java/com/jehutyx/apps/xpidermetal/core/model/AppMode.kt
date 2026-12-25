package com.jehutyx.apps.xpidermetal.core.model

/** How much of the app is in sight. Nothing is lost by changing it: what is hidden keeps its settings. */
enum class AppMode {
    /** What any music player has. */
    SIMPLE,

    /** Everything. */
    ADVANCED;

    val isAdvanced: Boolean get() = this == ADVANCED
}
