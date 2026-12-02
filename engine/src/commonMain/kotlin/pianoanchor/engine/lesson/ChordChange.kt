package pianoanchor.engine.lesson

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PITCH_CLASS_NAMES
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.core.model.tones
import pianoanchor.engine.analysis.PerformanceAnalysis

private const val CHORD_SIZE = 3
private const val SEMITONES = 12
private val TRANSITION_METER = TimeSignature(2, 4)

/** How the pulse or the pitches slipped at a chord change. */
public enum class ChordChangeKind { EARLY, LATE, INCOMPLETE, HESITATION }

/** The 1-based [bar], displayed [chord] and [kind] of the first slip, at [onsetTicks]. */
public data class ChordChangeSlip(
    val bar: Int,
    val chord: String,
    val kind: ChordChangeKind,
    val onsetTicks: Int,
)

/** Finds changes of the written left-hand triads and prepares the two beats around a slipped change. */
public object ChordChange {
    /** The first change with an onset, completeness or pulse slip. */
    public fun firstSlip(
        passage: Passage,
        analysis: PerformanceAnalysis,
    ): ChordChangeSlip? =
        changes(passage).firstNotNullOfOrNull { (index, pitches) ->
            val step = passage.steps[index]
            val kinds = analysis.findings.filter { it.at.stepIndex == index }.map { it.kind }
            val kind =
                when {
                    ErrorKind.HESITATION in kinds -> ChordChangeKind.HESITATION
                    ErrorKind.INCOMPLETE_CHORD in kinds || ErrorKind.MISSED_NOTE in kinds -> ChordChangeKind.INCOMPLETE
                    ErrorKind.EARLY in kinds -> ChordChangeKind.EARLY
                    ErrorKind.LATE in kinds -> ChordChangeKind.LATE
                    else -> null
                }
            kind?.let {
                ChordChangeSlip(
                    step.onsetTicks / passage.timeSignature.barTicks + 1,
                    nameOf(passage, step.onsetTicks, pitches),
                    it,
                    step.onsetTicks,
                )
            }
        }

    /** The last beat of the previous chord and the first beat of the new chord, rebased for the slower loop. */
    public fun transition(
        passage: Passage,
        changeTicks: Int,
    ): Passage {
        val start = changeTicks - TICKS_PER_QUARTER
        val end = changeTicks + TICKS_PER_QUARTER
        val steps =
            passage.steps
                .flatMap { step ->
                    step.notes.mapNotNull { note ->
                        val onset = maxOf(start, step.onsetTicks)
                        val finish = minOf(end, step.onsetTicks + note.lengthTicks)
                        if (finish <= onset) null else (onset - start) to note.copy(lengthTicks = finish - onset)
                    }
                }.groupBy({ it.first }, { it.second })
                .entries
                .sortedBy { it.key }
                .map { (tick, notes) ->
                    Step(tick, notes.toSet())
                }
        return passage.copy(
            id = "${passage.id}#change$changeTicks",
            steps = steps,
            timeSignature = TRANSITION_METER,
            chords = emptyList(),
            pedal = emptyList(),
            slurs = emptyList(),
            pickupTicks = 0,
        )
    }

    /** Whether the phrase changes left-hand chords on a bar's downbeat. */
    internal fun hasDownbeatChange(passage: Passage): Boolean =
        changes(passage).any { (index, _) -> passage.steps[index].onsetTicks % passage.timeSignature.barTicks == 0 }

    private fun changes(passage: Passage): List<Pair<Int, Set<MidiNote>>> =
        passage.steps
            .mapIndexedNotNull { index, step ->
                val left = step.pitches.filterTo(mutableSetOf()) { it.number < MidiNote.MIDDLE_C.number }
                (index to left).takeIf { left.size >= CHORD_SIZE }
            }.zipWithNext()
            .mapNotNull { (previous, next) -> next.takeIf { it.second != previous.second } }

    private fun nameOf(
        passage: Passage,
        onset: Int,
        notes: Set<MidiNote>,
    ): String {
        val fromScore = passage.chords.lastOrNull { it.onsetTicks <= onset }
        val classes = notes.mapTo(mutableSetOf()) { it.number % SEMITONES }
        val root = fromScore?.root ?: classes.firstOrNull { ChordMark(0, it, ChordQuality.MAJOR).tones() == classes }
        return root?.let(PITCH_CLASS_NAMES::get).orEmpty()
    }
}
