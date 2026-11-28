package pianoanchor.feature.songs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.TonePort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.PieceView
import pianoanchor.engine.content.Pieces
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.progress.TakeLane
import pianoanchor.engine.progress.TakeList
import pianoanchor.engine.progress.TakeReplay
import pianoanchor.engine.session.passageHistories
import kotlin.coroutines.coroutineContext

/**
 * Songs: lists every piece of the curriculum with its status and tempo-ladder progress, from each piece's history in
 * [attempts], with the course concepts passed (from [attempts] and the placed skills of [learner]), the ones learned
 * (a passed concept quizzed unaided on a later learner day in [zone]) and the suggested next concept
 * (`CourseProgress`), and follows the connected piano (the first of [input]'s devices). Every piece is open. A store
 * that can't be read leaves [SongsState.storageFailed] until [refresh].
 *
 * A piece with a full run has a takes sheet ([openTakes]): Day 1 pinned, then the latest [Tunables.TAKES_LIST_SIZE]
 * runs that covered every step, newest first. [play] sounds one take on [tone] at a time (starting one stops the one
 * playing); [stop], [closeTakes], opening Practice ([target]) and clearing the ViewModel stop the sound.
 */
public class SongsViewModel(
    private val attempts: AttemptRepositoryPort,
    private val learner: LearnerModel,
    input: MidiInputPort,
    private val tone: TonePort,
    private val zone: TimeZone,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SongsState())
    public val state: StateFlow<SongsState> = mutableState.asStateFlow()

    private var load: Job? = null
    private var takesLoad: Job? = null
    private var playback: Job? = null
    private var takeAttempts: Map<String, Attempt> = emptyMap()

    init {
        viewModelScope.launch {
            input.inputDevices.collect { devices ->
                mutableState.update { it.copy(piano = devices.firstOrNull()) }
            }
        }
        refresh()
    }

    /** Loads the pieces again, e.g. after coming back from a run or after a failed read. */
    public fun refresh() {
        load?.cancel()
        load = viewModelScope.launch { loadPieces() }
    }

    /**
     * Where tapping [piece] leads: Practice at its next rung (the top rung once mastered), or Pianos when no piano is
     * connected.
     */
    public fun target(piece: PieceView): SongsTarget {
        val device = mutableState.value.piano ?: return SongsTarget.Pianos
        closeTakes()
        return SongsTarget.Practice(device, piece.passage.id, piece.nextRung ?: TempoRung.P100)
    }

    /** Opens the takes sheet of the piece [pieceId] and loads its takes; does nothing for an unknown piece. */
    public fun openTakes(pieceId: String) {
        val piece = mutableState.value.pieces?.firstOrNull { it.passage.id == pieceId } ?: return
        stop()
        takesLoad?.cancel()
        mutableState.update { it.copy(takes = TakesState(pieceId, piece.passage.title)) }
        takesLoad = viewModelScope.launch { loadTakes(piece) }
    }

    /** Loads the open sheet's takes again after a failed read. */
    public fun retryTakes() {
        mutableState.value.takes?.let { openTakes(it.pieceId) }
    }

    /** Closes the takes sheet and stops the take that sounds. */
    public fun closeTakes() {
        stop()
        takesLoad?.cancel()
        takeAttempts = emptyMap()
        mutableState.update { it.copy(takes = null) }
    }

    /** Plays the take [attemptId] of the open sheet, stopping the one that sounds; does nothing for an unknown take. */
    public fun play(attemptId: String) {
        val attempt = takeAttempts[attemptId] ?: return
        playback?.cancel()
        mutableState.update { state -> state.copy(takes = state.takes?.copy(playing = attemptId)) }
        playback =
            viewModelScope.launch {
                val self = coroutineContext.job
                try {
                    tone.play(TakeReplay.tones(attempt))
                } finally {
                    // A take that was replaced by another leaves the new one's state alone.
                    if (playback === self) {
                        playback = null
                        mutableState.update { state -> state.copy(takes = state.takes?.copy(playing = null)) }
                    }
                }
            }
    }

    /** Stops the take that sounds, if any. */
    public fun stop() {
        playback?.cancel()
        playback = null
        mutableState.update { state -> state.copy(takes = state.takes?.copy(playing = null)) }
    }

    private suspend fun loadTakes(piece: PieceView) {
        try {
            val day1 = attempts.firstFullRun(piece.passage.id)
            val listed =
                if (day1 == null) {
                    emptyList()
                } else {
                    TakeList.of(day1, attempts.recent(piece.passage.id, Tunables.TAKES_LIST_SIZE).first())
                }
            takeAttempts = listed.associateBy { it.id }
            val rows =
                listed.mapIndexed { index, attempt ->
                    TakeRow(
                        attemptId = attempt.id,
                        date = attempt.startedAt.toLocalDateTime(zone).date,
                        tempoBpm = attempt.tempoBpm,
                        band = attempt.band,
                        day1 = index == 0,
                        dots = TakeLane.dots(piece.passage, attempt),
                    )
                }
            mutableState.update { state -> state.copy(takes = state.takes?.copy(rows = rows, failed = false)) }
        } catch (_: StorageUnavailableException) {
            mutableState.update { state -> state.copy(takes = state.takes?.copy(rows = null, failed = true)) }
        }
    }

    private suspend fun loadPieces() {
        try {
            // Every passage: a concept passes on a clean unaided wait-mode run of any of its passages, pieces or not.
            val history = attempts.passageHistories(Curriculum.passages)
            val pieces = Pieces.list(Curriculum, history)
            val placed = learner.placedSkills()
            val passed = CourseProgress.passed(Curriculum, history, placed)
            val passedOn = CourseProgress.passedOn(Curriculum, history, zone)
            val learned = CourseProgress.learned(Curriculum, passedOn, learner.reviewsOf(passedOn.keys), placed)
            val next = CourseProgress.next(Curriculum, passed)?.id
            val withTakes =
                pieces.map { it.passage.id }.filterTo(HashSet()) { attempts.firstFullRun(it) != null }
            mutableState.update {
                it.copy(
                    pieces = pieces,
                    passed = passed,
                    learned = learned,
                    next = next,
                    withTakes = withTakes,
                    storageFailed = false,
                )
            }
        } catch (_: StorageUnavailableException) {
            mutableState.update {
                it.copy(
                    pieces = null,
                    passed = emptySet(),
                    learned = emptySet(),
                    next = null,
                    withTakes = emptySet(),
                    storageFailed = true,
                )
            }
        }
    }
}
