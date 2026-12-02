package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.ErrorKind
import pianoanchor.core.model.Finding
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PlayedNote
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.ScoreNoteRef
import pianoanchor.core.model.Slur
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TryCheck
import pianoanchor.engine.analysis.PerformanceAnalyser
import pianoanchor.engine.analysis.PerformanceAnalysis
import pianoanchor.engine.analysis.TempoReference
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.testing.passageOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChordChangeTest {
    private val music = checkNotNull(Curriculum.passage("builtin:change-on-the-beat"))
    private val beat = 60_000_000_000L / music.tempoBpm
    private val anchor = beat
    private val shift = 200_000_000L

    private fun analyse(
        shifts: Map<Int, Long> = emptyMap(),
        omitMidi: Int? = null,
    ): PerformanceAnalysis {
        val notes =
            music.steps.flatMapIndexed { index, step ->
                step.notes.filterNot { it.pitch.number == omitMidi }.map { note ->
                    val down = anchor + step.onsetTicks * beat / TICKS_PER_QUARTER + shifts.getOrElse(index) { 0L }
                    val up = down + note.lengthTicks * beat / TICKS_PER_QUARTER - shift
                    PlayedNote(note.pitch, 80, down, up, up)
                }
            }
        return PerformanceAnalyser.analyse(music, notes, TempoReference.Target(music.tempoBpm, anchor))
    }

    @Test fun onTimeChangesHaveNoSlip() = assertNull(ChordChange.firstSlip(music, analyse()))

    @Test
    fun aLateGNamesTheFirstChange() {
        val test = ChordChange.firstSlip(music, analyse(mapOf(1 to shift, 3 to shift)))
        assertEquals(ChordChangeSlip(1, "G", ChordChangeKind.LATE, 2 * TICKS_PER_QUARTER), test)
    }

    @Test
    fun anEarlyGNamesTheFirstChange() =
        assertEquals(ChordChangeKind.EARLY, ChordChange.firstSlip(music, analyse(mapOf(1 to -shift)))?.kind)

    @Test
    fun theFWithoutAIsIncomplete() {
        val result = ChordChange.firstSlip(music, analyse(omitMidi = 45))
        assertEquals(ChordChangeSlip(2, "F", ChordChangeKind.INCOMPLETE, 6 * TICKS_PER_QUARTER), result)
    }

    @Test
    fun aPauseOrAnEntireMissedChordNamesTheChange() {
        val step = music.steps[1]
        val pitch = step.pitches.first()
        val at = ScoreNoteRef(1, pitch)
        val note = PlayedNote(pitch, 80, 1, 2, 2)
        val pause = Finding(ErrorKind.HESITATION, at, note)
        val missed = Finding(ErrorKind.MISSED_NOTE, at, null)
        val score =
            music.copy(
                chords =
                    listOf(
                        ChordMark(
                            step.onsetTicks,
                            7,
                            ChordQuality.MAJOR,
                        ),
                    ),
            )
        assertEquals("G", ChordChange.firstSlip(score, PerformanceAnalysis(listOf(pause), emptyList(), null))?.chord)
        assertEquals(
            ChordChangeKind.INCOMPLETE,
            ChordChange.firstSlip(music, PerformanceAnalysis(listOf(missed), emptyList(), null))?.kind,
        )
    }

    @Test
    fun repeatedTriadsAndFutureSymbolsDoNotNameAnEarlierChange() {
        val first = music.steps.first()
        val repeated = Step(TICKS_PER_QUARTER, first.notes)
        val at = music.steps[1].onsetTicks
        val unnamed = setOf(43, 46, 50).mapTo(mutableSetOf()) { ScoreNote(MidiNote(it), TICKS_PER_QUARTER) }
        val phrase =
            music.copy(
                steps = listOf(first, repeated, Step(at, unnamed)),
                chords = listOf(ChordMark(at + TICKS_PER_QUARTER, 7, ChordQuality.MAJOR)),
            )
        val pitch = unnamed.first().pitch
        val repeatMissed = Finding(ErrorKind.MISSED_NOTE, ScoreNoteRef(1, first.pitches.first()), null)
        val changedMissed = Finding(ErrorKind.MISSED_NOTE, ScoreNoteRef(2, pitch), null)
        val analysis = PerformanceAnalysis(listOf(repeatMissed, changedMissed), emptyList(), null)
        assertEquals(ChordChangeSlip(1, "", ChordChangeKind.INCOMPLETE, at), ChordChange.firstSlip(phrase, analysis))
    }

    @Test
    fun theSeeDemoSoundsCThenGThenCWithTheClick() {
        val check = assertIs<TryCheck.Passage>(Curriculum.tryCheck(Skills.G_AND_F_CHORDS.id))
        val demo = LessonDemo.of(check)
        assertEquals(music.tempoBpm, demo.clickBpm)
        assertEquals(
            music.steps.take(3).map { step -> step.pitches },
            demo.tones
                .groupBy { it.startMs }
                .values
                .map { group -> group.map { it.note }.toSet() },
        )
    }

    @Test
    fun theLoopKeepsOnlyTheLeadInAndArrivalBeats() {
        val transition = ChordChange.transition(music, 2 * TICKS_PER_QUARTER)
        assertEquals(listOf(0, TICKS_PER_QUARTER), transition.steps.map { it.onsetTicks })
        assertEquals(music.steps.take(2).map { it.pitches }, transition.steps.map { it.pitches })
        assertTrue(transition.steps.flatMap { it.notes }.all { it.lengthTicks == TICKS_PER_QUARTER })
        assertEquals(2 * TICKS_PER_QUARTER, transition.timeSignature.barTicks)
    }

    @Test
    fun theChordCheckIsStableAndContainsADownbeatChange() {
        val day = LocalDate(2026, 12, 3)
        assertTrue(Skills.G_AND_F_CHORDS.id in SkillCheckGenerator.checkable)
        val check = assertNotNull(SkillCheckGenerator.passage(Skills.G_AND_F_CHORDS.id, day))
        assertEquals(check, SkillCheckGenerator.passageOf(check.id))
        assertTrue(ChordChange.hasDownbeatChange(check))
        assertNull(firstChordPhrase(123) { music.copy(steps = music.steps.take(2)) })
    }

    @Test
    fun changeAndSingUsesOriginalHalfNoteChanges() {
        val song = checkNotNull(Curriculum.passage("builtin:change-and-sing"))
        assertEquals(pianoanchor.core.model.RightsStatus.ORIGINAL, song.rights.status)
        assertEquals(8, song.steps.last().onsetTicks / song.timeSignature.barTicks + 1)
        assertTrue(song.chords.all { it.onsetTicks % (2 * TICKS_PER_QUARTER) == 0 })
    }

    @Test
    fun aTransitionDropsTheSlurs() {
        val slurred = passageOf(*Array(8) { setOf(MidiNote(60 + it)) }).copy(slurs = listOf(Slur(0, TICKS_PER_QUARTER)))
        assertTrue(ChordChange.transition(slurred, 4 * TICKS_PER_QUARTER).slurs.isEmpty())
    }
}
