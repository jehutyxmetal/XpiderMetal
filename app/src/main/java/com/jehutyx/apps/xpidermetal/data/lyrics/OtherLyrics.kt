package com.jehutyx.apps.xpidermetal.data.lyrics

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** For which songs there were more lyrics than the ones that were saved, until the user has seen them. */
@Singleton
class OtherLyrics @Inject constructor(@ApplicationContext context: Context) {
    private val saved = context.getSharedPreferences("other_lyrics", Context.MODE_PRIVATE)
    private val _counts = MutableStateFlow(
        saved.all.mapNotNull { (id, count) -> id.toLongOrNull()?.let { it to (count as? Int ?: return@mapNotNull null) } }.toMap()
    )

    /** How many others each song has. Those without any are not here. */
    val counts: StateFlow<Map<Long, Int>> = _counts.asStateFlow()

    @Synchronized
    fun set(trackId: Long, count: Int) {
        if ((_counts.value[trackId] ?: 0) == count.coerceAtLeast(0)) return
        _counts.value = if (count > 0) _counts.value + (trackId to count) else _counts.value - trackId
        saved.edit { if (count > 0) putInt(trackId.toString(), count) else remove(trackId.toString()) }
    }
}
