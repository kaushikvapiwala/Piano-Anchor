package pianoanchor.engine.guidance

import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.Strictness
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.profile
import pianoanchor.engine.sight.SightReadingGenerator
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val MS = 1_000_000L

class BarHeatTest {
    private val c4 = MidiNote(60)
    private val strictness = Strictness.STANDARD.profile()

    /** Two bars of four quarter notes. */
    private val passage = passageOf(*Array(8) { setOf(c4) })

    private fun played(
        stepIndex: Int,
        lateMs: Long = 0,
    ) = PlayedNote(
        c4,
        80,
        stepIndex * 1000 * MS + lateMs * MS,
        stepIndex * 1000 * MS + lateMs * MS + 900 * MS,
        stepIndex * 1000 * MS + lateMs * MS + 900 * MS,
    )

    /** An untimed run playing every step of [of] except those in [skipped] (each a missed note). */
    private fun run(
        skipped: Set<Int> = emptySet(),
        of: Passage = passage,
        tempo: Int? = null,
        lateMs: Map<Int, Long> = emptyMap(),
        playedNotes: List<PlayedNote>? = null,
    ) = Attempt(
        id = "a",
        passageId = of.id,
        deviceId = "d",
        startedAt = Instant.fromEpochSeconds(0),
        durationNanos = 1,
        stepCount = 1,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 0.5,
        band = Band.GOOD,
        events = emptyList(),
        tempoBpm = tempo,
        playedNotes =
            playedNotes ?: of.steps.indices
                .filter { it !in skipped }
                .flatMap { i -> of.steps[i].notes.map { played(i, lateMs[i] ?: 0).copy(pitch = it.pitch) } },
    )

    private fun heat(
        vararg attempts: Attempt,
        of: Passage = passage,
    ) = BarHeat.of(of, attempts.toList(), strictness)

    @Test
    fun `no attempts gives null`() {
        assertNull(heat())
    }

    @Test
    fun `attempts without an analysis give null`() {
        assertNull(heat(run(playedNotes = emptyList())))
    }

    @Test
    fun `a clean run gives every bar none and no worst bar`() {
        val map = checkNotNull(heat(run()))

        assertEquals(1, map.runs)
        assertEquals(listOf(HeatLevel.NONE, HeatLevel.NONE), map.bars.map { it.level })
        assertNull(map.worstBar)
    }

    @Test
    fun `a wrong note in bar 2 heats bar 2 only`() {
        val map = checkNotNull(heat(run(skipped = setOf(5))))

        assertEquals(BarHeatEntry(0, 0.0, HeatLevel.NONE), map.bars[0])
        assertEquals(BarHeatEntry(1, 0.25, HeatLevel.SOME), map.bars[1])
        assertEquals(1, map.worstBar)
    }

    @Test
    fun `rates average over runs`() {
        val map = checkNotNull(heat(run(skipped = setOf(4, 5)), run()))

        assertEquals(2, map.runs)
        assertEquals(BarHeatEntry(1, 0.25, HeatLevel.SOME), map.bars[1])
    }

    @Test
    fun `thresholds split none some many`() {
        assertEquals(HeatLevel.NONE, heatLevelOf(0.09))
        assertEquals(HeatLevel.SOME, heatLevelOf(0.1))
        assertEquals(HeatLevel.MANY, heatLevelOf(0.3))
        // Ten notes in a bar: one slip is exactly 0.1, three exactly 0.3.
        val wide = widePassage()
        val map = checkNotNull(heat(run(skipped = setOf(0, 10, 11, 12), of = wide), of = wide))
        assertEquals(listOf(HeatLevel.SOME, HeatLevel.MANY), map.bars.map { it.level })
    }

    private fun widePassage() =
        Passage(
            id = "test:wide",
            title = "Wide",
            steps = (0 until 20).map { Step(it * TICKS_PER_QUARTER, setOf(ScoreNote(c4, TICKS_PER_QUARTER))) },
            timeSignature = TimeSignature(10, 4),
            tempoBpm = 60,
            rights = TEST_RIGHTS,
        )

    @Test
    fun `only the newest five runs count`() {
        val slipping = run(skipped = setOf(0, 1, 2, 3, 4, 5, 6, 7))
        val map = checkNotNull(heat(run(), run(), run(), run(), run(), slipping))

        assertEquals(5, map.runs)
        assertNull(map.worstBar)
    }

    @Test
    fun `worst bar ties go to the earliest`() {
        val map = checkNotNull(heat(run(skipped = setOf(1, 6))))

        assertEquals(0, map.worstBar)
    }

    @Test
    fun `the worst bar is the highest rate`() {
        val map = checkNotNull(heat(run(skipped = setOf(1, 5, 6))))

        assertEquals(1, map.worstBar)
    }

    @Test
    fun `findings in a chord step count per note of the bar`() {
        val chord = setOf(MidiNote(60), MidiNote(64), MidiNote(67))
        val bar = 4 * TICKS_PER_QUARTER
        val chordPassage =
            Passage(
                id = "test:chord",
                title = "Chord",
                steps =
                    listOf(
                        Step(0, chord.mapTo(LinkedHashSet()) { ScoreNote(it, bar) }),
                        Step(bar, setOf(ScoreNote(c4, bar))),
                    ),
                timeSignature = TimeSignature(4, 4),
                tempoBpm = 60,
                rights = TEST_RIGHTS,
            )
        val short = listOf(played(0).copy(pitch = MidiNote(60)), played(0).copy(pitch = MidiNote(64)), played(1))
        val map = checkNotNull(heat(run(of = chordPassage, playedNotes = short), of = chordPassage))

        assertEquals(1.0 / 3, map.bars[0].rate)
        assertEquals(HeatLevel.MANY, map.bars[0].level)
    }

    @Test
    fun `a bar of rests has rate zero`() {
        val gap =
            Passage(
                id = "test:gap",
                title = "Gap",
                steps =
                    listOf(
                        Step(0, setOf(ScoreNote(c4, TICKS_PER_QUARTER))),
                        Step(8 * TICKS_PER_QUARTER, setOf(ScoreNote(c4, TICKS_PER_QUARTER))),
                    ),
                timeSignature = TimeSignature(4, 4),
                tempoBpm = 60,
                rights = TEST_RIGHTS,
            )
        val map = checkNotNull(heat(run(of = gap), of = gap))

        assertEquals(3, map.bars.size)
        assertEquals(BarHeatEntry(1, 0.0, HeatLevel.NONE), map.bars[1])
    }

    @Test
    fun `timing findings count for timed runs`() {
        // 60 BPM: a note 400 ms late is outside Standard's band.
        val map = checkNotNull(heat(run(tempo = 60, lateMs = mapOf(5 to 400L))))

        assertEquals(HeatLevel.SOME, map.bars[1].level)
        assertEquals(1, map.worstBar)
    }

    @Test
    fun `heat is shown for a practice run of a piece over the whole passage`() {
        assertTrue(BarHeat.shownFor(run()))
    }

    @Test
    fun `heat is not shown for a perform take, a sight-reading exercise or a spot loop`() {
        assertFalse(BarHeat.shownFor(run().copy(mode = RunMode.PERFORM)))
        assertFalse(BarHeat.shownFor(run().copy(passageId = SightReadingGenerator.idOf(1, 7L))))
        assertFalse(BarHeat.shownFor(run().copy(spot = BarRange(1, 2))))
    }
}
