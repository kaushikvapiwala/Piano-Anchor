package pianoanchor.feature.practice

import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.Passage
import pianoanchor.core.model.RunMode
import pianoanchor.engine.grading.NoteValue
import pianoanchor.engine.grading.Observation
import pianoanchor.engine.grading.ResultsWords
import pianoanchor.engine.guidance.BarHeatMap
import pianoanchor.engine.lesson.KeyName
import pianoanchor.engine.lesson.RestEntry
import pianoanchor.engine.matcher.TempoRung

/** What the results screen shows for one finished run. */
public sealed interface ResultsState {
    /** The run is being read. */
    public data object Loading : ResultsState

    /** No run is stored under the id. */
    public data object NotFound : ResultsState

    /** The store could not be read; the screen offers Retry. */
    public data object Unavailable : ResultsState

    /**
     * The run of [passageTitle], its [runNumber] among that passage's runs (oldest = 1), its [band], and its pitch:
     * [correctSteps] of [stepCount] (steps in wait mode, score notes in a timed run), with [wrongNotes] wrong notes,
     * [missedNotes] missed notes and [incompleteChords] chords incomplete. A timed run has a [tempoBpm] (pulses a
     * minute of the passage's meter, as the learner counts it; the stored attempt keeps quarter notes) and, when a note
     * had its exact pitch, a [timing] and [length] tile; [hesitation] is null for a run stored before played notes were
     * kept. [mode] is [RunMode.PERFORM] for a perform take: the caption says "Performed".
     * [spot] is the window of bars that went worst, which Results offer to loop (null for a run with no findings, a
     * perform take or an unknown passage); [rung] is the tempo-ladder rung the run was played on. [words] are what
     * the screen says first (up to two observations and a tip); [shiftBeats] is how many beats a run that started
     * late was off, to the nearest half beat. A sight-reading exercise has no [runNumber] (null) and a [sight] outcome
     * instead. [lesson] says what the run did for a course concept (null when nothing). [pedalMarks] is true when the
     * passage has pedal marks, so a pedal tap does not mean "continue" here. [heat] is where the passage's recent runs
     * slipped (null for a perform take, a sight-reading exercise or when no recent run has an analysis). [nextRung] is
     * the faster rung "Next" plays, set only when the run was clean and a faster rung exists; [slowerRung] the rung
     * "Slower" plays, set when the run needs more practice and is not on Wait (`docs/algorithms/guidance.md`, "Ladder
     * climb"). Both stay null for a sight-reading exercise, which has no tempo rungs. [ladderDone] is true when
     * the practice
     * screen ended the ladder (the top rung clean enough times in a row): the headline says "Ladder done".
     * [pedalMissed] is true for a clean, hint-free Wait run of a passage with pedal marks that pressed the pedal fewer
     * times than there are marks: it won't pass the pedal concept, and a line under the headline says so.
     * [check] says what a later-day rest check showed (null for any other run).
     */
    public data class Ready(
        val passageTitle: String,
        val runNumber: Int?,
        val band: Band,
        val correctSteps: Int,
        val stepCount: Int,
        val wrongNotes: Int,
        val incompleteChords: Int,
        val missedNotes: Int = 0,
        val tempoBpm: Int? = null,
        val timing: TimingTile? = null,
        val length: LengthTile? = null,
        val hesitation: HesitationTile? = null,
        val mode: RunMode = RunMode.PRACTICE,
        val spot: BarRange? = null,
        val rung: TempoRung = TempoRung.WAIT,
        val words: ResultsWords = ResultsWords(listOf(Observation.CLEAN), null),
        val shiftBeats: Double = 0.0,
        val sight: SightOutcome? = null,
        val lesson: LessonResult? = null,
        val pedalMarks: Boolean = false,
        val heat: ResultsHeat? = null,
        val nextRung: TempoRung? = null,
        val slowerRung: TempoRung? = null,
        val ladderDone: Boolean = false,
        val memoryReady: Boolean = false,
        val pedalMissed: Boolean = false,
        val check: CheckOutcome? = null,
    ) : ResultsState
}

/**
 * What a later-day rest check of [skillId] showed: the first [slip] after a rest (null when none), whether a hint made
 * the take [aided], whether it [counted] (clean and unaided: the skill shows as transferred) and whether another take
 * is [takesLeft] today.
 */
public data class CheckOutcome(
    val skillId: String,
    val slip: RestEntry?,
    val aided: Boolean,
    val counted: Boolean,
    val takesLeft: Boolean,
)

/** Whether "Try again" shows: always, except after a rest check that counted or has no takes left today. */
public val ResultsState.Ready.offersTryAgain: Boolean
    get() = check == null || (check.takesLeft && !check.counted)

/** The bar [heat] of [passage] over its recent runs, drawn on the passage's staff. */
public data class ResultsHeat(
    val passage: Passage,
    val heat: BarHeatMap,
)

/** What a clean wait-mode run did for a course concept (`docs/course/beginner-course.md`, "Mastery"). */
public enum class LessonResult {
    /** A clean run with no hint: the lesson is passed and comes back as a quiz tomorrow. */
    PASSED,

    /** A clean run, but with hints: it doesn't pass; play it once without hints. */
    CLEAN_WITH_HINTS,
}

/** How a daily sight-reading exercise of [level] moved the staircase (`docs/algorithms/sight-reading.md`). */
public data class SightOutcome(
    val level: Int,
    val change: SightChange,
    val newLevel: Int,
)

/** What a sight-reading attempt did to the level. */
public enum class SightChange {
    /** The level went up. */
    UP,

    /** The level went down. */
    DOWN,

    /** The level stayed. */
    STAYS,

    /** A replay: only the first play of an exercise moves the level. */
    REPLAY,
}

/**
 * The Timing tile: the mean deviation of the notes in ms, and the [worst] early or late note, null when in time.
 * [calibrated] is false when the run was played without a latency offset: the tile then says so.
 */
public data class TimingTile(
    val meanMs: Int,
    val worst: TimingWorst?,
    val calibrated: Boolean = true,
) {
    /** Orange when any note was early or late. */
    val offBeat: Boolean get() = worst != null
}

/** A note that was [late] (else early); [noteNumber] counts score notes from 1. */
public data class TimingWorst(
    val late: Boolean,
    val noteNumber: Int,
)

/** The Note length tile: the percentage of notes [heldRightPercent], and the [worst] one, null when all were right. */
public data class LengthTile(
    val heldRightPercent: Int,
    val worst: LengthWorst?,
)

/** A note held too long (else too short); named by [value] when it is a whole, half or quarter note. */
public data class LengthWorst(
    val tooLong: Boolean,
    val noteNumber: Int,
    val value: NoteValue?,
    val shortBassName: KeyName? = null,
)

/** The Hesitation tile: how many pauses, and the [longest]. */
public data class HesitationTile(
    val count: Int,
    val longest: Pause?,
)

/** A pause of [tenthsOfSecond] before the note called [noteName]. */
public data class Pause(
    val tenthsOfSecond: Int,
    val noteName: String,
)
