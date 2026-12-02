package pianoanchor.engine.lesson

import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.Finding
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Step
import pianoanchor.engine.analysis.PerformanceAnalysis

/** A left-hand onset that rushed, dragged or was missed, with its 1-based bar. */
public data class LeftHandSlip(
    val bar: Int,
    val slip: EntrySlip,
)

/** Feedback and practice material for a composed left-hand pulse. */
public object LeftHandPulse {
    /** The first left-hand timing or missed-note finding. */
    public fun firstSlip(
        passage: Passage,
        analysis: PerformanceAnalysis,
    ): LeftHandSlip? =
        analysis.findings.firstNotNullOfOrNull { finding ->
            val slip =
                when (finding.kind) {
                    ErrorKind.EARLY -> EntrySlip.EARLY
                    ErrorKind.LATE -> EntrySlip.LATE
                    ErrorKind.MISSED_NOTE, ErrorKind.INCOMPLETE_CHORD -> EntrySlip.MISSED
                    else -> null
                }
            if (slip != null && finding.at.pitch.number < MidiNote.MIDDLE_C.number) {
                val onset = passage.steps[finding.at.stepIndex].onsetTicks
                LeftHandSlip(onset / passage.timeSignature.barTicks + 1, slip)
            } else {
                null
            }
        }

    /** Whether [finding] is a release-only bass slip in the Use piece. */
    public fun isShortUseBass(
        passage: Passage,
        finding: Finding,
    ): Boolean =
        passage.id == "builtin:steady-left-song" &&
            finding.kind == ErrorKind.TOO_SHORT &&
            finding.at.pitch.number < MidiNote.MIDDLE_C.number

    /** The written bass of a repair passage, keeping the original onsets and note lengths. */
    public fun isolate(passage: Passage): Passage =
        passage.copy(
            id = "${passage.id}#left",
            slurs = emptyList(),
            steps =
                passage.steps.mapNotNull { step ->
                    val left = step.notes.filterTo(mutableSetOf()) { it.pitch.number < MidiNote.MIDDLE_C.number }
                    if (left.isEmpty()) null else Step(step.onsetTicks, left)
                },
        )
}
