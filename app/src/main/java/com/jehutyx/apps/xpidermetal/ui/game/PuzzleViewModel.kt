package com.jehutyx.apps.xpidermetal.ui.game

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.jehutyx.apps.xpidermetal.core.game.PuzzleSolver
import com.jehutyx.apps.xpidermetal.core.game.SavedPuzzle
import com.jehutyx.apps.xpidermetal.core.game.SlidingPuzzle
import com.jehutyx.apps.xpidermetal.core.model.Album
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.data.db.PuzzleRecordEntity
import com.jehutyx.apps.xpidermetal.data.game.GameRecordsRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface PuzzlePhase {
    data object Loading : PuzzlePhase

    /** No album has a cover that can be read. */
    data object NoCovers : PuzzlePhase

    /** The chosen album has none. */
    data object NoCover : PuzzlePhase
    data object Choosing : PuzzlePhase
    data object Playing : PuzzlePhase
    data object Paused : PuzzlePhase

    /** @property before the best until now, or null if it was never solved or is not known yet */
    data class Solved(val before: PuzzleRecordEntity? = null, val isHelped: Boolean = false) : PuzzlePhase
}

@HiltViewModel
class PuzzleViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val records: GameRecordsRepository,
    private val playerController: PlayerController
) : ViewModel() {

    var phase by mutableStateOf<PuzzlePhase>(PuzzlePhase.Loading)
        private set
    var album by mutableStateOf<Album?>(null)
        private set

    /** Square. */
    var cover by mutableStateOf<ImageBitmap?>(null)
        private set
    var puzzle by mutableStateOf<SlidingPuzzle?>(null)
        private set
    var timeMs by mutableLongStateOf(0L)
        private set

    /** The one that was left before its end, if it is of this album. */
    var saved by mutableStateOf<SavedPuzzle?>(null)
        private set

    /** Whether the app is moving the pieces. */
    var isSolving by mutableStateOf(false)
        private set

    /** Null until the library is read. */
    val albums: StateFlow<List<Album>?> = libraryRepository.albums
        .map { all -> all.filter { it.albumArtUri != null } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val showsNumbers: StateFlow<Boolean> =
        settingsRepository.puzzleNumbers.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val best: StateFlow<Map<Int, PuzzleRecordEntity>> = snapshotFlow { album?.id }
        .flatMapLatest { id -> if (id == null) flowOf(emptyMap()) else records.ofAlbum(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private var loadJob: Job? = null
    private var solveJob: Job? = null

    /** The app moved some piece, so it is not a record. */
    private var isHelped = false
    private var tickedAtMs = 0L

    /** Whether the one that is played is the one that was left, and not another that began after it. */
    private var isSavedOne = false

    init {
        loadJob = viewModelScope.launch {
            val all = albums.filterNotNull().first()
            val left = settingsRepository.savedPuzzle.first()
            val itsAlbum = all.find { it.id == left?.albumId }
            if (itsAlbum == null || !show(itsAlbum)) showAny()
        }
    }

    fun pick(chosen: Album) = load { if (!show(chosen)) phase = PuzzlePhase.NoCover }

    fun pickAny() = load { showAny() }

    private fun load(choose: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { choose() }
    }

    /** Many albums say that they have a cover and don't. */
    private suspend fun showAny() {
        val others = albums.filterNotNull().first().filter { it.id != album?.id }.shuffled()
        if (others.take(MAX_TRIES).any { show(it) }) return
        phase = if (cover != null) PuzzlePhase.Choosing else PuzzlePhase.NoCovers
    }

    /** Returns whether it has a cover. */
    private suspend fun show(chosen: Album): Boolean {
        phase = PuzzlePhase.Loading
        val picture = squareCover(chosen.albumArtUri)
        album = chosen
        cover = picture
        puzzle = null
        saved = settingsRepository.savedPuzzle.first()?.takeIf { it.albumId == chosen.id }
        if (picture != null) phase = PuzzlePhase.Choosing
        return picture != null
    }

    private suspend fun squareCover(uri: String?): ImageBitmap? = withContext(Dispatchers.Default) {
        val request = ImageRequest.Builder(context).data(uri).size(COVER_SIZE).allowHardware(false).build()
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap() ?: return@withContext null
        val side = minOf(bitmap.width, bitmap.height)
        Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side).asImageBitmap()
    }

    fun start(size: Int) {
        isSavedOne = false
        isHelped = false
        play(SlidingPuzzle.shuffled(size), fromMs = 0L)
    }

    fun restart() {
        puzzle?.let { start(it.size) }
    }

    fun goOn() {
        val left = saved ?: return
        isSavedOne = true
        isHelped = left.isHelped
        play(left.puzzle, left.timeMs)
    }

    private fun play(from: SlidingPuzzle, fromMs: Long) {
        puzzle = from
        timeMs = fromMs
        resume()
    }

    fun resume() {
        tickedAtMs = SystemClock.elapsedRealtime()
        phase = PuzzlePhase.Playing
    }

    fun tick() {
        if (phase != PuzzlePhase.Playing) return
        val now = SystemClock.elapsedRealtime()
        timeMs += now - tickedAtMs
        tickedAtMs = now
    }

    fun pause() {
        if (phase != PuzzlePhase.Playing) return
        solveJob?.cancel()
        isSolving = false
        tick()
        phase = PuzzlePhase.Paused
        val chosen = album ?: return
        val left = SavedPuzzle(chosen.id, timeMs, puzzle ?: return, isHelped)
        saved = left
        isSavedOne = true
        viewModelScope.launch { settingsRepository.setSavedPuzzle(left) }
    }

    fun chooseAgain() {
        puzzle = null
        phase = PuzzlePhase.Choosing
    }

    /** Returns whether something moved. */
    fun move(place: Int): Boolean = !isSolving && change { it.move(place) }

    fun undo(): Boolean = !isSolving && change(SlidingPuzzle::undo)

    /** Moves the pieces until the end, or until it is paused. */
    fun solve() {
        val from = puzzle ?: return
        if (phase != PuzzlePhase.Playing || isSolving) return
        isSolving = true
        val isFirstTime = !isHelped
        isHelped = true
        solveJob = viewModelScope.launch {
            if (isFirstTime) launch(NonCancellable) { settingsRepository.countPuzzleAutoSolve() }
            val steps = withContext(Dispatchers.Default) { PuzzleSolver.solve(from) }
            val stepMs = (SOLVE_MS / steps.size.coerceAtLeast(1)).coerceIn(MIN_STEP_MS, MAX_STEP_MS)
            val startedMs = SystemClock.elapsedRealtime()
            var done = 0
            while (done < steps.size) {
                delay(stepMs)
                // A phone that draws slowly makes several of them at once
                val due = ((SystemClock.elapsedRealtime() - startedMs) / stepMs).toInt().coerceIn(done + 1, steps.size)
                while (done < due) {
                    val place = steps[done++]
                    change { it.move(place) }
                }
            }
        }
    }

    private fun change(how: (SlidingPuzzle) -> SlidingPuzzle): Boolean {
        val now = puzzle ?: return false
        if (phase != PuzzlePhase.Playing) return false
        val next = how(now)
        if (next === now) return false
        puzzle = next
        if (next.isSolved) finish(next)
        return true
    }

    private fun finish(solved: SlidingPuzzle) {
        tick()
        isSolving = false
        val helped = isHelped
        phase = PuzzlePhase.Solved(isHelped = helped)
        val wasSaved = isSavedOne
        if (wasSaved) saved = null
        val chosen = album ?: return
        viewModelScope.launch {
            if (wasSaved) settingsRepository.setSavedPuzzle(null)
            if (helped) return@launch
            val before = records.save(chosen, solved.size, timeMs, solved.moves)
            if (phase is PuzzlePhase.Solved) phase = PuzzlePhase.Solved(before)
        }
    }

    fun setNumbers(isOn: Boolean) {
        viewModelScope.launch { settingsRepository.setPuzzleNumbers(isOn) }
    }

    fun playAlbum() {
        val chosen = album ?: return
        viewModelScope.launch {
            playerController.playInOrder(
                libraryRepository.allTracks.first().filter { it.albumId == chosen.id }.sortedWith(UnifiedLibrary.byAlbumOrder)
            )
        }
    }

    private companion object {
        const val COVER_SIZE = 1024
        const val MAX_TRIES = 40

        /** What solving takes, if the steps are not too fast or too slow then. */
        const val SOLVE_MS = 12_000L
        const val MIN_STEP_MS = 60L
        const val MAX_STEP_MS = 220L
    }
}
