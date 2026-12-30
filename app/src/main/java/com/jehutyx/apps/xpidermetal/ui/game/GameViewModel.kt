package com.jehutyx.apps.xpidermetal.ui.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.core.game.GameClock
import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameOptions
import com.jehutyx.apps.xpidermetal.core.game.GameResult
import com.jehutyx.apps.xpidermetal.core.game.GameSession
import com.jehutyx.apps.xpidermetal.core.game.GameSound
import com.jehutyx.apps.xpidermetal.core.game.NoteChart
import com.jehutyx.apps.xpidermetal.core.game.SongHits
import com.jehutyx.apps.xpidermetal.core.game.TapCalibration
import com.jehutyx.apps.xpidermetal.core.game.Touch
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.db.GameRecordEntity
import com.jehutyx.apps.xpidermetal.data.game.GameRecordsRepository
import com.jehutyx.apps.xpidermetal.data.game.SongHitsRepository
import com.jehutyx.apps.xpidermetal.data.game.SongRecord
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.ClickPlayer
import com.jehutyx.apps.xpidermetal.player.GamePlayer
import com.jehutyx.apps.xpidermetal.player.GameSoundPlayer
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

    data object Countdown : GamePhase
    data object Playing : GamePhase
    data object Paused : GamePhase
    data object Calibrating : GamePhase

    /** The song was left before its end. */
    data object Booed : GamePhase

    /** There is nothing to play in the part that was chosen. */
    data object EmptyPart : GamePhase
    data class Finished(val result: GameResult, val isRecord: Boolean = false, val isPart: Boolean = false) : GamePhase
}

/** @property record of the last time that it was played. Null if it was never finished */
data class RecentGame(val track: Track, val record: SongRecord?)

