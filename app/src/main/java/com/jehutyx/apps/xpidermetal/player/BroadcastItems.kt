package com.jehutyx.apps.xpidermetal.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.data.broadcast.countryText
import com.jehutyx.apps.xpidermetal.data.db.EpisodeRow
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import javax.inject.Inject
import javax.inject.Singleton

/** The name of a station or an episode in the player. They are never taken for songs, which begin with `track:`. */
object BroadcastId {
    private const val STATION = "station:"
    private const val EPISODE = "episode:"

    fun ofStation(id: String) = STATION + id
    fun ofEpisode(id: String) = EPISODE + id

    fun stationId(mediaId: String?): String? = mediaId?.takeIf { it.startsWith(STATION) }?.removePrefix(STATION)
    fun episodeId(mediaId: String?): String? = mediaId?.takeIf { it.startsWith(EPISODE) }?.removePrefix(EPISODE)
    fun isBroadcast(mediaId: String?): Boolean = stationId(mediaId) != null || episodeId(mediaId) != null
}

val MediaItem?.isStation: Boolean get() = BroadcastId.stationId(this?.mediaId) != null
val MediaItem?.isEpisode: Boolean get() = BroadcastId.episodeId(this?.mediaId) != null
val MediaItem?.isBroadcast: Boolean get() = BroadcastId.isBroadcast(this?.mediaId)

/** What the player needs to play them. */
@Singleton
class BroadcastItems @Inject constructor(private val repository: BroadcastRepository) {

    /** Null if it is not known anymore. */
    suspend fun find(mediaId: String): MediaItem? {
        BroadcastId.stationId(mediaId)?.let { id -> return repository.station(id)?.let(::of) }
        BroadcastId.episodeId(mediaId)?.let { id -> return repository.episode(id)?.let(::of) }
        return null
    }

    fun of(station: RadioStationEntity): MediaItem = MediaItem.Builder()
        .setMediaId(BroadcastId.ofStation(station.id))
        .setUri(station.streamUrl)
        .setMimeType(if (station.isHls) MimeTypes.APPLICATION_M3U8 else null)
        .setMediaMetadata(
            metadata(station.name, station.countryText.ifEmpty { station.tags }, station.coverUrl)
                .setStation(station.name).setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).build()
        )
        .build()

    fun of(row: EpisodeRow): MediaItem = MediaItem.Builder()
        .setMediaId(BroadcastId.ofEpisode(row.episode.id))
        .setUri(repository.fileOf(row.episode)?.let(Uri::fromFile) ?: Uri.parse(row.episode.audioUrl))
        .setMediaMetadata(
            metadata(row.episode.title, row.podcastTitle, row.coverUrl).setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE).build()
        )
        .build()

    private fun metadata(title: String, artist: String, coverUrl: String?) = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setArtworkUri(CarCovers.uriOf(coverUrl))
        .setIsBrowsable(false)
        .setIsPlayable(true)
}

/** The radio and the podcasts go through [broadcasts], which follows redirections, and the music through [songs]. */
@OptIn(UnstableApi::class)
internal class BroadcastSourceFactory(private val broadcasts: MediaSource.Factory, private val songs: MediaSource.Factory) : MediaSource.Factory {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource =
        (if (mediaItem.isBroadcast) broadcasts else songs).createMediaSource(mediaItem)

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = apply {
        broadcasts.setDrmSessionManagerProvider(provider)
        songs.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = apply {
        broadcasts.setLoadErrorHandlingPolicy(policy)
        songs.setLoadErrorHandlingPolicy(policy)
    }

    override fun getSupportedTypes(): IntArray = songs.supportedTypes
}
