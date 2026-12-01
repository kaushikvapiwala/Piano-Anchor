package pianoanchor.engine.session

import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Track
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** Today's song: a taught piece applying the newest taught concept (`docs/algorithms/session-composer.md`). */
class SessionComposerSongTest : SessionComposerFixture() {
    /** The course taught up to and including Unit 1 (Five-finger tunes): the lesson is the left-hand C position. */
    private val unit1Taught get() = coursePassedBefore(Skills.LH_C_POSITION)

    /** The course taught up to and including Unit 3 (Chords and songs): the lesson is eighth notes. */
    private val unit3Taught get() = coursePassedBefore(Skills.EIGHTH_NOTES)

    private val nothingPlanned = DailyPlan(emptyList(), emptyList())

    /** Each of [ids] played clean at every rung, its wait-mode run unaided: it stays taught and is finished. */
    private fun cleanAtFullTempo(vararg ids: String) =
        ids.associate {
            passage(it).id to
                unaidedClean.copy(
                    lastPlayed = Instant.fromEpochSeconds(1),
                    cleanTempos = setOf(TempoRung.P100.bpm(passage(it))!!),
                )
        }

    @Test
    fun aNewLearnerGetsNoSong() {
        assertNull(songOf(compose(nothingPlanned, learned = oneLearnedSkill)))
    }

    @Test
    fun theFirstSongWaitsForItsConceptToBeTaught() {
        // The lesson is finger-number tunes, whose Use piece is Hot Cross Buns: no piece is taught yet.
        assertNull(
            songOf(compose(nothingPlanned, coursePassedBefore(Skills.FINGER_NUMBER_TUNES), learned = oneLearnedSkill)),
        )
        // Once it passes, the taught pieces open: public domain and curriculum order pick Hot Cross Buns.
        val song =
            songOf(compose(nothingPlanned, coursePassedBefore(Skills.BARS_AND_COUNTING), learned = oneLearnedSkill))
        assertEquals("builtin:hot-cross-buns", song?.passage?.id)
        assertEquals(RunMode.PRACTICE, song?.mode)
    }

