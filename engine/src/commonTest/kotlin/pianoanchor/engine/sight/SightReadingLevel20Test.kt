package pianoanchor.engine.sight

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 200
private const val DISTINCT_SEEDS = 20
private const val MIDDLE_C = 60
private const val EIGHTH = TICKS_PER_QUARTER / 2
private const val WHOLE = 4 * TICKS_PER_QUARTER
private const val STEPS_PER_BAR = 8

private val CHORD_C = 48 to listOf(60, 64, 67, 72, 72, 67, 64, 60)
private val CHORD_F = 41 to listOf(65, 69, 72, 77, 77, 72, 69, 65)
private val CHORD_G = 43 to listOf(67, 71, 74, 79, 79, 74, 71, 67)
private val ALLOWED_CHORDS = setOf(CHORD_C, CHORD_F, CHORD_G)

class SightReadingLevel20Test {
    @Test
    fun `each bar is eight eighths of one chord over its held root`() {
        val seenMiddleRoots = mutableSetOf<Int>()
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(20, seed)
            assertEquals("sight:20:$seed", passage.id)
            assertEquals(KeySignature.C, passage.keySignature)
            assertEquals(4, passage.timeSignature.beats)
            assertEquals(4, passage.timeSignature.beatUnit)
            assertEquals(RightsStatus.ORIGINAL, passage.rights.status)
            assertTrue(passage.skills.isEmpty())
            assertTrue(passage.pedal.isEmpty())
            assertEquals(false, passage.piece)

            val barTicks = passage.timeSignature.barTicks
            val bars = passage.steps.groupBy { it.onsetTicks / barTicks }
            assertEquals(listOf(0, 1, 2, 3), bars.keys.sorted(), "seed $seed")

            bars.forEach { (bar, steps) ->
                assertEquals(STEPS_PER_BAR, steps.size, "seed $seed bar $bar")
                steps.forEachIndexed { idx, step ->
                    assertEquals(bar * barTicks + idx * EIGHTH, step.onsetTicks, "seed $seed bar $bar step $idx")
                }
                val held = steps.first().notes.filter { it.pitch.number < MIDDLE_C }
                assertEquals(1, held.size, "seed $seed bar $bar")
                val root = held.single().pitch.number
                assertEquals(WHOLE, held.single().lengthTicks, "seed $seed bar $bar")
                steps.drop(1).forEach { s ->
                    assertEquals(1, s.notes.size, "seed $seed bar $bar")
                    assertTrue(
                        s.notes
                            .single()
                            .pitch.number >= MIDDLE_C,
                        "seed $seed bar $bar",
                    )
                }
                val rhNotes =
                    steps.map { s ->
                        val rh = s.notes.single { it.pitch.number >= MIDDLE_C }
                        assertEquals(EIGHTH, rh.lengthTicks, "seed $seed bar $bar")
                        rh.pitch.number
                    }
                assertTrue((root to rhNotes) in ALLOWED_CHORDS, "seed $seed bar $bar: $root $rhNotes")
                if (bar in 1 until Tunables.SIGHT_BARS - 1) seenMiddleRoots += root
            }
        }
        assertEquals(setOf(48, 41, 43), seenMiddleRoots)
    }

    @Test
    fun `first and last bar are C`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(20, seed)
            val barTicks = passage.timeSignature.barTicks
            val bars = passage.steps.groupBy { it.onsetTicks / barTicks }
            for (bar in listOf(0, Tunables.SIGHT_BARS - 1)) {
                val steps = bars.getValue(bar)
                val root =
                    steps
                        .first()
                        .notes
                        .single { it.pitch.number < MIDDLE_C }
                        .pitch.number
                val rh =
                    steps.map {
                        it.notes
                            .single { n -> n.pitch.number >= MIDDLE_C }
                            .pitch.number
                    }
                assertEquals(CHORD_C, root to rh, "seed $seed bar $bar")
            }
        }
    }

    @Test
    fun `stable per seed`() {
        assertEquals(SightReadingGenerator.passage(20, 5), SightReadingGenerator.passage(20, 5))
        assertEquals(
            SightReadingGenerator.passage(20, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(20, 5)),
        )
        assertEquals(20 to 5L, SightReadingGenerator.parse("sight:20:5"))
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(20, it).steps }.toSet().size > 1)
    }
}
