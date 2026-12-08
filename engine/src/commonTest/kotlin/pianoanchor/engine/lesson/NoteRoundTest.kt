package pianoanchor.engine.lesson

import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Skills
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteRoundTest {
    private val r = Random(7)
    private val taught = setOf(Skills.STAFF_STEPS.id, Skills.TREBLE_CLEF.id)

    @Test
    fun `no round before treble clef`() = assertNull(QuizMaker.noteRound(setOf(Skills.STAFF_STEPS.id), 0, r))

    @Test
    fun `three distinct taught notes`() {
        val round = QuizMaker.noteRound(taught, 0, r)!!
        assertEquals(
            Tunables.NOTE_ROUND_CARDS,
            round.cards
                .map { it.note }
                .toSet()
                .size,
        )
        assertTrue(round.cards.all { it.onStaff && it.note in 60..72 && it.note % 12 in setOf(0, 2, 4, 5, 7, 9, 11) })
    }

    @Test
    fun `ledger notes join only after the high ledger notes`() {
        val withLedger = taught + Skills.HIGH_LEDGER_NOTES.id
        val seen = (0..40).flatMap { QuizMaker.noteRound(withLedger, 0, Random(it))!!.cards.map { c -> c.note } }
        assertTrue(seen.any { it > 72 })
        val without = (0..40).flatMap { QuizMaker.noteRound(taught, 0, Random(it))!!.cards.map { c -> c.note } }
        assertTrue(without.all { it <= 72 })
    }

    @Test
    fun `landmarks only in the first rounds`() {
        assertTrue(QuizMaker.noteRound(taught, 2, r)!!.landmarks)
        assertFalse(QuizMaker.noteRound(taught, 3, r)!!.landmarks)
    }

    @Test
    fun `a round makes one treble clef quiz per card`() {
        val quizzes = QuizMaker.noteRound(taught, 0, r)!!.quizzes()
        assertEquals(Tunables.NOTE_ROUND_CARDS, quizzes.size)
        assertTrue(quizzes.all { it.round && it.landmarks && it.skillId == Skills.TREBLE_CLEF.id })
    }
}
