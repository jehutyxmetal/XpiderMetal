package com.jehutyx.apps.xpidermetal.data.tags

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Android gives the cover of an album the same address when its image changes, and whoever shows it already doesn't look
 * again. So the address tells how many times it has changed. Only until the app ends, like the images kept in memory.
 */
object CoverVersions {
    private const val OF_ANDROID = "content://media/"

    private val _versions = MutableStateFlow<Map<Long, Int>>(emptyMap())

    /** By the id of the album. */
    val versions: StateFlow<Map<Long, Int>> = _versions.asStateFlow()

    fun changed(albumIds: Collection<Long>) = _versions.update { all -> all + albumIds.toSet().associateWith { (all[it] ?: 0) + 1 } }

    /** [address] as it is until its image changes. Android ignores what is after the question mark. */
    fun addressOf(address: String?, albumId: Long): String? {
        val version = _versions.value[albumId] ?: return address
        return if (address?.startsWith(OF_ANDROID) == true) "$address?v=$version" else address
    }
}
