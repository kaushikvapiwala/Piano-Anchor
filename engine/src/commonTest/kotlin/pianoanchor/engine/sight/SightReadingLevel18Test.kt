package pianoanchor.engine.sight

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 200
private const val DISTINCT_SEEDS = 20
private const val MIDDLE_C = 60

class SightReadingLevel18Test {
    private fun rightNotes(passage: Passage) =
        passage.steps.map { step ->
            step.onsetTicks to step.notes.filter { it.pitch.number >= MIDDLE_C }.toSet()
        }

    private fun heldChordBarByBar(level8: Passage): List<ChordMark> {
        val barTicks = level8.timeSignature.barTicks
        return (0 until Tunables.SIGHT_BARS).map { bar ->
            val step = level8.steps.first { it.onsetTicks == bar * barTicks }
            val left =
                step.notes
                    .map { it.pitch.number }
                    .filter { it < MIDDLE_C }
                    .toSet()
            val root =
                when (left) {
                    setOf(48, 52, 55) -> 0
                    setOf(48, 53, 57) -> 5
                    setOf(47, 50, 55) -> 7
                    else -> error("unexpected level 8 chord: $left")
                }
            ChordMark(bar * barTicks, root, ChordQuality.MAJOR)
        }
    }

    @Test
    fun `level 18 has the level 8 tune for a seed and no left-hand steps`() {
        for (seed in 0L until SEEDS) {
            val level8 = SightReadingGenerator.passage(8, seed)
            val level18 = SightReadingGenerator.passage(18, seed)
            assertEquals("sight:18:$seed", level18.id)
            assertEquals(KeySignature.C, level18.keySignature)
            assertEquals(level8.timeSignature, level18.timeSignature)
            assertTrue(level18.skills.isEmpty())
            assertEquals(rightNotes(level8), rightNotes(level18), "seed $seed")
            assertTrue(
                level18.steps.all { step -> step.notes.all { it.pitch.number >= MIDDLE_C } },
                "seed $seed",
            )
        }
    }

    @Test
    fun `level 18 chords match level 8's held chords bar by bar`() {
        for (seed in 0L until SEEDS) {
            val level8 = SightReadingGenerator.passage(8, seed)
            val level18 = SightReadingGenerator.passage(18, seed)
            assertEquals(heldChordBarByBar(level8), level18.chords, "seed $seed")
        }
    }

    @Test
    fun `level 18 has a free left hand`() {
        for (seed in 0L until SEEDS) {
            assertTrue(SightReadingGenerator.passage(18, seed).freeLeftHand, "seed $seed")
        }
    }

    @Test
    fun `level 18 is stable per seed`() {
        assertEquals(SightReadingGenerator.passage(18, 5), SightReadingGenerator.passage(18, 5))
        assertEquals(
            SightReadingGenerator.passage(18, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(18, 5)),
        )
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(18, it).steps }.toSet().size > 1)
    }
}
