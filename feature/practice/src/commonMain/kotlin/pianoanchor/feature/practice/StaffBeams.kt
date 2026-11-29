package pianoanchor.feature.practice

/** Whether [beam] (over the chords of [stepIndices]) is drawn: in [visible] (dp; null: anywhere), all [revealed]. */
internal fun beamShown(
    beam: BeamShape,
    stepIndices: List<Int>,
    visible: ClosedFloatingPointRange<Float>?,
    revealed: (Int) -> Boolean,
): Boolean =
    (visible == null || (beam.x2 >= visible.start && beam.x1 <= visible.endInclusive)) && stepIndices.all(revealed)

/** A beam takes the first status of its chords that is not done, else done. */
internal fun beamStatus(statuses: List<StepStatus>): StepStatus =
    statuses.firstOrNull { it != StepStatus.DONE } ?: StepStatus.DONE
