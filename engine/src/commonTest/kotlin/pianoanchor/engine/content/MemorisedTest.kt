package pianoanchor.engine.content

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class MemorisedTest {
    private val first = Instant.parse("2026-11-16T02:00:00Z")
    private val sameDay = Instant.parse("2026-11-16T03:00:00Z")
    private val laterDay = Instant.parse("2026-11-16T10:00:00Z")

    @Test
    fun aRecallNeedsACleanRunWithTheNotesFirst() {
        assertFalse(Memorised.of(null, listOf(laterDay), TimeZone.UTC))
    }

    @Test
    fun aRecallNeedsALaterLearnerDay() {
        assertFalse(Memorised.of(first, emptyList(), TimeZone.UTC))
        assertFalse(Memorised.of(first, listOf(sameDay), TimeZone.UTC))
        assertTrue(Memorised.of(first, listOf(sameDay, laterDay), TimeZone.UTC))
    }
}
