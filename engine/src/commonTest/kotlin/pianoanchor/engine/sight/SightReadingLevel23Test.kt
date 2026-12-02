package pianoanchor.engine.sight

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Slur
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.engine.Tunables
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SEEDS = 200
private const val DISTINCT_SEEDS = 20
private val G_POSITION = listOf(67, 69, 71, 72, 74)
private const val QUARTER = TICKS_PER_QUARTER
private const val HALF = 2 * TICKS_PER_QUARTER
private const val DOTTED_HALF = 3 * TICKS_PER_QUARTER
private val ALLOWED_CELLS =
    setOf(
        listOf(DOTTED_HALF),
        listOf(HALF, QUARTER),
        listOf(QUARTER, HALF),
        listOf(QUARTER, QUARTER, QUARTER),
    )
private val QQQ = listOf(QUARTER, QUARTER, QUARTER)

class SightReadingLevel23Test {
    @Test
    fun `level 23 is 3 4 in G, right hand only`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(23, seed)
            assertEquals("sight:23:$seed", passage.id)
            assertEquals(KeySignature.G, passage.keySignature)
            assertEquals(3, passage.timeSignature.beats)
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
                val lengths = steps.map { it.notes.single().lengthTicks }
                assertTrue(lengths in ALLOWED_CELLS, "seed $seed bar $bar: $lengths")
            }

            val pitches =
                passage.steps.map {
                    it.notes
                        .single()
                        .pitch.number
                }
            assertTrue(pitches.all { it in G_POSITION }, "seed $seed")
            assertEquals(67, pitches.first(), "seed $seed")
            assertEquals(67, pitches.last(), "seed $seed")
            pitches.zipWithNext().forEach { (a, b) ->
                assertTrue(abs(G_POSITION.indexOf(a) - G_POSITION.indexOf(b)) <= 2, "seed $seed: $a to $b")
            }
            val lastLengths = bars.getValue(Tunables.SIGHT_BARS - 1).map { it.notes.single().lengthTicks }
            assertEquals(lastLengths.max(), lastLengths.last(), "seed $seed")
        }
    }

    @Test
    fun `slurred bars are odd q q q bars and staccato bars even ones`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(23, seed)
            val barTicks = passage.timeSignature.barTicks
            val bars = passage.steps.groupBy { it.onsetTicks / barTicks }
            val expectedSlurs = mutableListOf<Slur>()
            bars.forEach { (bar, steps) ->
                val isQqq = steps.map { it.notes.single().lengthTicks } == QQQ
                val oddHumanBar = bar % 2 == 0 // bar 0 -> 1, bar 2 -> 3
                if (isQqq && oddHumanBar) {
                    expectedSlurs += Slur(steps.first().onsetTicks, steps.last().onsetTicks)
                    steps.forEach { assertFalse(it.notes.single().staccato, "seed $seed bar $bar") }
                } else if (isQqq) {
                    steps.forEach { assertTrue(it.notes.single().staccato, "seed $seed bar $bar") }
                } else {
                    steps.forEach { assertFalse(it.notes.single().staccato, "seed $seed bar $bar") }
                }
            }
            assertEquals(expectedSlurs, passage.slurs, "seed $seed")
        }
    }

    @Test
    fun `every exercise has at least one slur and one staccato bar`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(23, seed)
            assertTrue(passage.slurs.isNotEmpty(), "seed $seed has no slur")
            assertTrue(
                passage.steps.any { it.notes.single().staccato },
                "seed $seed has no staccato bar",
            )
        }
    }

    @Test
    fun `stable per seed`() {
        assertEquals(SightReadingGenerator.passage(23, 5), SightReadingGenerator.passage(23, 5))
        assertEquals(
            SightReadingGenerator.passage(23, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(23, 5)),
        )
        assertEquals(23 to 5L, SightReadingGenerator.parse("sight:23:5"))
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(23, it).steps }.toSet().size > 1)
    }
}
