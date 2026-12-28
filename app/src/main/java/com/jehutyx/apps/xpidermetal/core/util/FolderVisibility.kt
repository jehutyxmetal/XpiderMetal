package com.jehutyx.apps.xpidermetal.core.util

/**
 * Rules for the folders the user took out of the library. Each entry is the exact folder of some
 * tracks, as in `Track.folderPath`; the files themselves are never touched.
 */
object FolderVisibility {
    /** An empty [root] is the whole storage. */
    fun isInside(path: String, root: String): Boolean =
        root.isEmpty() || path.equals(root, ignoreCase = true) || path.startsWith("$root/", ignoreCase = true)

    /** [newMusic] is the folder of what is still to be organized, with all that it has inside. */
    fun isHidden(path: String, removed: Set<String>, newMusic: String?): Boolean =
        path in removed || newMusic != null && isInside(path, newMusic)

    /** What stays removed after the user adds [root], which brings back everything inside it. */
    fun afterAdding(root: String, removed: Set<String>): Set<String> =
        removed.filterNotTo(mutableSetOf()) { isInside(it, root) }
}
