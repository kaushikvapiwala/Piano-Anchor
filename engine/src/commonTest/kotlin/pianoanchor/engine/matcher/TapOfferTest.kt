package pianoanchor.engine.matcher

import pianoanchor.core.model.Passage
import pianoanchor.core.model.ScoreNote
import pianoanchor.engine.session.PassageHistory
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class TapOfferTest {
    private val c4 = pianoanchor.core.model.MidiNote(60)
    private val d4 = pianoanchor.core.model.MidiNote(62)
    private val e4 = pianoanchor.core.model.MidiNote(64)
    private val q = pianoanchor.core.model.TICKS_PER_QUARTER
    private val timeSig = pianoanchor.core.model.TimeSignature(4, 4)

    private fun passage(steps: List<pianoanchor.core.model.Step>): Passage =
        Passage(
            id = "test:offer",
            title = "Offer test",
            steps = steps,
            timeSignature = timeSig,
            tempoBpm = 60,
            rights = TEST_RIGHTS,
        )

    @Test
    fun `all quarters is not offered`() {
        val quarters = passageOf(setOf(c4), setOf(d4), setOf(e4))
        assertFalse(TapOffer.wanted(quarters, null))
    }

    @Test
    fun `a rest is offered`() {
        // C4 quarter at 0, quarter rest 960..1920, D4 quarter at 1920, E4 quarter at 2880.
        val withRest =
            passage(
                listOf(
                    pianoanchor.core.model.Step(0, setOf(ScoreNote(c4, q))),
                    pianoanchor.core.model.Step(2 * q, setOf(ScoreNote(d4, q))),
                    pianoanchor.core.model.Step(3 * q, setOf(ScoreNote(e4, q))),
                ),
            )
        assertTrue(TapOffer.wanted(withRest, null))
    }

    @Test
    fun `mixed note values are offered`() {
        // Dotted quarter + eighth + half (gaps 1440 and 480: unequal onset gaps).
        val mixed =
            passage(
                listOf(
                    pianoanchor.core.model.Step(0, setOf(ScoreNote(c4, q + q / 2))),
                    pianoanchor.core.model.Step(q + q / 2, setOf(ScoreNote(d4, q / 2))),
                    pianoanchor.core.model.Step(2 * q, setOf(ScoreNote(e4, 2 * q))),
                ),
            )
        assertTrue(TapOffer.wanted(mixed, null))
    }

    @Test
    fun `not offered once a timed take exists`() {
        val mixed =
            passage(
                listOf(
                    pianoanchor.core.model.Step(0, setOf(ScoreNote(c4, q + q / 2))),
                    pianoanchor.core.model.Step(q + q / 2, setOf(ScoreNote(d4, q / 2))),
                    pianoanchor.core.model.Step(2 * q, setOf(ScoreNote(e4, 2 * q))),
                ),
            )
        val history =
            PassageHistory(
                lastPlayed = Instant.fromEpochSeconds(1_000),
                cleanTempos = setOf(48),
                cleanWait = true,
            )
        assertFalse(TapOffer.wanted(mixed, history))
    }

    @Test
    fun `offered when history has only wait runs and passage is uneven`() {
        val mixed =
            passage(
                listOf(
                    pianoanchor.core.model.Step(0, setOf(ScoreNote(c4, q + q / 2))),
                    pianoanchor.core.model.Step(q + q / 2, setOf(ScoreNote(d4, q / 2))),
                    pianoanchor.core.model.Step(2 * q, setOf(ScoreNote(e4, 2 * q))),
                ),
            )
        val waitOnly =
            PassageHistory(
                lastPlayed = Instant.fromEpochSeconds(1_000),
                cleanTempos = emptySet(),
                cleanWait = true,
            )
        assertTrue(TapOffer.wanted(mixed, waitOnly))
    }

    @Test
    fun `two even steps without rests are not offered`() {
        val twoQuarters = passageOf(setOf(c4), setOf(d4))
        assertFalse(TapOffer.wanted(twoQuarters, null))
    }
}
