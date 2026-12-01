package pianoanchor.engine.sight

import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage
import pianoanchor.engine.Tunables
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 200
private const val DISTINCT_SEEDS = 20
private const val BAR = 2880
private val C_POSITION = listOf(60, 62, 64, 65, 67)
private val CELLS =
    setOf(
        listOf(1440, 1440),
        listOf(960, 480, 1440),
        listOf(1440, 960, 480),
        listOf(960, 480, 960, 480),
        listOf(2880),
    )
private val CLOSING_CELLS = setOf(listOf(1440, 1440), listOf(2880))

class SightReadingLevel17Test {
    private fun lengthsByBar(passage: Passage) =
        passage.steps
            .groupBy { it.onsetTicks / BAR }
            .toSortedMap()
            .values
            .map { bar -> bar.map { it.notes.single().lengthTicks } }

    private fun pitches(passage: Passage) =
        passage.steps.map {
            it.notes
                .single()
                .pitch.number
        }

    @Test
    fun `level 17 is 6 8 in C position`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(17, seed)
            assertEquals("sight:17:$seed", passage.id)
            assertEquals(6, passage.timeSignature.beats)
            assertEquals(8, passage.timeSignature.beatUnit)
            assertEquals(KeySignature.C, passage.keySignature)
            assertTrue(passage.skills.isEmpty())
            assertTrue(passage.pedal.isEmpty())
            assertTrue(pitches(passage).all { it in C_POSITION }, "seed $seed")
            assertEquals(60, pitches(passage).first(), "seed $seed")
            assertEquals(60, pitches(passage).last(), "seed $seed")
            pitches(passage).zipWithNext().forEach { (a, b) ->
                assertTrue(abs(C_POSITION.indexOf(a) - C_POSITION.indexOf(b)) <= 2, "seed $seed")
            }
        }
    }

    @Test
    fun `every bar fills 2880 ticks from the cells`() {
        for (seed in 0L until SEEDS) {
            val bars = lengthsByBar(SightReadingGenerator.passage(17, seed))
            assertEquals(Tunables.SIGHT_BARS, bars.size)
            bars.forEach { bar ->
                assertEquals(BAR, bar.sum(), "seed $seed")
                assertTrue(bar in CELLS, "seed $seed $bar")
            }
        }
    }

    @Test
    fun `the last bar closes on a long C4`() {
        for (seed in 0L until SEEDS) {
            val passage = SightReadingGenerator.passage(17, seed)
            assertTrue(lengthsByBar(passage).last() in CLOSING_CELLS, "seed $seed")
            assertEquals(
                60,
                passage.steps
                    .last()
                    .notes
                    .single()
                    .pitch.number,
            )
        }
    }

    @Test
    fun `level 17 is stable per seed`() {
        assertEquals(SightReadingGenerator.passage(17, 5), SightReadingGenerator.passage(17, 5))
        assertEquals(
            SightReadingGenerator.passage(17, 5),
            SightReadingGenerator.fromId(SightReadingGenerator.idOf(17, 5)),
        )
        assertTrue((0L until DISTINCT_SEEDS).map { SightReadingGenerator.passage(17, it).steps }.toSet().size > 1)
    }
}
