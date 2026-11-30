package pianoanchor.feature.practice

import pianoanchor.core.model.RunMode
import pianoanchor.engine.matcher.TempoRung

/** The mode a run starts in: [requested], but practice when [practiceOnly], and not Perform on the Wait rung. */
internal fun startMode(
    requested: RunMode,
    rung: TempoRung,
    practiceOnly: Boolean,
): RunMode = if (practiceOnly || (requested == RunMode.PERFORM && !rung.canPerform)) RunMode.PRACTICE else requested
