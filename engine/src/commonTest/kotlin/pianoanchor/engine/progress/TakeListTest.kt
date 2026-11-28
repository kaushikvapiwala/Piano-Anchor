package pianoanchor.engine.progress

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MatchEvent
import pianoanchor.core.model.PassageComplete
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class TakeListTest {
    private fun run(
        id: String,
        complete: Boolean = true,
        spot: BarRange? = null,
    ) = Attempt(
        id = id,
        passageId = "p",
        deviceId = "d",
        startedAt = Instant.fromEpochSeconds(0),
        durationNanos = 1,
        stepCount = 1,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = Band.CLEAN,
        events = if (complete) listOf<MatchEvent>(PassageComplete(0, 0)) else emptyList(),
        tempoBpm = null,
        playedNotes = emptyList(),
        spot = spot,
    )

    @Test
    fun aFullRunEndsThePassageWithoutASpot() {
        assertTrue(TakeList.isFullRun(run("a")))
        assertFalse(TakeList.isFullRun(run("a", complete = false)))
        assertFalse(TakeList.isFullRun(run("a", spot = BarRange(1, 2))))
    }

    @Test
    fun dayOneIsPinnedFirstAndNotRepeated() {
        val list = TakeList.of(run("old"), listOf(run("c"), run("b"), run("old")))
        assertEquals(listOf("old", "c", "b"), list.map { it.id })
    }

    @Test
    fun runsThatDidNotFinishAreLeftOut() {
        val list = TakeList.of(run("old"), listOf(run("c", complete = false), run("b")))
        assertEquals(listOf("old", "b"), list.map { it.id })
    }
}
