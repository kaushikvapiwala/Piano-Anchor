package pianoanchor.engine.lesson

import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.Passage
import pianoanchor.engine.analysis.PerformanceAnalysis
import pianoanchor.engine.notation.EngravedRest
import pianoanchor.engine.notation.Engraving
import pianoanchor.engine.notation.NoteValue

/** How a note entered after a written rest. */
public enum class EntrySlip { EARLY, LATE, MISSED }

/** The first slipped entry after a rest, with its 1-based [bar]. */
public data class RestEntry(
    val bar: Int,
    val slip: EntrySlip,
)

/** Feedback for entries immediately after a written rest. */
public object RestEntries {
    /** The first early, late or missed entry after a rest, or null when none slipped. */
    public fun firstSlip(
        passage: Passage,
        analysis: PerformanceAnalysis,
    ): RestEntry? {
        val entries = restEntryOnsets(passage)
        return analysis.findings.firstNotNullOfOrNull { finding ->
            val onset = passage.steps[finding.at.stepIndex].onsetTicks
            val slip =
                when (finding.kind) {
                    ErrorKind.EARLY -> EntrySlip.EARLY
                    ErrorKind.LATE -> EntrySlip.LATE
                    ErrorKind.MISSED_NOTE -> EntrySlip.MISSED
                    else -> null
                }
            if (slip != null && onset in entries) {
                RestEntry(onset / passage.timeSignature.barTicks + 1, slip)
            } else {
                null
            }
        }
    }
}

internal fun restEntryOnsets(passage: Passage): Set<Int> {
    val barTicks = passage.timeSignature.barTicks
    return Engraving
        .engrave(
            passage,
        ).rests
        .map { it.endTicks(barTicks) }
        .filterTo(mutableSetOf()) { it % barTicks != 0 }
}

/** A whole rest fills the bar independently of the time signature. */
internal fun EngravedRest.endTicks(barTicks: Int): Int =
    if (value == NoteValue.WHOLE) (onsetTicks / barTicks + 1) * barTicks else onsetTicks + value.ticks
