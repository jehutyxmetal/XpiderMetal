package com.jehutyx.apps.xpidermetal.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A folder inside of an authorized one. [path] is like those of the library, from the beginning of its storage. */
@Serializable
data class FolderPlace(val treeUri: String, val treePath: String, val path: String) {
    val name: String get() = path.substringAfterLast('/')

    val isOnCard: Boolean
        get() = !(treeUri.startsWith("file:///storage/emulated/") || "primary%3A" in treeUri || "primary:" in treeUri)

    fun child(name: String) = copy(path = if (path.isEmpty()) name else "$path/$name")

    /** Null for the authorized one. */
    val parent: FolderPlace?
        get() = if (path.equals(treePath, ignoreCase = true)) null else copy(path = path.substringBeforeLast('/', ""))

    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        fun decode(text: String?): FolderPlace? = text?.let { runCatching { Json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}