    @Test
    fun anAdvancedPieceInProgressIsNotOfferedBeforeItsSkillsAreTaught() {
        val grace = passage("amazing-grace")
        val history = unit1Taught + (grace.id to played(1, TempoRung.P70.bpm(grace)!!))
        val song = songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))
        assertNotEquals(grace, song?.passage)
        assertEquals("builtin:ode-to-joy", song?.passage?.id)
    }

    @Test
    fun aPieceWithAnyUntaughtSkillIsNotOffered() {
        // Legato is taught but not the pedal: Amazing Grace needs the pedal song, so Aunt Rhody is the song.
        val song = songOf(compose(nothingPlanned, coursePassedBefore(Skills.SUSTAIN_PEDAL), learned = oneLearnedSkill))
        assertEquals("builtin:go-tell-aunt-rhody", song?.passage?.id)
    }

    @Test
    fun thePieceApplyingTheNewestTaughtConceptComesFirst() {
        // Lightly Row is in progress, but the chord pieces apply melody plus chords, taught later.
        val history = unit3Taught + (passage("lightly-row").id to played(1))
        val song = songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))
        assertEquals("builtin:lightly-row-with-chords", song?.passage?.id)
        assertEquals(Skills.MELODY_AND_CHORDS, song?.reason)
    }

    @Test
    fun amongEquallyNewPiecesOneInProgressComesBeforeANewOne() {
        val history = unit3Taught + (passage("ode-to-joy-with-chords").id to played(1))
        assertEquals(
            "builtin:ode-to-joy-with-chords",
            songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))?.passage?.id,
        )
    }

    @Test
    fun amongEquallyNewNewPiecesPublicDomainThenCurriculumOrder() {
        val history = coursePassedBefore(Skills.BARS_AND_COUNTING) + cleanAtFullTempo("hot-cross-buns")
        assertEquals(
            "builtin:mary-had-a-little-lamb",
            songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))?.passage?.id,
        )
    }

    @Test
    fun aSongFromTheFirstUnitsNamesNoReason() {
        val song = songOf(compose(nothingPlanned, unit1Taught, learned = oneLearnedSkill))
        assertEquals("builtin:ode-to-joy", song?.passage?.id)
        assertNull(song?.reason)
    }

    @Test
    fun aPieceCleanAtFullTempoIsNotOffered() {
        val history = coursePassedBefore(Skills.BARS_AND_COUNTING) + cleanAtFullTempo("hot-cross-buns")
        assertNotEquals(
            "builtin:hot-cross-buns",
            songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))?.passage?.id,
        )
    }

    @Test
    fun noTaughtPieceLeftMeansNoSongCard() {
        // Every course piece is clean at full tempo; the More songs pieces stay on the Songs tab.
        val coursePieces =
            Curriculum.passages
                .filter { it.piece && it.skills.all { id -> Curriculum.graph.byId(id)?.track == Track.CORE } }
                .map { it.id.removePrefix("builtin:") }
        val history =
            everyUnitClean.filterKeys { passage -> coursePieces.none { "builtin:$it" == passage } } +
                cleanAtFullTempo(*coursePieces.toTypedArray())
        val session = compose(nothingPlanned, history, learned = oneLearnedSkill)
        assertNull(songOf(session))
        assertEquals(0, session.songMinutes)
    }

    @Test
    fun theSongSkipsTheColdOpensPassage() {
        val hot = passage("hot-cross-buns")
        val coldPlan = DailyPlan(listOf(state(Skills.FINGER_NUMBER_TUNES, learned = true)), emptyList())
        val others =
            Curriculum.passages
                .filter { Skills.FINGER_NUMBER_TUNES.id in it.skills && it != hot }
                .associate { it.id to played(1) }
        val session = compose(coldPlan, coursePassedBefore(Skills.BARS_AND_COUNTING) + others)
        assertEquals(hot, assertIs<Card.ColdOpen>(session.cards.first()).passage)
        assertEquals("builtin:mary-had-a-little-lamb", songOf(session)?.passage?.id)
    }

    @Test
    fun amongEquallyNewUnplayedPiecesPublicDomainComesBeforeOriginal() {
        // Evening Song (original) and Amazing Grace (public domain) apply the same newest concept.
        val song = songOf(compose(nothingPlanned, coursePassedBefore(Skills.LEGATO_SONG), learned = oneLearnedSkill))
        assertEquals("builtin:amazing-grace", song?.passage?.id)
    }

    @Test
    fun twoUnplayedPiecesOnTheNewestConceptOfferAnAlternative() {
        val song = songOf(compose(nothingPlanned, unit3Taught, learned = oneLearnedSkill))
        assertEquals("builtin:lightly-row-with-chords", song?.passage?.id)
        val alternative = song?.alternative
        assertEquals("builtin:ode-to-joy-with-chords", alternative?.passage?.id)
        assertEquals(song?.minutes, alternative?.minutes)
        assertEquals(song?.reason, alternative?.reason)
        assertNull(alternative?.alternative)
    }

    @Test
    fun aPieceInProgressGetsNoAlternative() {
        val history = unit3Taught + (passage("ode-to-joy-with-chords").id to played(1))
        val song = songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))
        assertEquals("builtin:ode-to-joy-with-chords", song?.passage?.id)
        assertNull(song?.alternative)
    }

    @Test
    fun aSinglePieceOnTheNewestConceptGetsNoAlternative() {
        val song = songOf(compose(nothingPlanned, coursePassedBefore(Skills.SUSTAIN_PEDAL), learned = oneLearnedSkill))
        assertEquals("builtin:go-tell-aunt-rhody", song?.passage?.id)
        assertNull(song?.alternative)
    }

    @Test
    fun anUnplayedPieceOnAnOlderConceptIsNoAlternative() {
        val history = unit3Taught + cleanAtFullTempo("lightly-row-with-chords")
        val song = songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))
        assertEquals("builtin:ode-to-joy-with-chords", song?.passage?.id)
        assertNull(song?.alternative)
    }

    @Test
    fun theLastPieceLeftGetsNoAlternative() {
        val history = songTaught + cleanAtFullTempo("hot-cross-buns", "mary-had-a-little-lamb")
        val song = songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))
        assertEquals("builtin:au-clair-de-la-lune", song?.passage?.id)
        assertNull(song?.alternative)
    }

    @Test
    fun aCleanP70MakesP85TheNextRung() {
        val hot = passage("hot-cross-buns")
        val history = songTaught + (hot.id to unaidedClean.copy(cleanTempos = setOf(TempoRung.P70.bpm(hot)!!)))
        val song = songOf(compose(nothingPlanned, history, learned = oneLearnedSkill))
        assertEquals(hot.id, song?.passage?.id)
        assertEquals(TempoRung.P85, song?.rung)
    }
}

class MemoryReadyTest {
    private val hot =
        checkNotNull(
            pianoanchor.engine.content.Curriculum
                .passage("builtin:hot-cross-buns"),
        )
    private val top =
        setOf(
            pianoanchor.engine.matcher.TempoRung.P100
                .bpm(hot)!!,
        )
    private val zone = kotlinx.datetime.TimeZone.UTC

    @Test
    fun `no history or no clean run with the notes is not memory ready`() {
        assertEquals(false, memoryReady(hot, null, zone))
        assertEquals(false, memoryReady(hot, PassageHistory(null, top), zone))
        val first = Instant.fromEpochSeconds(1)
        assertEquals(false, memoryReady(hot, PassageHistory(first, emptySet(), firstCleanRun = first), zone))
        assertEquals(true, memoryReady(hot, PassageHistory(first, top, firstCleanRun = first), zone))
    }
}
