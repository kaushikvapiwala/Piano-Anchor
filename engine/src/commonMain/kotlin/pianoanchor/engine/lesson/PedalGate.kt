package pianoanchor.engine.lesson

import pianoanchor.core.model.Passage
import pianoanchor.engine.content.Curriculum

/**
 * The pedal gate on passing a course concept (`docs/course/beginner-course.md`, "Mastery"). The pedal marks don't
 * affect a run's band, but a concept that uses the pedal as music (`Curriculum.pedalIsMusic`) on a passage with pedal
 * marks passes only on a clean, hint-free Wait run with at least as many pedal presses as the passage has pedal marks.
 * One rule for `CourseProgress` and Results.
 */
public object PedalGate {
    /** The pedal presses a run of [passage] needs to pass the concept [skillId]: 0 when the pedal doesn't gate it. */
    public fun minPresses(
        curriculum: Curriculum,
        passage: Passage,
        skillId: String,
    ): Int = if (passage.pedal.isNotEmpty() && curriculum.pedalIsMusic(skillId)) passage.pedal.size else 0
}
