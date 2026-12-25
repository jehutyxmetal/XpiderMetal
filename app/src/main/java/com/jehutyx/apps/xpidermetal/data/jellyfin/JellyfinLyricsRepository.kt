package com.jehutyx.apps.xpidermetal.data.jellyfin

import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.JellyfinLyrics
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.scanner.EmbeddedTagIndexer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The lyrics of a song of this phone, next to what the server has for one of its copies. */
data class LyricsUpload(
    val itemId: String,
    val local: ParsedLyrics,
    /** Null if the server has none. */
    val remote: ParsedLyrics?
) {
    val isSame: Boolean get() = remote != null && JellyfinLyrics.areSame(local, remote)
}

/** The previous lyrics were removed from the server, and neither the new ones nor those could be put. */
class JellyfinLyricsLostException(cause: JellyfinException) : Exception(cause)

@Singleton
class JellyfinLyricsRepository @Inject constructor(
    private val jellyfinRepository: JellyfinRepository,
    private val catalogRepository: JellyfinCatalogRepository,
    private val client: JellyfinClient,
    private val lyricsRepository: LyricsRepository,
    private val tagIndexer: EmbeddedTagIndexer,
    private val trackDao: TrackDao
) {
    val canUpload: Flow<Boolean> = jellyfinRepository.account
        .map { it != null && it.isSignedIn && it.permissions.canManageLyrics }
        .distinctUntilChanged()

    /** What the server has for a song of its own, or for one of this phone that is also there. */
    suspend fun load(trackId: Long): ParsedLyrics? {
        for (itemId in itemIdsOf(trackId)) {
            jellyfinRepository.withSession { client.lyrics(it, itemId) }?.let { return it }
        }
        return null
    }

    /** One for each copy in the server. Null if the song has no lyrics on this phone. */
    suspend fun prepare(track: Track): List<LyricsUpload>? {
        // The file may already carry lyrics that the library has not read yet
        val indexed = tagIndexer.getIndexedTrack(track.id) ?: track
        if (!indexed.lyricsStatus.hasAnyLyrics) return null
        val local = lyricsRepository.loadLyricsForTrack(indexed)?.takeIf { lyrics -> lyrics.lines.any { it.text.isNotBlank() } }
            ?: return null
        return itemIdsOf(track.id).map { itemId ->
            LyricsUpload(itemId, local, jellyfinRepository.withSession { client.lyrics(it, itemId) })
        }
    }

    /**
     * Replaces what the server has now. Not interrupted halfway: between removing the previous lyrics and
     * sending the new ones the song has none. False if someone put lyrics there since it was prepared.
     */
    suspend fun upload(upload: LyricsUpload): Boolean = withContext(NonCancellable) {
        jellyfinRepository.withSession { session ->
            val content = JellyfinLyrics.toFile(upload.local)
            val previous = client.lyrics(session, upload.itemId)
            if (previous == null) {
                client.uploadLyrics(session, upload.itemId, content, if (upload.local.isSynced) "lrc" else "txt")
                return@withSession true
            }
            // Nobody was asked about these
            if (upload.remote == null) return@withSession false
            // Otherwise the server can keep both files, and go on showing the previous one
            client.deleteLyrics(session, upload.itemId)
            try {
                // The server takes them out of the song again if they are in its tags, always as .lrc
                val isLrc = upload.local.isSynced || client.lyrics(session, upload.itemId) != null
                client.uploadLyrics(session, upload.itemId, content, if (isLrc) "lrc" else "txt")
                true
            } catch (e: JellyfinException) {
                try {
                    client.uploadLyrics(
                        session, upload.itemId, JellyfinLyrics.toFile(previous), if (previous.isSynced) "lrc" else "txt"
                    )
                } catch (_: JellyfinException) {
                    throw JellyfinLyricsLostException(e)
                }
                throw e
            }
        }
    }

    /** For a song without lyrics. False if someone put them there meanwhile, or it is no longer there. */
    suspend fun uploadNew(trackId: Long, lyrics: ParsedLyrics): Boolean {
        val itemIds = itemIdsOf(trackId)
        return itemIds.isNotEmpty() && itemIds.map { upload(LyricsUpload(it, lyrics, remote = null)) }.all { it }
    }

    private suspend fun itemIdsOf(trackId: Long): List<String> {
        val remoteIds = if (trackId < 0) listOf(trackId) else catalogRepository.links.value.copies[trackId].orEmpty()
        if (remoteIds.isEmpty()) return emptyList()
        return trackDao.getTracksByIds(remoteIds).mapNotNull { JellyfinMedia.parseSong(it.contentUri)?.itemId }
    }
}
