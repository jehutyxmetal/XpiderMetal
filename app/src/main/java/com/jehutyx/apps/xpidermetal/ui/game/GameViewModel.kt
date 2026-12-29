package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.game.GameClock
import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameOptions
import com.jehutyx.apps.xpidermetal.core.game.GamePart
import com.jehutyx.apps.xpidermetal.core.game.GameResult
import com.jehutyx.apps.xpidermetal.core.game.GameSession
import com.jehutyx.apps.xpidermetal.core.game.GameSolo
import com.jehutyx.apps.xpidermetal.core.game.NoteChart
import com.jehutyx.apps.xpidermetal.core.game.SongHits
import com.jehutyx.apps.xpidermetal.core.game.TapCalibration
import com.jehutyx.apps.xpidermetal.core.game.Touch
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.game.GameRecordsRepository
import com.jehutyx.apps.xpidermetal.data.game.SongHitsRepository
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.ClickPlayer
import com.jehutyx.apps.xpidermetal.player.GamePlayer
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.random.Random

sealed interface GamePhase {
    data object Choosing : GamePhase
    data object Loading : GamePhase

    /** The song has no sound that can be read, or no hits. */
    data object Unreadable : GamePhase

    /** It plays through the network: it has to be downloaded before. */
    data object OnlyInServer : GamePhase

    /** The instrument is not heard in the song, or not enough to play. */
    data object NoInstrument : GamePhase
    data object Countdown : GamePhase
    data object Playing : GamePhase
    data object Paused : GamePhase
    data object Calibrating : GamePhase
    data class Finished(val result: GameResult, val isRecord: Boolean = false) : GamePhase
}

/** What the numbers on the screen show. */
data class GameNumbers(
    val score: Long = 0L,
    val combo: Int = 0,
    val multiplier: Int = 1,
    val isFurious: Boolean = false,
    val canStartFury: Boolean = false,
    val isSolo: Boolean = false
)

/** @property delayMs null until it is measured, or if the touches did not follow the clicks */
data class Calibration(val taps: Int = 0, val isOver: Boolean = false, val delayMs: Int? = null)

/** The last thing that happened in a lane, for its flash. */
class LaneFlash(val touch: Touch, val atNs: Long)

/**
 * A note that falls to pieces.
 *
 * @property power how strong it is: 1 for a perfect one
 */
class NoteBurst(val lane: Int, val atNs: Long, val power: Float = PERFECT) {
    /** What makes each piece different from the others, from -1 to 1. The shards go first, then the sparks and the embers. */
    private val chances = FloatArray((SHARDS + SPARKS + EMBERS) * CHANCES) { Random.nextFloat() * 2f - 1f }

    fun chance(piece: Int, which: Int): Float = chances[piece * CHANCES + which]

    companion object {
        const val SHARDS = 30
        const val SPARKS = 20
        const val EMBERS = 14
        const val CHANCES = 6
        const val LASTS_NS = 950_000_000f

        const val GOOD = 0.65f
        const val PERFECT = 1f
        const val FURIOUS = 1.3f
    }
}

