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
private const val TWO_OCTAVES = 24
private const val MIDDLE_C = 60
private val RIGHT_HAND = listOf(60, 62, 64, 65, 67)
private val LEFT_HAND = listOf(36, 38, 40, 41, 43)

class SightReadingLevel19Test {
    @Test
    fun `both hands move in parallel two octaves apart`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(19, seed)
            assertEquals("sight:19:$seed", passage.id)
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
                assertEquals(bar * barTicks, steps.first().onsetTicks, "seed $seed bar $bar")
                val rhSum = steps.sumOf { s -> s.notes.single { it.pitch.number >= MIDDLE_C }.lengthTicks }
                assertEquals(barTicks, rhSum, "seed $seed bar $bar")
            }

            val rightPitches =
                passage.steps.map { step ->
                    assertEquals(2, step.notes.size, "seed $seed step ${step.onsetTicks}")
                    val right = step.notes.single { it.pitch.number >= MIDDLE_C }
                    val left = step.notes.single { it.pitch.number < MIDDLE_C }
                    assertTrue(right.pitch.number in RIGHT_HAND, "seed $seed right ${right.pitch.number}")
                    assertTrue(left.pitch.number in LEFT_HAND, "seed $seed left ${left.pitch.number}")
                    assertEquals(right.pitch.number - TWO_OCTAVES, left.pitch.number, "seed $seed")
                    assertEquals(right.lengthTicks, left.lengthTicks, "seed $seed")
                    assertTrue(
                        right.lengthTicks in setOf(TICKS_PER_QUARTER, 2 * TICKS_PER_QUARTER),
                        "seed $seed length ${right.lengthTicks}",
                    )
                    right.pitch.number
                }
            rightPitches.zipWithNext().forEach { (a, b) ->
                assertTrue(abs(RIGHT_HAND.indexOf(a) - RIGHT_HAND.indexOf(b)) <= 2, "seed $seed: $a to $b")
            }
        }
    }

    @Test
    fun `starts and ends on C4 and C2`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(19, seed)
            assertEquals(
                setOf(36, 60),
                passage.steps
                    .first()
                    .pitches
                    .map { it.number }
                    .toSet(),
                "seed $seed",
            )
            assertEquals(
                setOf(36, 60),
                passage.steps
                    .last()
                    .pitches
                    .map { it.number }
                    .toSet(),
                "seed $seed",
            )
            val lastBarLengths =
                passage.steps
                    .filter { it.onsetTicks / passage.timeSignature.barTicks == Tunables.SIGHT_BARS - 1 }
                    .map { it.notes.first().lengthTicks }
            assertEquals(lastBarLengths.max(), lastBarLengths.last(), "seed $seed")
        }
    }

    @Test
    fun `stable per seed`() {
        assertEquals(SightReadingGenerator.passage(19, 5), SightReadingGenerator.passage(19, 5))
        assertEquals(
            SightReadingGenerator.passage(19, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(19, 5)),
        )
        assertEquals(19 to 5L, SightReadingGenerator.parse("sight:19:5"))
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(19, it).steps }.toSet().size > 1)
    }
}
