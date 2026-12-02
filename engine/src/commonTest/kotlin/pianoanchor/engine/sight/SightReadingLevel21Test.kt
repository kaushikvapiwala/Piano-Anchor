package pianoanchor.engine.sight

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 200
private const val DISTINCT_SEEDS = 20
private val D_KEYS = listOf(62, 64, 66, 67, 69)
private val B_FLAT_KEYS = listOf(70, 72, 74, 75, 77)

class SightReadingLevel21Test {
    @Test
    fun `even seeds are in D, odd seeds in B-flat`() {
        for (seed in -10L until SEEDS) {
            val even = (seed and 1L) == 0L
            val passage = SightReadingGenerator.passage(21, seed)
            assertEquals("sight:21:$seed", passage.id)
            assertEquals(4, passage.timeSignature.beats)
            assertEquals(4, passage.timeSignature.beatUnit)
            assertEquals(RightsStatus.ORIGINAL, passage.rights.status)
            assertTrue(passage.skills.isEmpty())
            assertTrue(passage.pedal.isEmpty())
            assertEquals(false, passage.piece)

            val expectedKey = if (even) KeySignature(2) else KeySignature(-2)
            val expectedPosition = if (even) D_KEYS else B_FLAT_KEYS
            assertEquals(expectedKey, passage.keySignature, "seed $seed")

            val barTicks = passage.timeSignature.barTicks
            val bars = passage.steps.groupBy { it.onsetTicks / barTicks }
            assertEquals(listOf(0, 1, 2, 3), bars.keys.sorted(), "seed $seed")
            bars.forEach { (bar, steps) ->
                assertEquals(bar * barTicks, steps.first().onsetTicks, "seed $seed bar $bar")
                assertEquals(barTicks, steps.sumOf { it.notes.single().lengthTicks }, "seed $seed bar $bar")
            }

            val pitches =
                passage.steps.map { step ->
                    val note = step.notes.single()
                    assertTrue(
                        note.lengthTicks in setOf(TICKS_PER_QUARTER, 2 * TICKS_PER_QUARTER),
                        "seed $seed length ${note.lengthTicks}",
                    )
                    assertTrue(note.pitch.number in expectedPosition, "seed $seed pitch ${note.pitch.number}")
                    note.pitch.number
                }
            pitches.zipWithNext().forEach { (a, b) ->
                assertTrue(
                    abs(expectedPosition.indexOf(a) - expectedPosition.indexOf(b)) <= 2,
                    "seed $seed: $a to $b",
                )
            }
        }
    }

    @Test
    fun `starts and ends on the tonic`() {
        for (seed in -10L until SEEDS) {
            val passage = SightReadingGenerator.passage(21, seed)
            val tonic = if ((seed and 1L) == 0L) 62 else 70
            assertEquals(
                tonic,
                passage.steps
                    .first()
                    .notes
                    .single()
                    .pitch.number,
                "seed $seed",
            )
            assertEquals(
                tonic,
                passage.steps
                    .last()
                    .notes
                    .single()
                    .pitch.number,
                "seed $seed",
            )
            val lastBarLengths =
                passage.steps
                    .filter { it.onsetTicks / passage.timeSignature.barTicks == Tunables.SIGHT_BARS - 1 }
                    .map { it.notes.single().lengthTicks }
            assertEquals(lastBarLengths.max(), lastBarLengths.last(), "seed $seed")
        }
    }

    @Test
    fun `stable per seed`() {
        assertEquals(SightReadingGenerator.passage(21, 5), SightReadingGenerator.passage(21, 5))
        assertEquals(SightReadingGenerator.passage(21, 6), SightReadingGenerator.passage(21, 6))
        assertEquals(
            SightReadingGenerator.passage(21, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(21, 5)),
        )
        assertEquals(21 to 5L, SightReadingGenerator.parse("sight:21:5"))
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(21, it).steps }.toSet().size > 1)
    }
}
