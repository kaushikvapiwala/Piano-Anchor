package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Rating
import pianoanchor.core.model.Review
import pianoanchor.core.model.RightsStatus
import pianoanchor.core.model.Skill
import pianoanchor.core.model.Track
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.learnerDay
import pianoanchor.engine.session.PassageHistory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class CourseProgressTest {
    private val now = Instant.fromEpochSeconds(1)

    private fun waitClean(passageId: String) =
        passageId to PassageHistory(now, emptySet(), cleanWait = true, firstCleanUnaidedWait = now)

    private val firstPassage = Curriculum.passages.first { Skills.MIDDLE_C.id in it.skills }

    @Test
    fun theCourseIsTheSixtyFourCoreSkillsInMapOrder() {
        val course = CourseProgress.skills(Curriculum)
        assertEquals(64, course.size)
        assertTrue(course.all { it.track == Track.CORE })
        assertEquals(Skills.HAND_SHAPE, course.first())
        assertEquals(Skills.BOTH_HANDS_SONG, course.last())
    }

    @Test
    fun everyCourseSkillHasAPassageForTheUseStep() {
        assertTrue(CourseProgress.skills(Curriculum).all { skill -> Curriculum.passages.any { skill.id in it.skills } })
    }

    @Test
    fun placedSkillsArePassed() {
        val unit0 =
            Curriculum.units
                .first()
                .skills
                .toSet()
        val passed = CourseProgress.passed(Curriculum, emptyMap(), placed = unit0 + "ear-skill-not-in-course")
        assertEquals(
            CourseProgress
                .skills(Curriculum)
                .map { it.id }
                .filter { it in unit0 }
                .toSet(),
            passed,
        )
        assertEquals(Skills.RH_C_POSITION.id, CourseProgress.next(Curriculum, passed)?.id)
    }

    @Test
    fun defaultPlacedIsEmpty() =
        assertEquals(
            CourseProgress.passed(Curriculum, emptyMap(), emptySet()),
            CourseProgress.passed(Curriculum, emptyMap()),
        )

    @Test
    fun noneCleanGivesHandShapeNext() {
        val passed = CourseProgress.passed(Curriculum, emptyMap())
        assertEquals(emptySet(), passed)
        assertEquals(Skills.HAND_SHAPE, CourseProgress.next(Curriculum, passed))
    }

    @Test
    fun middleCCleanGivesHandShapeNextBecauseMapOrderDoesNotSkip() {
        val passed = CourseProgress.passed(Curriculum, mapOf(waitClean(firstPassage.id)))
        assertTrue(Skills.MIDDLE_C.id in passed)
        assertEquals(Skills.HAND_SHAPE, CourseProgress.next(Curriculum, passed))
    }

    @Test
    fun handShapeAndMiddleCCleanGiveBlackKeysNext() {
        val handShape = Curriculum.passages.first { Skills.HAND_SHAPE.id in it.skills }
        val passed = CourseProgress.passed(Curriculum, mapOf(waitClean(handShape.id), waitClean(firstPassage.id)))
        assertEquals(Skills.BLACK_KEY_GROUPS, CourseProgress.next(Curriculum, passed))
    }

    @Test
    fun everyPassageCleanGivesNull() {
        val all = Curriculum.passages.associate { waitClean(it.id) }
        val passed = CourseProgress.passed(Curriculum, all)
        assertEquals(64, passed.size)
        assertNull(CourseProgress.next(Curriculum, passed))
    }

    @Test
    fun aTimedOnlyCleanRunDoesNotPass() {
        val timed = mapOf(firstPassage.id to PassageHistory(now, setOf(60), cleanWait = false))
        assertEquals(emptySet(), CourseProgress.passed(Curriculum, timed))
    }

    @Test
    fun aCleanWaitRunWithAHintDoesNotPass() {
        val aided = mapOf(firstPassage.id to PassageHistory(now, emptySet(), cleanWait = true))
        assertEquals(emptySet(), CourseProgress.passed(Curriculum, aided))
    }

    private val day1 = LocalDate(2026, 11, 20)
    private val day2 = LocalDate(2026, 11, 21)
    private val middleC = Skills.MIDDLE_C.id

    private fun quiz(
        day: LocalDate,
        rating: Rating = Rating.GOOD,
        unaided: Boolean = true,
        skill: String = middleC,
    ) = Review(skill, day, rating, "quiz:1", unaided)

    @Test
    fun passedOnIsTheLearnerDayOfTheEarliestUnaidedCleanRun() {
        val zone = TimeZone.UTC
        val early = Instant.parse("2026-11-20T10:00:00Z")
        val late = Instant.parse("2026-11-22T10:00:00Z")
        val nightOwl = Instant.parse("2026-11-21T01:00:00Z")
        val history =
            mapOf(
                firstPassage.id to PassageHistory(late, emptySet(), true, late),
                Curriculum.passages.first { Skills.HAND_SHAPE.id in it.skills }.id to
                    PassageHistory(nightOwl, emptySet(), true, nightOwl),
            )
        val days = CourseProgress.passedOn(Curriculum, history, zone)
        // 01:00 is still the learner day before.
        assertEquals(day1, days[Skills.HAND_SHAPE.id])
        assertEquals(LocalDate(2026, 11, 22), days[middleC])
        val both = history + (firstPassage.id to PassageHistory(early, emptySet(), true, early))
        assertEquals(day1, CourseProgress.passedOn(Curriculum, both, zone)[middleC])
        val aided = mapOf(firstPassage.id to PassageHistory(now, emptySet(), true))
        assertEquals(emptyMap(), CourseProgress.passedOn(Curriculum, aided, zone))
    }

    @Test
    fun aGoodUnaidedQuizOnThePassDayDoesNotMakeItLearned() {
        assertEquals(emptySet(), CourseProgress.learned(Curriculum, mapOf(middleC to day1), listOf(quiz(day1))))
    }

    @Test
    fun aGoodUnaidedQuizOnALaterDayMakesItLearned() {
        assertEquals(setOf(middleC), CourseProgress.learned(Curriculum, mapOf(middleC to day1), listOf(quiz(day2))))
        assertEquals(
            setOf(middleC),
            CourseProgress.learned(Curriculum, mapOf(middleC to day1), listOf(quiz(day2, Rating.HARD))),
        )
    }

    @Test
    fun anAgainOrAidedQuizDoesNotMakeItLearned() {
        val passed = mapOf(middleC to day1)
        assertEquals(emptySet(), CourseProgress.learned(Curriculum, passed, listOf(quiz(day2, Rating.AGAIN))))
        assertEquals(emptySet(), CourseProgress.learned(Curriculum, passed, listOf(quiz(day2, unaided = false))))
        assertEquals(
            emptySet(),
            CourseProgress.learned(Curriculum, passed, listOf(quiz(day2, skill = Skills.HAND_SHAPE.id))),
        )
    }

    @Test
    fun placedSkillsAreLearnedAndAnUnpassedSkillIsNot() {
        assertEquals(
            setOf(middleC),
            CourseProgress.learned(Curriculum, emptyMap(), emptyList(), setOf(middleC, "ear-x")),
        )
        assertEquals(emptySet(), CourseProgress.learned(Curriculum, emptyMap(), listOf(quiz(day2))))
    }

    @Test
    fun theMoreSongsSkillsAreNeverPassedOrSuggested() {
        val all = Curriculum.passages.associate { waitClean(it.id) }
        assertTrue(CourseProgress.passed(Curriculum, all).none { it.startsWith("more-") })
    }

    private fun passedUpTo(skill: Skill): Map<String, PassageHistory> =
        CourseProgress
            .skills(Curriculum)
            .takeWhile { it != skill }
            .associate { done -> waitClean(Curriculum.passages.first { done.id in it.skills }.id) }

    private fun nextAfter(
        history: Map<String, PassageHistory>,
        pedal: Boolean,
    ) = CourseProgress.next(Curriculum, CourseProgress.passed(Curriculum, history), pedal)?.id

    @Test
    fun withoutAPedalThePedalConceptsAreSkippedForTheLegatoSong() {
        val legatoTaught = passedUpTo(Skills.SUSTAIN_PEDAL)
        assertEquals(Skills.SUSTAIN_PEDAL.id, nextAfter(legatoTaught, pedal = true))
        assertEquals(Skills.LEGATO_SONG.id, nextAfter(legatoTaught, pedal = false))
    }

    @Test
    fun theLegatoSongOpensUnit7WithoutAPedal() {
        val history = passedUpTo(Skills.SUSTAIN_PEDAL) + waitClean("builtin:evening-song")
        assertEquals(Skills.THUMB_UNDER.id, nextAfter(history, pedal = false))
        val passed = CourseProgress.passed(Curriculum, history)
        assertTrue(Skills.LEGATO_SONG.id in passed)
        assertTrue(listOf(Skills.SUSTAIN_PEDAL, Skills.PEDAL_CHANGES, Skills.PEDAL_SONG).none { it.id in passed })
    }

    @Test
    fun aPedalLearnerPassesTheLegatoSongWithAmazingGrace() {
        val history = passedUpTo(Skills.PEDAL_SONG) + waitClean("builtin:amazing-grace")
        assertTrue(Skills.LEGATO_SONG.id in CourseProgress.passed(Curriculum, history))
        assertEquals(Skills.THUMB_UNDER.id, nextAfter(history, pedal = true))
    }

    @Test
    fun thePedalConceptsComeBackFirstOnAPianoWithAPedal() {
        val history =
            passedUpTo(Skills.SUSTAIN_PEDAL) + waitClean("builtin:evening-song") + waitClean("builtin:thumb-under-walk")
        assertEquals(Skills.C_MAJOR_SCALE.id, nextAfter(history, pedal = false))
        assertEquals(Skills.SUSTAIN_PEDAL.id, nextAfter(history, pedal = true))
    }

    @Test
    fun theLegatoSongNeedsLegatoChordsAndThreeFourAndOpensThumbUnder() {
        assertEquals(
            setOf(Skills.LEGATO_TOUCH.id, Skills.G_AND_F_CHORDS.id, Skills.THREE_FOUR_TIME.id),
            Skills.LEGATO_SONG.prerequisites,
        )
        assertEquals(setOf(Skills.RH_C_POSITION.id, Skills.LEGATO_SONG.id), Skills.THUMB_UNDER.prerequisites)
    }

    @Test
    fun theLegatoSongsUsePassageIsEveningSongWithNoPedalMarks() {
        val use = Curriculum.passages.first { Skills.LEGATO_SONG.id in it.skills }
        assertEquals("builtin:evening-song", use.id)
        assertTrue(use.pedal.isEmpty())
        assertEquals(setOf(Skills.LEGATO_SONG.id), use.skills)
        assertEquals(RightsStatus.ORIGINAL, use.rights.status)
        assertTrue(!Curriculum.pedalIsMusic(Skills.LEGATO_SONG.id))
    }

    @Test
    fun pedalDefaultsToTrue() =
        assertEquals(
            Skills.SUSTAIN_PEDAL.id,
            CourseProgress.next(Curriculum, CourseProgress.passed(Curriculum, passedUpTo(Skills.SUSTAIN_PEDAL)))?.id,
        )

    private fun pedalRun(passageId: String) =
        passageId to
            PassageHistory(
                now,
                emptySet(),
                cleanWait = true,
                firstCleanUnaidedWait = now,
                firstCleanUnaidedPedalWait = now,
            )

    private fun pedalFree(passageId: String) =
        passageId to
            PassageHistory(
                now,
                emptySet(),
                cleanWait = true,
                firstCleanUnaidedWait = now,
                firstCleanUnaidedPedalWait = null,
            )

    @Test
    fun aPedalFreeAmazingGracePassesLegatoButNotThePedal() {
        val passed = CourseProgress.passed(Curriculum, mapOf(pedalFree("builtin:amazing-grace")))
        assertTrue(Skills.LEGATO_TOUCH.id in passed)
        assertTrue(Skills.LEGATO_SONG.id in passed)
        assertTrue(Skills.PEDAL_SONG.id !in passed)
        assertTrue(Skills.PEDAL_CHANGES.id !in passed)
    }

    @Test
    fun enoughPressesPassThePedalSkills() {
        val passed = CourseProgress.passed(Curriculum, mapOf(pedalRun("builtin:amazing-grace")))
        assertTrue(listOf(Skills.PEDAL_SONG, Skills.PEDAL_CHANGES, Skills.LEGATO_SONG).all { it.id in passed })
    }

    @Test
    fun ringingChordsNeedsItsPresses() {
        assertTrue(
            Skills.SUSTAIN_PEDAL.id !in CourseProgress.passed(Curriculum, mapOf(pedalFree("builtin:ringing-chords"))),
        )
        assertTrue(
            Skills.SUSTAIN_PEDAL.id in CourseProgress.passed(Curriculum, mapOf(pedalRun("builtin:ringing-chords"))),
        )
    }

    @Test
    fun passedOnUsesThePedalRunsDay() {
        val later = Instant.fromEpochSeconds(2 * SECONDS_PER_DAY)
        val history =
            mapOf(
                "builtin:amazing-grace" to
                    PassageHistory(
                        now,
                        emptySet(),
                        true,
                        firstCleanUnaidedWait = now,
                        firstCleanUnaidedPedalWait = later,
                    ),
            )
        val days = CourseProgress.passedOn(Curriculum, history, TimeZone.UTC)
        assertEquals(learnerDay(later, TimeZone.UTC), days[Skills.PEDAL_SONG.id])
        assertEquals(learnerDay(now, TimeZone.UTC), days[Skills.LEGATO_SONG.id])
        val pedalFreeDays = CourseProgress.passedOn(Curriculum, mapOf(pedalFree("builtin:amazing-grace")), TimeZone.UTC)
        assertNull(pedalFreeDays[Skills.PEDAL_SONG.id])
        assertEquals(learnerDay(now, TimeZone.UTC), pedalFreeDays[Skills.LEGATO_SONG.id])
    }
}

private const val SECONDS_PER_DAY = 86_400L
