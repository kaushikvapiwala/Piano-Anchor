package pianoanchor.engine.sight

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 200
private const val MIDDLE_C_NUMBER = 60
private const val DISTINCT_SEEDS = 20
private val RIGHT_HAND_IN_G = listOf(67, 69, 71, 72, 74)
private val G_CHORD = setOf(7, 11, 2)

class SightReadingLevel16Test {
    /** The left-hand keys sounding at [beat] (0..2) of [bar] in level 16: everything below the G position tune. */
    private fun leftNotes(
        passage: Passage,
        bar: Int,
        beat: Int,
    ): Set<Int> =
        passage.steps
            .filter { it.onsetTicks == bar * passage.timeSignature.barTicks + beat * TICKS_PER_QUARTER }
            .flatMap { step -> step.notes.map { it.pitch.number }.filter { it < RIGHT_HAND_IN_G.first() } }
            .toSet()

    @Test
    fun `level 16 is 3 4 in G with a waltz bass in every bar`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(16, seed)
            assertEquals("sight:16:$seed", passage.id)
            assertEquals(KeySignature.G, passage.keySignature)
            assertEquals(3, passage.timeSignature.beats)
            assertEquals(4, passage.timeSignature.beatUnit)
            assertTrue(passage.skills.isEmpty())
            for (bar in 0 until Tunables.SIGHT_BARS) {
                val root = leftNotes(passage, bar, 0)
                assertEquals(1, root.size, "seed $seed bar $bar beat 1")
                val upper = leftNotes(passage, bar, 1)
                assertEquals(2, upper.size, "seed $seed bar $bar beat 2")
                assertEquals(upper, leftNotes(passage, bar, 2), "seed $seed bar $bar beat 3")
                val g = root == setOf(43) && upper == setOf(47, 50)
                val d7 = root == setOf(50) && upper == setOf(48, 54)
                assertTrue(g || d7, "seed $seed bar $bar")
                assertTrue((root + upper).all { it < MIDDLE_C_NUMBER }, "seed $seed bar $bar stays on the bass staff")
            }
        }
    }

    @Test
    fun `level 16 beat 1 notes fit the bar's chord`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(16, seed)
            for (bar in 0 until Tunables.SIGHT_BARS) {
                val d7 = leftNotes(passage, bar, 0) == setOf(50)
                val tune =
                    passage.steps
                        .first { it.onsetTicks == bar * passage.timeSignature.barTicks }
                        .notes
                        .map { it.pitch.number }
                        .single { it in RIGHT_HAND_IN_G }
                assertTrue(tune % 12 in if (d7) setOf(9, 0, 2) else G_CHORD, "seed $seed bar $bar")
                if (bar == 0 || bar == Tunables.SIGHT_BARS - 1) assertTrue(!d7, "seed $seed bar $bar")
                if (bar == 2) assertTrue(d7, "seed $seed bar $bar")
            }
        }
    }

    @Test
    fun `level 16 starts and ends on G4 in G position with quarters and halves`() {
        for (seed in 0L until SEEDS) {
            val tune =
                SightReadingGenerator
                    .passage(16, seed)
                    .steps
                    .flatMap { step -> step.notes.filter { it.pitch.number >= RIGHT_HAND_IN_G.first() } }
            assertEquals(67, tune.first().pitch.number, "seed $seed")
            assertEquals(67, tune.last().pitch.number, "seed $seed")
            assertTrue(tune.all { it.pitch.number in RIGHT_HAND_IN_G }, "seed $seed")
            assertTrue(tune.all { it.lengthTicks in setOf(960, 1920, 2880) }, "seed $seed")
        }
    }

    @Test
    fun `level 16 is stable per seed`() {
        assertEquals(SightReadingGenerator.passage(16, 5), SightReadingGenerator.passage(16, 5))
        assertEquals(
            SightReadingGenerator.passage(16, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(16, 5)),
        )
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(16, it).steps }.toSet().size > 1)
    }
}
