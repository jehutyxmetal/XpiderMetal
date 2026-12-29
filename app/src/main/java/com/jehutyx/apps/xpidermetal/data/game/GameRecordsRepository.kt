package com.jehutyx.apps.xpidermetal.data.game

import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameResult
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.GameRecordDao
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class SongRecord(val track: Track, val level: GameLevel, val instrument: GameInstrument, val best: GameRecordEntity)

/** @property coverUri null if the album is not in the library anymore */
data class CoverRecord(val best: PuzzleRecordEntity, val coverUri: String?)

/** The best of the games. */
@Singleton
class GameRecordsRepository @Inject constructor(private val dao: GameRecordDao, libraryRepository: LibraryRepository) {

    /** Of the songs that are still here, the last one that was played first. */
    val songs: Flow<List<SongRecord>> = combine(dao.observeGames(), libraryRepository.knownTracks) { rows, tracks ->
        val byId = tracks.associateBy { it.id }
        rows.mapNotNull { row ->
            val played = GameInstrument.ofRecord(row.level)
            byId[row.trackId]?.let { track -> played?.let { (level, instrument) -> SongRecord(track, level, instrument, row) } }
        }
    }.flowOn(Dispatchers.Default)

    val covers: Flow<List<CoverRecord>> = combine(dao.observePuzzles(), libraryRepository.albums) { rows, albums ->
        val byId = albums.associateBy { it.id }
        rows.map { CoverRecord(it, byId[it.albumId]?.albumArtUri) }
    }.flowOn(Dispatchers.Default)

    fun ofSong(trackId: Long, instrument: GameInstrument): Flow<Map<GameLevel, GameRecordEntity>> = dao.observeGames().map { rows ->
        rows.filter { it.trackId == trackId }
            .mapNotNull { row -> GameInstrument.ofRecord(row.level)?.takeIf { it.second == instrument }?.let { it.first to row } }.toMap()
    }.distinctUntilChanged()

    /** By the size of the puzzle. */
    fun ofAlbum(albumId: Long): Flow<Map<Int, PuzzleRecordEntity>> = dao.observePuzzles()
        .map { rows -> rows.filter { it.albumId == albumId }.associateBy { it.size } }.distinctUntilChanged()

    /** Returns whether it is the highest score of the song in this level with this instrument. */
    suspend fun save(track: Track, level: GameLevel, instrument: GameInstrument, result: GameResult): Boolean {
        // Nothing was touched
        if (result.score == 0L) return false
        val record = GameRecordEntity(track.id, instrument.recordOf(level), result.score, result.accuracy, result.bestCombo, System.currentTimeMillis())
        val before = dao.saveGame(record)
        return before == null || result.score > before.score
    }

    /** Returns what was the best until now. */
    suspend fun save(album: Album, size: Int, timeMs: Long, moves: Int): PuzzleRecordEntity? =
        dao.savePuzzle(PuzzleRecordEntity(album.id, size, album.name, album.artist, timeMs, moves, System.currentTimeMillis()))
}