/** What the numbers on the screen show. */
data class GameNumbers(
    val score: Long = 0L,
    val combo: Int = 0,
    val multiplier: Int = 1,
    val isFurious: Boolean = false,
    val canStartFury: Boolean = false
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
    private val sounds: GameSoundPlayer,
    private val songHits: SongHitsRepository,
    private val records: GameRecordsRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    savedState: SavedStateHandle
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

    /** Only the ones that are still falling. */
    val bursts = ArrayDeque<NoteBurst>()

    val options: StateFlow<GameOptions> = settingsRepository.gameOptions.stateIn(viewModelScope, SharingStarted.Eagerly, GameOptions())

    private val isBluetooth = MutableStateFlow(gamePlayer.isBluetooth())
    @OptIn(ExperimentalCoroutinesApi::class)
    val delayMs: StateFlow<Int> = isBluetooth.flatMapLatest(settingsRepository::gameDelayMs)
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val usesBluetooth: StateFlow<Boolean> = isBluetooth

    @OptIn(ExperimentalCoroutinesApi::class)
    val best: StateFlow<Map<GameLevel, GameRecordEntity>> = snapshotFlow { track?.id }
        .flatMapLatest { id -> if (id == null) flowOf(emptyMap()) else records.ofSong(id, GameInstrument.ALL) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Only those of the phone: the file has to be there. */
    val songs: StateFlow<List<Track>> = libraryRepository.allTracks
        .map { tracks -> tracks.filter(songHits::canPlay).sortedBy { it.title.lowercase() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The songs that were played last, in the game or outside of it, to choose one at a glance. Null until they are read. */
    val recent: StateFlow<List<RecentGame>?> = combine(
        settingsRepository.gameRecent, libraryRepository.knownTracks, records.songs, libraryRepository.recentHistory
    ) { ids, tracks, played, heard ->
        val byId = tracks.associateBy { it.id }
        // The last one of each song comes first. Those of a single instrument are from before, and can't be compared
        val records = played.asReversed().filter { it.instrument == GameInstrument.ALL }.associateBy { it.track.id }
        (ids.mapNotNull(byId::get) + played.map { it.track } + heard).distinctBy { it.id }.filter(songHits::canPlay).take(MAX_RECENT)
            .map { RecentGame(it, records[it.id]) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The part of the song that is played, in milliseconds. Null for the whole song. */
    var part by mutableStateOf<ClosedFloatingPointRange<Float>?>(null)
        private set

    /** When the song was finished, for its party. */
    var finishedAtNs = 0L
        private set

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

    /** Where the song of this game begins and ends. */
    private var fromMs = 0
    private var toMs = WHOLE

    /** What the player takes to sound after it is told to play. It is told that much before. */
    private var leadMs = FIRST_LEAD_MS
    private var toldNs = 0L
    private var toldAtMs = 0L
    private var isLeadKnown = false

    /** The song that the game was opened with, if any. */
    private var openedWith: Long? = null
    private var booJob: Job? = null
    private var afterBoo: (() -> Unit)? = null

    init {
        viewModelScope.launch { sounds.prepare() }
        savedState.get<String>(TRACK)?.toLongOrNull()?.let { id ->
            openedWith = id
            viewModelScope.launch { libraryRepository.getTrackById(id)?.let { if (track == null) pick(it) } }
        }
    }

    fun pick(song: Track) {
        forget()
        track = song
        if (!songHits.canPlay(song)) {
            phase = GamePhase.OnlyInServer
            return
        }
        val found = hits
        // While the level is chosen
        findJob = viewModelScope.launch { found.complete(songHits.hitsOf(song) { if (found === hits) progress = it }) }
    }

    /** Goes back to the songs. */
    fun leaveSong() {
        forget()
        openedWith = null
    }

    private fun forget() {
        startJob?.cancel()
        findJob?.cancel()
        clickPlayer.stop()
        gamePlayer.release()
        sounds.stop()
        session = null
        track = null
        part = null
        progress = 0f
        hits = CompletableDeferred()
        phase = GamePhase.Choosing
    }

    /** Returns false if there is nothing before this, and the game has to be closed. */
    fun goBack(): Boolean {
        val song = track ?: return false
        if (song.id == openedWith) return false
        leaveSong()
        return true
    }

    fun choosePart(chosen: ClosedFloatingPointRange<Float>?) {
        part = chosen
    }

    fun start(chosen: GameLevel) {
        level = chosen
        phase = GamePhase.Loading
        startJob?.cancel()
        startJob = viewModelScope.launch {
            val song = track ?: return@launch
            val chosenPart = part
            val found = hits.await()
            val all = withContext(Dispatchers.Default) { NoteChart.of(found?.hits.orEmpty(), chosen) }
            if (all.isEmpty()) {
                phase = GamePhase.Unreadable
                return@launch
            }
            fromMs = chosenPart?.start?.toInt() ?: 0
            toMs = chosenPart?.endInclusive?.toInt() ?: WHOLE
            val notes = if (chosenPart == null) all else NoteChart.part(all, fromMs, toMs)
            if (notes.isEmpty()) {
                phase = GamePhase.EmptyPart
                return@launch
            }
            // The last one comes first there
            libraryRepository.addPlayedInGame(song.id, earlier = settingsRepository.gameRecent.first().asReversed())
            settingsRepository.addGameRecent(song.id)
            bursts.clear()
            isBluetooth.value = gamePlayer.isBluetooth()
            session = GameSession(notes, chosen.lanes)
            flashes = arrayOfNulls(chosen.lanes)
            numbers = GameNumbers()
            gamePlayer.begin(song.contentUri, fromMs.toLong())
            isResuming = false
            beginCountdown()
        }
    }

    fun restart() = start(level)

    fun change(options: GameOptions) {
        viewModelScope.launch { settingsRepository.setGameOptions(options) }
    }

    fun chooseAgain() {
        gamePlayer.release()
        session = null
        phase = GamePhase.Choosing
    }

    private fun beginCountdown() {
        countdownEndsNs = System.nanoTime() + COUNTDOWN_NS
        countdown = COUNTDOWN_SECONDS
        toldNs = 0L
        if (!isResuming) timeMs = fromMs - COUNTDOWN_NS / 1e6f - delayMs.value
        phase = GamePhase.Countdown
        sounds.play(GameSound.COUNT)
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
        // It may have been told to play just before
        if (!isResuming) gamePlayer.seekTo(fromMs.toLong())
        beginCountdown()
    }

    /** Leaves a song that is not finished, which the crowd doesn't like, and then does [action]. */
    fun quit(action: () -> Unit) {
        if (phase != GamePhase.Paused || !isResuming) return action()
        afterBoo = action
        phase = GamePhase.Booed
        sounds.play(GameSound.BOO)
        booJob = viewModelScope.launch {
            delay(BOO_MS)
            endBoo()
        }
    }

    fun endBoo() {
        val action = afterBoo ?: return
        afterBoo = null
        sounds.stop()
        action()
        booJob?.cancel()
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
        if (toldNs == 0L && leftNs <= leadMs * 1e6f) {
            toldAtMs = gamePlayer.positionMs
            toldNs = now
            isLeadKnown = false
            gamePlayer.play()
        }
        learnLead(now)
        if (leftNs > 0L) {
            val left = ceil(leftNs / 1e9).toInt()
            if (left != countdown) sounds.play(GameSound.COUNT)
            countdown = left
            if (!isResuming) timeMs = fromMs - leftNs / 1e6f - delayMs.value
            return
        }
        sounds.play(GameSound.GO)
        // The notes go on from where they are, although the song is a little late
        clock.start(toldAtMs.toFloat(), countdownEndsNs, isFree = true)
        phase = GamePhase.Playing
        onPlaying(now)
    }

    /** The first time that the song moves tells what it took to begin. */
    private fun learnLead(now: Long) {
        if (toldNs == 0L || isLeadKnown) return
        val gone = gamePlayer.positionMs - toldAtMs
        if (gone <= 0L) return
        val took = (now - toldNs) / 1e6f - gone
        leadMs = ((leadMs + took) / 2f).coerceIn(0f, GameClock.LONGEST_WAIT_MS)
        isLeadKnown = true
    }

    private fun onPlaying(now: Long) {
        val game = session ?: return
        if (gamePlayer.hasFailed) {
            phase = GamePhase.Unreadable
            return
        }
        learnLead(now)
        if (gamePlayer.isAtEnd || timeMs >= toMs) {
            game.advance(Float.MAX_VALUE)
            gamePlayer.pause()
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
        val finished = GamePhase.Finished(result, isPart = toMs != WHOLE)
        finishedAtNs = System.nanoTime()
        phase = finished
        sounds.play(GameSound.CHEER)
        val song = track ?: return
        // A part of a song can't be compared with the whole of it
        if (finished.isPart) return
        viewModelScope.launch { if (records.save(song, level, GameInstrument.ALL, result) && phase == finished) phase = finished.copy(isRecord = true) }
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
        numbers = GameNumbers(game.score, game.combo, game.multiplier, game.isFurious, game.canStartFury)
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
            hadMusic = playerController.state.value.isPlaying
            playerController.pause()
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
        if (hadMusic) playerController.playPause()
    }

    override fun onCleared() {
        closeCalibration()
        gamePlayer.end()
        sounds.release()
    }

    companion object {
        /** The song to play, in the address of the screen. */
        const val TRACK = "track"
        private const val MAX_RECENT = 60
        private const val WHOLE = Int.MAX_VALUE
        private const val FIRST_LEAD_MS = 90f
        private const val BOO_MS = 1_900L

        private const val COUNTDOWN_SECONDS = 3
        private const val COUNTDOWN_NS = COUNTDOWN_SECONDS * 1_000_000_000L
        private const val MIN_DELAY_MS = -200
        private const val MAX_DELAY_MS = 600
    }
}
