package com.jehutyx.apps.xpidermetal.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.CompositeMediaSource
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.jehutyx.apps.xpidermetal.core.model.StreamQuality
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Decides whether a song of the server plays as it is or converted to use less data. */
@Singleton
class JellyfinStreaming @Inject constructor(
    private val repository: JellyfinRepository,
    private val settingsRepository: AppSettingsRepository
) {
    @Volatile private var awayQuality = StreamQuality.ASK
    @Volatile private var canConvert = true

    /** The answer of the user, until the app is closed. */
    @Volatile private var chosen: StreamQuality? = null

    /** Songs whose original file this phone could not play. */
    private val needConversion: MutableSet<String> = ConcurrentHashMap.newKeySet()

    init {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch { settingsRepository.awayQuality.collect { awayQuality = it } }
        scope.launch { repository.account.collect { canConvert = it?.permissions?.canConvert != false } }
    }

    /** Finds the server, so that a problem is known before starting. */
    suspend fun connect() {
        repository.session()
    }

    suspend fun mustAsk(tracks: List<Track>): Boolean =
        tracks.any { it.isStreamed } && canConvert && chosen == null && repository.isAway() &&
            settingsRepository.awayQuality.first() == StreamQuality.ASK

    suspend fun choose(quality: StreamQuality, remember: Boolean) {
        chosen = quality
        if (remember) settingsRepository.setAwayQuality(quality)
    }

    /** True if it makes sense to try again [uri], now converted. */
    fun convertFromNowOn(uri: String?): Boolean {
        val song = uri?.let(JellyfinMedia::parseSong) ?: return false
        return canConvert && needConversion.add(song.itemId)
    }

    internal data class Source(val uri: String, val isConverted: Boolean)

    internal fun sourceOf(uri: String): Source {
        val song = JellyfinMedia.parseSong(uri) ?: return Source(uri, isConverted = false)
        val maxKbps = maxKbps(song, canConvert, song.itemId in needConversion, limitNow())
            ?: return Source(uri, isConverted = false)
        return Source(
            JellyfinMedia.convertedUri(song.itemId, maxKbps, UUID.randomUUID().toString().replace("-", "")),
            isConverted = true
        )
    }

    private fun limitNow(): Int? {
        if (!repository.isAway()) return null
        val quality = awayQuality.takeIf { it != StreamQuality.ASK } ?: chosen
        // Not asked yet, for example from the car: neither the best nor the most expensive
        return if (quality == null) StreamQuality.MEDIUM.maxKbps else quality.maxKbps
    }

    companion object {
        /** Null to play the original file. */
        internal fun maxKbps(song: JellyfinMedia.Song, canConvert: Boolean, mustConvert: Boolean, limit: Int?): Int? = when {
            !canConvert -> null
            mustConvert || !song.isPlayable -> limit ?: StreamQuality.HIGH.maxKbps
            // Converting what is already small would only make it worse
            limit == null || song.bitrateKbps in 1..limit -> null
            else -> limit
        }
    }
}

/** Leaves each song of the server undecided until it is about to play: by then the network can be another. */
@OptIn(UnstableApi::class)
internal class JellyfinMediaSourceFactory(
    private val files: MediaSource.Factory,
    private val streaming: JellyfinStreaming
) : MediaSource.Factory {

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri?.toString()
        return if (JellyfinMedia.isRemote(uri)) LateMediaSource(mediaItem, uri!!) else files.createMediaSource(mediaItem)
    }

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = apply {
        files.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = apply {
        files.setLoadErrorHandlingPolicy(policy)
    }

    override fun getSupportedTypes(): IntArray = files.supportedTypes

    private inner class LateMediaSource(
        private val item: MediaItem,
        private val uri: String
    ) : CompositeMediaSource<Int>() {

        private var source: MediaSource? = null

        override fun getMediaItem(): MediaItem = item

        override fun prepareSourceInternal(mediaTransferListener: TransferListener?) {
            super.prepareSourceInternal(mediaTransferListener)
            val chosen = streaming.sourceOf(uri)
            val child = files.createMediaSource(
                item.buildUpon()
                    .setUri(Uri.parse(chosen.uri))
                    .setMimeType(if (chosen.isConverted) MimeTypes.APPLICATION_M3U8 else null)
                    .build()
            )
            source = child
            prepareChildSource(0, child)
        }

        override fun onChildSourceInfoRefreshed(childSourceId: Int, mediaSource: MediaSource, newTimeline: Timeline) =
            refreshSourceInfo(newTimeline)

        override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
            source!!.createPeriod(id, allocator, startPositionUs)

        override fun releasePeriod(mediaPeriod: MediaPeriod) = source!!.releasePeriod(mediaPeriod)
    }
}
