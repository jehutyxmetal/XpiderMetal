package com.jehutyx.apps.xpidermetal.core.util

/** What was chosen the last time in New Music Organizer to give names, and to read them. */
data class NewMusicNaming(
    /** Shared with the names of the songs of the library. */
    val filePattern: String = FileNamePattern.EXAMPLES.first(),
    val folderPattern: String = FolderPattern.EXAMPLES.first(),
    /** How the names are written, to take the tags from them. Null if the app finds it out. */
    val readPattern: String? = null,
    val replacesTags: Boolean = false
)
