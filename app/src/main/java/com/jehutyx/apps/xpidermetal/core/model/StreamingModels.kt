package com.jehutyx.apps.xpidermetal.core.model

enum class LibrarySource { ALL, LOCAL, JELLYFIN }

/** What to ask the server for away from home. At home it is always the original file. */
enum class StreamQuality(val maxKbps: Int?) {
    ASK(null),
    ORIGINAL(null),
    HIGH(320),
    MEDIUM(192),
    LOW(128)
}