@HiltViewModel
class GameViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val gamePlayer: GamePlayer,
    private val clickPlayer: ClickPlayer,
    private val songHits: SongHitsRepository,
    private val records: GameRecordsRepository,
    libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val lyrics: LyricsRepository
) : ViewModel() {

    var track by mutableStateOf<Track?>(null)
        private set
    var phase by mutableStateOf<GamePhase>(GamePhase.Choosing)
        private set

    /** From 0 to 1, while the notes are found. */
    var progress by mutableFloatStateOf(0f)
        private set
    var level by mutableStateOf(GameLevel.NORMAL)
        private set
    var numbers by mutableStateOf(GameNumbers())
        private set

    var calibration by mutableStateOf(Calibration())
        private set

    /** Seconds until it begins. */
    var countdown by mutableStateOf(0)
        private set

    /** The time of the song that is heard now. It changes with each frame: read it only while drawing. */
    var timeMs by mutableFloatStateOf(0f)
        private set
    var session: GameSession? = null
        private set
    var flashes: Array<LaneFlash?> = emptyArray()
        private set

    /** The instrument that is played, which can be changed for the next time. */
    var instrument by mutableStateOf(GameInstrument.ALL)
        private set
    var solos: List<GameSolo> = emptyList()
        private set

    /** Only the ones that are still falling. */
    val bursts = ArrayDeque<NoteBurst>()

    val options: StateFlow<GameOptions> = settingsRepository.gameOptions.stateIn(viewModelScope, SharingStarted.Eagerly, GameOptions())

    private val isBluetooth = MutableStateFlow(gamePlayer.isBluetooth())
    @OptIn(ExperimentalCoroutinesApi::class)
    val delayMs: StateFlow<Int> = isBluetooth.flatMapLatest(settingsRepository::gameDelayMs)
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val usesBluetooth: StateFlow<Boolean> = isBluetooth

    @OptIn(ExperimentalCoroutinesApi::class)
    val best: StateFlow<Map<GameLevel, GameRecordEntity>> = combine(snapshotFlow { track?.id }, options) { id, options -> id to options.instrument }
        .distinctUntilChanged()
        .flatMapLatest { (id, instrument) -> if (id == null) flowOf(emptyMap()) else records.ofSong(id, instrument) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Only those of the phone: the file has to be there. */
    val songs: StateFlow<List<Track>> = libraryRepository.allTracks
        .map { tracks -> tracks.filter(songHits::canPlay).sortedBy { it.title.lowercase() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The last ones that were played, to play them again. */
    val recent: StateFlow<List<Track>> = combine(settingsRepository.gameRecent, libraryRepository.knownTracks, records.songs) { ids, tracks, played ->
        val byId = tracks.associateBy { it.id }
        (ids.mapNotNull(byId::get) + played.map { it.track }).distinctBy { it.id }.filter(songHits::canPlay).take(MAX_RECENT)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val clock = GameClock()
    private var taps = TapCalibration()

    /** What was on the screen before calibrating, and whether there was music. */
    private var beforeCalibrating: GamePhase = GamePhase.Choosing
    private var hadMusic = false
    private var hits = CompletableDeferred<SongHits?>()
    private var findJob: Job? = null
    private var startJob: Job? = null
    private var countdownEndsNs = 0L

    /** The first countdown brings the notes; after a pause they wait. */
    private var isResuming = false

    init {
        viewModelScope.launch {
            playerController.state.map { it.currentTrack }.distinctUntilChangedBy { it?.id to it?.contentUri }.collect(::onSong)
        }
    }

    /** Another song, for example from the headphones, ends the game. */
    private fun onSong(song: Track?) {
        startJob?.cancel()
        findJob?.cancel()
        clickPlayer.stop()
        gamePlayer.end()
        session = null
        track = song
        progress = 0f
        val found = CompletableDeferred<SongHits?>()
        hits = found
        if (song != null && !songHits.canPlay(song)) {
            phase = GamePhase.OnlyInServer
            return
        }
        phase = GamePhase.Choosing
        // While the level is chosen
        if (song != null) findJob = viewModelScope.launch { found.complete(songHits.hitsOf(song) { progress = it }) }
    }

    fun pick(song: Track) = playerController.prepare(song)

    fun start(chosen: GameLevel) {
        level = chosen
        phase = GamePhase.Loading
        startJob?.cancel()
        startJob = viewModelScope.launch {
            val song = track
            val played = settingsRepository.gameOptions.first().instrument
            val found = hits.await()
            val lines = if (played == GameInstrument.ALL || song == null) emptyList() else {
                lyrics.loadLyricsForTrack(song)?.takeIf { it.isSynced }?.lines.orEmpty()
            }
            val (notes, parts) = withContext(Dispatchers.Default) {
                val part = found?.let { GamePart.of(it, played, lines) }
                part?.let { NoteChart.of(it.hits, chosen) }.orEmpty() to part?.solos.orEmpty()
            }
            if (notes.size < if (played == GameInstrument.ALL) 1 else FEWEST_NOTES) {
                phase = if (found?.parts?.get(GameInstrument.ALL).isNullOrEmpty()) GamePhase.Unreadable else GamePhase.NoInstrument
                return@launch
            }
            song?.let { settingsRepository.addGameRecent(it.id) }
            instrument = played
            solos = parts
            bursts.clear()
            isBluetooth.value = gamePlayer.isBluetooth()
            session = GameSession(notes, chosen.lanes)
            flashes = arrayOfNulls(chosen.lanes)
            numbers = GameNumbers()
            gamePlayer.begin()
            isResuming = false
            beginCountdown()
        }
    }

    fun restart() = start(level)

    fun change(options: GameOptions) {
        viewModelScope.launch { settingsRepository.setGameOptions(options) }
    }

    fun chooseAgain() {
        session = null
        phase = GamePhase.Choosing
    }

    private fun beginCountdown() {
        countdownEndsNs = System.nanoTime() + COUNTDOWN_NS
        countdown = COUNTDOWN_SECONDS
        if (!isResuming) timeMs = -COUNTDOWN_NS / 1e6f - delayMs.value
        phase = GamePhase.Countdown
    }

    fun pause() {
        if (phase != GamePhase.Playing && phase != GamePhase.Countdown) return
        // Stopped before the song began: it begins again
        isResuming = isResuming || phase == GamePhase.Playing
        gamePlayer.pause()
        session?.let { game -> repeat(level.lanes) { game.release(it, timeMs) } }
        phase = GamePhase.Paused
    }

    fun resume() {
        if (phase != GamePhase.Paused) return
        isBluetooth.value = gamePlayer.isBluetooth()
        beginCountdown()
    }

    fun onFrame() {
        val now = System.nanoTime()
        when (phase) {
            GamePhase.Countdown -> onCountdown(now)
            GamePhase.Playing -> onPlaying(now)
            GamePhase.Calibrating -> onCalibrating(now)
            else -> Unit
        }
    }

    private fun onCountdown(now: Long) {
        val leftNs = countdownEndsNs - now
        if (leftNs > 0L) {
            countdown = ceil(leftNs / 1e9).toInt()
            if (!isResuming) timeMs = -leftNs / 1e6f - delayMs.value
            return
        }
        clock.start(gamePlayer.positionMs.toFloat(), now)
        gamePlayer.play()
        phase = GamePhase.Playing
    }

    private fun onPlaying(now: Long) {
        val game = session ?: return
        if (gamePlayer.hasFailed) {
            phase = GamePhase.Unreadable
            return
        }
        if (gamePlayer.isAtEnd) {
            game.advance(Float.MAX_VALUE)
            finish(game.result())
            return
        }
        // A call, or somebody paused it from the headphones
        if (!gamePlayer.isWanted) return pause()
        timeMs = clock.update(gamePlayer.positionMs.toFloat(), now) - delayMs.value
        val held = (0 until level.lanes).filter(game::isHeld)
        if (game.advance(timeMs) > 0) gamePlayer.dip()
        // Held until its end
        held.filterNot(game::isHeld).forEach { breakNote(it, isPerfect = true) }
        showNumbers(game)
    }

    private fun finish(result: GameResult) {
        val finished = GamePhase.Finished(result)
        phase = finished
        val song = track ?: return
        viewModelScope.launch { if (records.save(song, level, instrument, result) && phase == finished) phase = finished.copy(isRecord = true) }
    }

    /** @param atNs when the finger touched, a little before it is known */
    fun press(lane: Int, atNs: Long): Touch? {
        val game = session ?: return null
        if (phase != GamePhase.Playing) return null
        val touch = game.press(lane, clock.timeAt(atNs) - delayMs.value)
        flashes[lane] = LaneFlash(touch, System.nanoTime())
        if (touch == Touch.MISS) gamePlayer.dip() else breakNote(lane, isPerfect = touch == Touch.PERFECT)
        showNumbers(game)
        return touch
    }

    private fun breakNote(lane: Int, isPerfect: Boolean) {
        if (!options.value.breaksNotes) return
        val now = System.nanoTime()
        while (bursts.isNotEmpty() && now - bursts.first().atNs > NoteBurst.LASTS_NS) bursts.removeFirst()
        val power = if (!isPerfect) NoteBurst.GOOD else if (session?.isFurious == true) NoteBurst.FURIOUS else NoteBurst.PERFECT
        bursts += NoteBurst(lane, now, power)
    }

    fun release(lane: Int, atNs: Long) {
        if (phase == GamePhase.Playing) session?.release(lane, clock.timeAt(atNs) - delayMs.value)
    }

    fun startFury(): Boolean {
        val game = session ?: return false
        return (phase == GamePhase.Playing && game.startFury()).also { showNumbers(game) }
    }

    private fun showNumbers(game: GameSession) {
        numbers = GameNumbers(game.score, game.combo, game.multiplier, game.isFurious, game.canStartFury, isSolo = solos.any { timeMs in it })
    }

    fun changeDelay(byMs: Int) = setDelay(delayMs.value + byMs)

    private fun setDelay(delayMs: Int) {
        val delay = delayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
        viewModelScope.launch { settingsRepository.setGameDelayMs(isBluetooth.value, delay) }
    }

    /** Begins, or begins again. */
    fun calibrate() {
        if (phase != GamePhase.Calibrating) {
            beforeCalibrating = phase
            hadMusic = gamePlayer.isWanted
            gamePlayer.pause()
        }
        isBluetooth.value = gamePlayer.isBluetooth()
        taps = TapCalibration()
        calibration = Calibration()
        clickPlayer.start()
        clock.start(0f, System.nanoTime())
        phase = GamePhase.Calibrating
    }

    private fun onCalibrating(now: Long) {
        if (calibration.isOver) return
        timeMs = clock.update(clickPlayer.positionMs.toFloat(), now)
        // Too few touches, or something else took the sound
        if (clickPlayer.isOver) endClicks(delayMs = null)
    }

    fun tapClick(atNs: Long) {
        if (phase != GamePhase.Calibrating || calibration.isOver) return
        taps.tap(clock.timeAt(atNs))
        if (taps.isComplete) endClicks(taps.delayMs()) else calibration = Calibration(taps.count)
    }

    private fun endClicks(delayMs: Int?) {
        clickPlayer.stop()
        calibration = Calibration(taps.count, isOver = true, delayMs = delayMs)
    }

    fun saveCalibration() {
        calibration.delayMs?.let(::setDelay)
        closeCalibration()
    }

    fun closeCalibration() {
        if (phase != GamePhase.Calibrating) return
        clickPlayer.stop()
        phase = beforeCalibrating
        if (hadMusic) gamePlayer.play()
    }

    override fun onCleared() {
        closeCalibration()
        gamePlayer.end()
    }

    private companion object {
        const val MAX_RECENT = 10

        /** With fewer it is not worth playing. */
        const val FEWEST_NOTES = 12
        const val COUNTDOWN_SECONDS = 3
        const val COUNTDOWN_NS = COUNTDOWN_SECONDS * 1_000_000_000L
        const val MIN_DELAY_MS = -200
        const val MAX_DELAY_MS = 600
    }
}
