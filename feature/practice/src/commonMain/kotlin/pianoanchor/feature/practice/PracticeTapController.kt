package pianoanchor.feature.practice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.NoteOff
import pianoanchor.core.model.NoteOn
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RhythmPrep
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.StrictnessProfile
import pianoanchor.core.ports.AttemptRepositoryPort
import pianoanchor.core.ports.ClockPort
import pianoanchor.core.ports.MetronomePort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.analysis.PlayedNotes
import pianoanchor.engine.matcher.ClickSchedule
import pianoanchor.engine.matcher.RunTimebase
import pianoanchor.engine.matcher.TapJudge
import pianoanchor.engine.matcher.TapMark
import pianoanchor.engine.matcher.TapOffer
import pianoanchor.engine.matcher.TapResult
import pianoanchor.engine.matcher.TempoJudge
import pianoanchor.engine.session.PassageHistory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant

/**
 * Runs the listen-first + count-in + tap take (`docs/algorithms/tempo-judge.md`, "Tap runs") for [PracticeViewModel].
 */
internal class PracticeTapController(
    private val device: MidiDevice,
    private val passage: Passage,
    private val pieceId: String,
    private val spot: BarRange?,
    private val plain: Boolean,
    private val rhythmPrep: RhythmPrep,
    private val input: MidiInputPort,
    private val player: PassagePlayer?,
    private val attempts: AttemptRepositoryPort,
    private val metronome: MetronomePort,
    private val time: ClockPort,
    private val clock: Clock,
    private val state: MutableStateFlow<PracticeState>,
    private val linkLatency: PracticeLinkLatency,
    private val hints: PracticeHints,
    private val guidedRunStart: GuidedRunStart,
    private val newId: () -> String,
    private val callbacks: TapCallbacks,
) {
    internal class TapCallbacks(
        val onKeyPressedInRun: () -> Unit,
        val onPressKey: (pianoanchor.core.model.MidiNote, KeyFlash) -> Unit,
        val onUpdateKeys: (MidiEvent) -> Unit,
        val onPatternChange: (ClickSchedule?) -> Unit,
        val onSaveFailed: (Attempt) -> Unit,
        val onCleanTap: suspend () -> Unit,
        val onDropped: () -> Unit,
    )

    /** Whether this screen uses the tap-and-hold variant. */
    val hold: Boolean get() = rhythmPrep == RhythmPrep.HOLD

    /** True once the initial Tap cue has been offered or explicitly bypassed on this screen. */
    var offered: Boolean = false

    suspend fun shouldOffer(mode: RunMode): Boolean {
        val ineligible = offered || spot != null || plain || mode != RunMode.PRACTICE
        return when {
            ineligible -> {
                false
            }

            rhythmPrep != RhythmPrep.NONE -> {
                true
            }

            else -> {
                val cleanTempos =
                    try {
                        attempts.cleanTempos(pieceId)
                    } catch (_: StorageUnavailableException) {
                        null
                    }
                cleanTempos != null &&
                    TapOffer.wanted(passage, PassageHistory(lastPlayed = null, cleanTempos = cleanTempos))
            }
        }
    }

    suspend fun playTap(
        bpm: Int,
        strictness: StrictnessProfile,
    ) {
        listenToTapRhythm(bpm)
        val offsetNanos = linkLatency.offsetNanos()
        val tapRun = TapRun(bpm, offsetNanos, strictness)
        val outcome =
            try {
                tapRun.play()
            } finally {
                callbacks.onPatternChange(null)
                withContext(NonCancellable) { metronome.stop() }
            }
        if (outcome == RunOutcome.Dropped) {
            callbacks.onDropped()
            return
        }
        val result = tapRun.finish()
        val attempt = tapAttempt(bpm, tapRun, result, offsetNanos)
        try {
            attempts.save(attempt)
        } catch (_: StorageUnavailableException) {
            callbacks.onSaveFailed(attempt)
            return
        }
        afterTapSaved(result)
    }

    private suspend fun listenToTapRhythm(bpm: Int) {
        val base =
            RunTimebase(
                passage.timeSignature,
                bpm,
                time.nowNanos() + Tunables.TEMPO_COUNT_IN_LEAD_MS.milliseconds.inWholeNanoseconds,
                countInBars = 0,
            )
        val click = base.click()
        callbacks.onPatternChange(click)
        if (state.value.clickOn) metronome.start(click.firstBeatNanos, click.intervalNanos, click.clicksPerBar)
        try {
            val leadDelay = (base.startNanos - time.nowNanos()).coerceAtLeast(0).nanoseconds
            delay(leadDelay)
            player?.play(passage.rhythmTones(bpm))
        } finally {
            callbacks.onPatternChange(null)
            withContext(NonCancellable) { metronome.stop() }
        }
    }

    private fun tapAttempt(
        bpm: Int,
        tapRun: TapRun,
        result: TapResult,
        offsetNanos: Long,
    ): Attempt {
        val onTime = result.marks.count { it is TapMark.OnTime }
        val stepCount = passage.steps.size
        val accuracy = onTime.toDouble() / (stepCount + result.extras.size)
        return Attempt(
            id = newId(),
            passageId = pieceId,
            deviceId = device.id,
            startedAt = checkNotNull(tapRun.startedAt),
            durationNanos = (tapRun.notes().maxOfOrNull { it.upNanos } ?: 0).coerceAtLeast(0),
            stepCount = stepCount,
            wrongNotes = result.extras.size,
            incompleteChords = 0,
            accuracy = accuracy.coerceIn(0.0, 1.0),
            band = result.band,
            events = emptyList(),
            tempoBpm = bpm,
            playedNotes = tapRun.notes(),
            latencyOffsetNanos = offsetNanos,
            hintLevel = hints.level,
            hintShown = false,
            mode = if (hold) RunMode.TAP_HOLD else RunMode.TAP,
            spot = spot,
        )
    }

    private suspend fun afterTapSaved(result: TapResult) {
        if (result.band == Band.CLEAN) {
            state.update { it.copy(tap = null) }
            callbacks.onCleanTap()
            return
        }
        val firstOff =
            result.marks.firstNotNullOfOrNull { mark ->
                when (mark) {
                    is TapMark.Early -> TapTimingOff(mark.step, mark.deviationMs)
                    is TapMark.Late -> TapTimingOff(mark.step, mark.deviationMs)
                    else -> null
                }
            }
        val missed = result.marks.count { it is TapMark.Missed }
        val extrasInRest = result.extras.count { it.inRest }
        val firstReleaseOff =
            if (hold) {
                result.marks
                    .filterIsInstance<TapMark.Release>()
                    .firstOrNull { !it.ok }
                    ?.let { TapReleaseOff(it.step, short = it.deviationMs < 0) }
            } else {
                null
            }
        state.update {
            it.copy(
                phase = RunPhase.FINISHED,
                beat = 0,
                playNow = false,
                tap =
                    TapPhase.Slips(
                        firstTimingOff = firstOff,
                        missed = missed,
                        extrasInRest = extrasInRest,
                        firstReleaseOff = firstReleaseOff,
                        hold = hold,
                    ),
            )
        }
    }

    private enum class RunOutcome { Completed, Dropped }

    private inner class TapRun(
        private val bpm: Int,
        private val latencyOffsetNanos: Long,
        private val strictness: StrictnessProfile,
    ) {
        var startedAt: Instant? = null
        private var finished = false
        private val ended = CompletableDeferred<RunOutcome>()
        private var judge: TapJudge? = null
        private var timebase: RunTimebase? = null
        private var endNanos = 0L
        private val midi = mutableListOf<MidiEvent>()

        fun notes() = PlayedNotes.from(midi, endNanos).map { it.shiftedBy(-checkNotNull(timebase).startNanos) }

        fun finish(): TapResult = checkNotNull(judge).finish()

        suspend fun play(): RunOutcome =
            coroutineScope {
                launch {
                    try {
                        input.events(device).collect { onEvent(it) }
                    } catch (_: MidiDeviceUnavailableException) {
                        // Gone when opened or dropped mid-run.
                    }
                    ended.complete(RunOutcome.Dropped)
                }
                val scope = this
                launch {
                    begin(scope)
                }
                val outcome = ended.await()
                coroutineContext.cancelChildren()
                outcome
            }

        private suspend fun begin(scope: CoroutineScope) {
            startedAt = clock.now()
            val base =
                RunTimebase(
                    passage.timeSignature,
                    bpm,
                    time.nowNanos() + Tunables.TEMPO_COUNT_IN_LEAD_MS.milliseconds.inWholeNanoseconds,
                )
            timebase = base
            val tapJudge = TapJudge(passage, base, hold = hold, latencyOffsetNanos, strictness)
            judge = tapJudge
            val timing = TempoJudge(passage, base, latencyOffsetNanos, strictness)
            endNanos = timing.endNanos + latencyOffsetNanos.coerceAtLeast(0)
            val click = base.click()
            callbacks.onPatternChange(click)
            if (state.value.clickOn) metronome.start(click.firstBeatNanos, click.intervalNanos, click.clicksPerBar)
            state.update { it.copy(tap = TapPhase.Tapping(hold = hold)) }
            scope.launch {
                runClock(base, timing)
                if (!finished) {
                    finished = true
                    ended.complete(RunOutcome.Completed)
                }
            }
        }

        private fun onEvent(event: MidiEvent) {
            if (finished) return
            guidedRunStart.trackSustain(event)
            callbacks.onUpdateKeys(event)
            val tapJudge = judge
            val base = timebase
            val inCountIn =
                event is NoteOn && (tapJudge == null || base == null || isBeforeFirstBeatWindow(event, base))
            when {
                event is LinkResumed -> {
                    state.update { it.copy(keysDown = emptySet(), wrongKeys = emptySet()) }
                }

                inCountIn -> {
                    state.update { it.copy(keysDown = it.keysDown + event.note) }
                }

                tapJudge == null || base == null -> {
                    if (event !is NoteOff) midi += event
                }

                else -> {
                    midi += event
                    when (event) {
                        is NoteOn -> onNoteOn(event, tapJudge, base)
                        is NoteOff -> onNoteOff(event, tapJudge)
                        else -> Unit
                    }
                }
            }
        }

        private fun onNoteOff(
            event: NoteOff,
            tapJudge: TapJudge,
        ) {
            val release = tapJudge.onNoteOff(event.timestampNanos) ?: return
            val kind =
                when {
                    release.ok -> ReleaseKind.HELD
                    release.deviationMs < 0 -> ReleaseKind.SHORT
                    else -> ReleaseKind.LONG
                }
            val onsetOff =
                passage.steps[release.step].pitches.any { pitch ->
                    state.value.liveMarks[ScoreNoteRef(release.step, pitch)] is LiveMark.TimingOff
                }
            markStep(release.step, LiveMark.Release(kind, onsetOff = onsetOff))
        }

        private fun isBeforeFirstBeatWindow(
            event: NoteOn,
            base: RunTimebase,
        ): Boolean = event.timestampNanos < base.startNanos - base.pulseNanos / 2

        private fun onNoteOn(
            event: NoteOn,
            tapJudge: TapJudge,
            base: RunTimebase,
        ) {
            callbacks.onKeyPressedInRun()
            val prevExtras = tapJudge.extras.size
            val mark = tapJudge.onNoteOn(event.timestampNanos)
            val newExtra = tapJudge.extras.size > prevExtras
            val extraInRest = newExtra && tapJudge.extras.last().inRest
            val flash =
                when (mark) {
                    is TapMark.OnTime -> {
                        markStep(mark.step, LiveMark.Correct)
                        KeyFlash(event.note, correct = true)
                    }

                    is TapMark.Early -> {
                        markStep(mark.step, LiveMark.TimingOff(mark.deviationMs.toInt()))
                        KeyFlash(event.note, correct = true, deviationMs = mark.deviationMs.toInt())
                    }

                    is TapMark.Late -> {
                        markStep(mark.step, LiveMark.TimingOff(mark.deviationMs.toInt()))
                        KeyFlash(event.note, correct = true, deviationMs = mark.deviationMs.toInt())
                    }

                    is TapMark.Missed, is TapMark.Release, null -> {
                        if (!newExtra) {
                            state.update { it.copy(keysDown = it.keysDown + event.note) }
                            return
                        }
                        KeyFlash(event.note, correct = false)
                    }
                }
            if (extraInRest) {
                state.update { s ->
                    val currentTap = s.tap as? TapPhase.Tapping
                    if (currentTap != null) s.copy(tap = currentTap.copy(extraInRest = true)) else s
                }
            }
            publish(time.nowNanos(), base)
            callbacks.onPressKey(event.note, flash)
        }

        private fun markStep(
            stepIndex: Int,
            mark: LiveMark,
        ) {
            val added = passage.steps[stepIndex].pitches.associate { ScoreNoteRef(stepIndex, it) to mark }
            state.update { it.copy(liveMarks = it.liveMarks + added) }
        }

        private suspend fun runClock(
            base: RunTimebase,
            timing: TempoJudge,
        ) {
            val subdivision = base.pulseNanos / Tunables.TEMPO_CURSOR_SUBDIVISIONS
            while (true) {
                val now = time.nowNanos()
                publish(now, base, timing)
                if (now >= endNanos) return
                val next = base.firstBeatNanos + ((now - base.firstBeatNanos).floorDiv(subdivision) + 1) * subdivision
                delay((next - now).nanoseconds)
            }
        }

        private fun publish(
            now: Long,
            base: RunTimebase,
            timing: TempoJudge? = null,
        ) {
            val playing = now >= base.startNanos
            val cursor = if (playing) timing?.cursorStep(now) ?: 0 else 0
            state.update { s ->
                s.copy(
                    phase = if (playing) RunPhase.PLAYING else RunPhase.COUNT_IN,
                    beat = base.pulseInBar(now),
                    countInLeft = base.countInPulsesLeft(now),
                    anchorNanos = base.startNanos,
                    quarterBpm = base.quarterBpm,
                    countInPulses = base.countInPulses,
                    positionTicks = base.tickAt(now),
                    playNow = playing && now < base.startNanos + base.pulseNanos,
                    currentStep = cursor,
                    steps =
                        s.steps.mapIndexed { i, step ->
                            step.copy(status = if (i == cursor) StepStatus.WAITING else StepStatus.UPCOMING)
                        },
                )
            }
        }
    }
}
