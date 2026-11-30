package pianoanchor.engine.content

import kotlinx.datetime.TimeZone
import pianoanchor.engine.learner.learnerDay
import kotlin.time.Instant

/** Whether the learner played this piece from memory on a later learner day than their first clean run. */
public object Memorised {
    /** True when a clean memory run started on a later learner day than [firstClean]. */
    public fun of(
        firstClean: Instant?,
        memoryRuns: List<Instant>,
        zone: TimeZone,
    ): Boolean {
        if (firstClean == null) return false
        val firstDay = learnerDay(firstClean, zone)
        return memoryRuns.any { learnerDay(it, zone) > firstDay }
    }
}
