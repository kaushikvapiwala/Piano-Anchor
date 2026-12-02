package pianoanchor.engine.sight

import pianoanchor.core.model.KeyMode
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
private const val DOTTED_HALF = 3 * TICKS_PER_QUARTER
private val E_MINOR_KEYS = listOf(64, 66, 67, 69, 71)
private val D_MINOR_KEYS = listOf(62, 64, 65, 67, 69)
private const val D_SHARP = 63
private const val C_SHARP = 61

class SightReadingLevel22Test {
    @Test
    fun `even seeds are E minor with D sharp, odd seeds D minor with C sharp`() {
        for (seed in -10L until SEEDS) {
            val even = (seed and 1L) == 0L
            val passage = SightReadingGenerator.passage(22, seed)
            assertEquals("sight:22:$seed", passage.id)
            assertEquals(4, passage.timeSignature.beats)
            assertEquals(4, passage.timeSignature.beatUnit)
            assertEquals(RightsStatus.ORIGINAL, passage.rights.status)
            assertTrue(passage.skills.isEmpty())
            assertTrue(passage.pedal.isEmpty())
            assertEquals(false, passage.piece)

            val expectedKey =
                if (even) KeySignature(1, KeyMode.MINOR) else KeySignature(-1, KeyMode.MINOR)
            val expectedPosition = if (even) E_MINOR_KEYS else D_MINOR_KEYS
            assertEquals(expectedKey, passage.keySignature, "seed $seed")

            val barTicks = passage.timeSignature.barTicks
            val bars = passage.steps.groupBy { it.onsetTicks / barTicks }
            assertEquals(listOf(0, 1, 2, 3), bars.keys.sorted(), "seed $seed")
            bars.forEach { (bar, steps) ->
                assertEquals(bar * barTicks, steps.first().onsetTicks, "seed $seed bar $bar")
                assertEquals(barTicks, steps.sumOf { it.notes.single().lengthTicks }, "seed $seed bar $bar")
            }

            val firstThreeBars =
                passage.steps.filter { it.onsetTicks / barTicks < Tunables.SIGHT_BARS - 1 }
            assertEquals(
                expectedPosition.first(),
                firstThreeBars
                    .first()
                    .notes
                    .single()
                    .pitch.number,
                "seed $seed",
            )
            val walkPitches =
                firstThreeBars.map { step ->
                    val note = step.notes.single()
                    assertTrue(
                        note.lengthTicks in setOf(TICKS_PER_QUARTER, 2 * TICKS_PER_QUARTER),
                        "seed $seed length ${note.lengthTicks}",
                    )
                    assertTrue(note.pitch.number in expectedPosition, "seed $seed pitch ${note.pitch.number}")
                    note.pitch.number
                }
            walkPitches.zipWithNext().forEach { (a, b) ->
                assertTrue(
                    abs(expectedPosition.indexOf(a) - expectedPosition.indexOf(b)) <= 2,
                    "seed $seed: $a to $b",
                )
            }
        }
    }

    @Test
    fun `the last bar is the raised seventh then the tonic`() {
        for (seed in -10L until SEEDS) {
            val even = (seed and 1L) == 0L
            val passage = SightReadingGenerator.passage(22, seed)
            val barTicks = passage.timeSignature.barTicks
            val lastBar = passage.steps.filter { it.onsetTicks / barTicks == Tunables.SIGHT_BARS - 1 }
            assertEquals(2, lastBar.size, "seed $seed")
            val raisedSeventh = if (even) D_SHARP else C_SHARP
            val tonic = if (even) E_MINOR_KEYS.first() else D_MINOR_KEYS.first()
            assertEquals(
                raisedSeventh,
                lastBar[0]
                    .notes
                    .single()
                    .pitch.number,
                "seed $seed",
            )
            assertEquals(TICKS_PER_QUARTER, lastBar[0].notes.single().lengthTicks, "seed $seed")
            assertEquals(
                tonic,
                lastBar[1]
                    .notes
                    .single()
                    .pitch.number,
                "seed $seed",
            )
            assertEquals(DOTTED_HALF, lastBar[1].notes.single().lengthTicks, "seed $seed")
        }
    }

    @Test
    fun `stable per seed`() {
        assertEquals(SightReadingGenerator.passage(22, 5), SightReadingGenerator.passage(22, 5))
        assertEquals(SightReadingGenerator.passage(22, 6), SightReadingGenerator.passage(22, 6))
        assertEquals(
            SightReadingGenerator.passage(22, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(22, 5)),
        )
        assertEquals(22 to 5L, SightReadingGenerator.parse("sight:22:5"))
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(22, it).steps }.toSet().size > 1)
    }
}
