package pianoanchor.engine.session

import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.Skill
import pianoanchor.core.model.SkillGraph
import pianoanchor.core.model.Track
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SessionComposerTest : SessionComposerFixture() {
    @Test
    fun theColdOpenNeverRepeatsTheLessonsPassage() {
        // Middle C is due but has no clean wait-mode run, so it is also the lesson; its only playable passage is the
        // lesson's, so there is no cold open rather than the same passage twice.
        val plan = DailyPlan(listOf(state(Skills.MIDDLE_C, learned = true)), emptyList())
        val cards = compose(plan, coursePassedBefore(Skills.MIDDLE_C)).cards
        assertEquals(Skills.MIDDLE_C, cards.filterIsInstance<Card.Lesson>().single().skill)
        assertTrue(cards.none { it is Card.ColdOpen })
    }

    @Test
    fun coldOpenIsTheLowestRetrievabilityDueSkill() {
        val plan = DailyPlan(listOf(state(Skills.HIGH_AND_LOW), state(Skills.MIDDLE_C)), emptyList())
        val session = compose(plan)
        val cold = assertIs<Card.ColdOpen>(session.cards.first())
        assertEquals(Skills.HIGH_AND_LOW, cold.skill)
        assertEquals(listOf(state(Skills.MIDDLE_C)), session.moreDue)
    }

    @Test
    fun coldOpenPassageIsTheLeastRecentlyPlayed() {
        val plan = DailyPlan(listOf(state(Skills.BLACK_KEY_GROUPS)), emptyList())
        val up = passage("twos-and-threes")
        val down = passage("twos-and-threes-down")
        val which = passage("which-c-is-middle")
        val history = mapOf(up.id to played(100), down.id to played(75), which.id to played(50))
        val cold = assertIs<Card.ColdOpen>(compose(plan, history).cards.first())
        assertEquals(which, cold.passage)
        assertEquals(Instant.parse("2026-11-15T08:00:50Z"), cold.lastPlayed)
        // Never played beats played; a tie goes to curriculum order.
        val someUnplayed = mapOf(down.id to played(75), which.id to played(50))
        assertEquals(up, assertIs<Card.ColdOpen>(compose(plan, someUnplayed).cards.first()).passage)
        assertEquals(RunMode.PRACTICE, assertIs<Card.ColdOpen>(compose(plan).cards.first()).mode)
    }

    @Test
    fun coldOpenRungIsTheHighestCleanRung() {
        val plan = DailyPlan(listOf(state(Skills.MIDDLE_C)), emptyList())
        val march = passage("middle-c-march")
        val clean = played(1, TempoRung.P60.bpm(march)!!, TempoRung.P85.bpm(march)!!, 1)
        val cold =
            assertIs<Card.ColdOpen>(
                compose(
                    plan,
                    mapOf(
                        march.id to clean,
                        passage("which-c-is-middle").id to played(2),
                    ),
                ).cards.first(),
            )
        assertEquals(TempoRung.P85, cold.rung)
        assertEquals(TempoRung.WAIT, assertIs<Card.ColdOpen>(compose(plan).cards.first()).rung)
    }

    @Test
    fun coldOpenIsPerformAtATimedRungAndPracticeAtWait() {
        val plan = DailyPlan(listOf(state(Skills.MIDDLE_C)), emptyList())
        val march = passage("middle-c-march")
        val history =
            mapOf(
                march.id to played(1, TempoRung.P60.bpm(march)!!),
                passage("which-c-is-middle").id to played(2),
            )
        val timed = assertIs<Card.ColdOpen>(compose(plan, history).cards.first())
        assertEquals(march, timed.passage)
        assertEquals(RunMode.PERFORM, timed.mode)
        assertEquals(RunMode.PRACTICE, assertIs<Card.ColdOpen>(compose(plan).cards.first()).mode)
    }

    @Test
    fun coldOpenStaysWithPassagesWhoseSkillsAreAllLearned() {
        val half = passage("half-and-quarter")
        val plan = DailyPlan(listOf(state(Skills.QUARTER_AND_HALF, learned = true)), emptyList())
        // hot-cross-buns also lists quarter-and-half and was never played, but it needs unit 1 skills.
        val cold = assertIs<Card.ColdOpen>(compose(plan, mapOf(half.id to played(1))).cards.first())
        assertEquals(half, cold.passage)

        val melody = DailyPlan(listOf(state(Skills.MELODY_AND_CHORDS, learned = true)), emptyList())
        val seen = listOf("hold-and-sing", "lightly-row-with-chords", "ode-to-joy-with-chords")
        val history = seen.mapIndexed { i, id -> passage(id).id to played(10L + i) }.toMap()
        val chosen = assertIs<Card.ColdOpen>(compose(melody, history).cards.first()).passage
        // The Saints (needs more-inversions) was never played, yet the least recent learned-only passage wins.
        assertEquals(passage("hold-and-sing"), chosen)
    }

    @Test
    fun lessonNamesItsPrerequisites() {
        val plan = DailyPlan(emptyList(), emptyList())
        val lesson =
            assertIs<Card.Lesson>(compose(plan, coursePassedBefore(Skills.FINGER_NUMBER_TUNES)).cards.first())
        assertEquals(Skills.FINGER_NUMBER_TUNES, lesson.skill)
        assertEquals(setOf(Skills.STEPS_AND_SKIPS.id), lesson.unlockedBy.map { it.id }.toSet())
        assertEquals(TempoRung.WAIT, lesson.rung)
        assertEquals(RunMode.PRACTICE, lesson.mode)
        assertEquals(
            Curriculum.units
                .flatMap {
                    it.passages
                }.first { Skills.FINGER_NUMBER_TUNES.id in it.skills },
            lesson.passage,
        )
    }

    @Test
    fun theLessonIsTheFirstUnpassedCourseSkillWhateverThePlanSays() {
        val plan = DailyPlan(emptyList(), listOf(Skills.HIGH_AND_LOW))
        assertEquals(Skills.HAND_SHAPE, assertIs<Card.Lesson>(compose(plan).cards.first()).skill)
        // A clean wait run of a later concept doesn't skip the first unpassed one (map order).
        val middleC = Curriculum.passages.first { Skills.MIDDLE_C.id in it.skills }
        val later = mapOf(middleC.id to unaidedClean)
        assertEquals(Skills.HAND_SHAPE, assertIs<Card.Lesson>(compose(plan, later).cards.first()).skill)
        // A clean timed run alone doesn't pass the concept.
        val handShape = Curriculum.passages.first { Skills.HAND_SHAPE.id in it.skills }
        val timed = mapOf(handShape.id to PassageHistory(null, setOf(TempoRung.P100.bpm(handShape)!!)))
        assertEquals(Skills.HAND_SHAPE, assertIs<Card.Lesson>(compose(plan, timed).cards.first()).skill)
    }

    @Test
    fun noLessonCardWhenEveryCourseSkillIsPassed() {
        val plan = DailyPlan(emptyList(), listOf(Skills.HIGH_AND_LOW))
        val session = compose(plan, everyUnitClean)
        assertEquals(0, session.cards.count { it is Card.Lesson })
        assertEquals(0, session.lessonMinutes)
    }

    @Test
    fun noLearnedSkillMeansNoSong() {
        val session = compose(DailyPlan(emptyList(), listOf(Skills.BLACK_KEY_GROUPS)), learned = emptySet())
        assertNull(songOf(session))
        assertEquals(1, session.cards.size)
    }

    @Test
    fun aCleanWaitRunMovesTheSongToTheFirstTimedRung() {
        val plan = DailyPlan(emptyList(), emptyList())
        val learned =
            learnedWithPrerequisites(DailyPlan(listOf(state(Skills.FINGER_NUMBER_TUNES, learned = true)), emptyList()))
        val passed = coursePassedBefore(Skills.SHARPS_AND_FLATS)
        val first = songOf(compose(plan, passed, learned = learned))!!
        val history = passed + (first.passage.id to unaidedClean)
        assertEquals(TempoRung.P60, songOf(compose(plan, history, learned = learned))?.rung)
    }

    @Test
    fun minutesSumToTheBudget() {
        val plan =
            DailyPlan(
                listOf(state(Skills.MIDDLE_C), state(Skills.FINGER_NUMBER_TUNES, learned = true)),
                listOf(Skills.HIGH_AND_LOW),
            )
        val twenty = compose(plan, songTaught)
        assertEquals(listOf(5, 8, 7), listOf(twenty.reviewMinutes, twenty.lessonMinutes, twenty.songMinutes))
        assertEquals(listOf(5, 8, 7), twenty.cards.map { it.minutes })
        for (budget in DailyBudget.entries) {
            val s = compose(plan, songTaught, budget = budget)
            assertEquals(budget.minutes, s.reviewMinutes + s.lessonMinutes + s.songMinutes + s.earMinutes)
        }
        val fifteen = compose(plan, songTaught, budget = DailyBudget.MIN_15)
        assertEquals(listOf(4, 6, 5), listOf(fifteen.reviewMinutes, fifteen.lessonMinutes, fifteen.songMinutes))
    }

    @Test
    fun missingCardSharesItsMinutes() {
        val plan = DailyPlan(listOf(state(Skills.MIDDLE_C)), emptyList())
        val session = compose(plan, everyUnitClean)
        assertEquals(1, session.cards.size)
        assertEquals(DailyBudget.MIN_20.minutes, session.reviewMinutes)
        assertEquals(0, session.lessonMinutes)
        assertEquals(0, session.songMinutes)
        val noSong = compose(DailyPlan(listOf(state(Skills.MIDDLE_C)), listOf(Skills.HIGH_AND_LOW)))
        // Review 0.20 : lesson 0.35 of 20 minutes.
        assertEquals(listOf(7, 13), listOf(noSong.reviewMinutes, noSong.lessonMinutes))
    }

    @Test
    fun nothingDueGivesNoColdOpen() {
        val session = compose(DailyPlan(emptyList(), listOf(Skills.BLACK_KEY_GROUPS)))
        assertEquals(1, session.cards.count { it is Card.Lesson })
        assertEquals(0, session.cards.count { it is Card.ColdOpen })
        assertEquals(0, session.reviewMinutes)
    }

    @Test
    fun everythingCleanGivesNoSong() {
        val session =
            compose(DailyPlan(listOf(state(Skills.FINGER_NUMBER_TUNES, learned = true)), emptyList()), everyUnitClean)
        assertEquals(0, session.cards.count { it is Card.Song })
    }

    @Test
    fun anEmptyPlanGivesNoCards() {
        val session = compose(DailyPlan(emptyList(), emptyList()), everyUnitClean)
        assertEquals(emptyList(), session.cards)
        assertEquals(0, session.reviewMinutes + session.lessonMinutes + session.songMinutes)
        assertNull(session.cards.firstOrNull())
    }

    @Test
    fun skillsWithoutPassagesOrUnknownToTheCurriculumAreSkipped() {
        val orphan = Skill("orphan", "Orphan", emptySet())
        val unknownLearned = state(orphan, learned = true)
        val plan = DailyPlan(listOf(unknownLearned, state(Skills.HANDS_TOGETHER_HELD, learned = true)), emptyList())
        val cold = assertIs<Card.ColdOpen>(compose(plan).cards.first())
        assertEquals(Skills.HANDS_TOGETHER_HELD, cold.skill)
        assertEquals(listOf(unknownLearned), compose(plan).moreDue)
    }

    @Test
    fun aNewSkillWithoutPassagesGivesNoLessonAndAnUnplayableDueSkillGivesNoColdOpen() {
        val orphan = Skill("orphan", "Orphan", emptySet())
        val session = compose(DailyPlan(listOf(state(orphan)), listOf(orphan)), everyUnitClean)
        assertEquals(emptyList(), session.cards)
        assertEquals(listOf(state(orphan)), session.moreDue)
    }

    private val earA = Skill("ear-a", "Ear A", emptySet(), Track.EAR)
    private val earB = Skill("ear-b", "Ear B", emptySet(), Track.EAR)
    private val earC = Skill("ear-c", "Ear C", emptySet(), Track.EAR)
    private val withEar = SkillGraph(noQuizzes.skills + listOf(earA, earB, earC))

    private fun composeEar(
        plan: DailyPlan,
        budget: DailyBudget = DailyBudget.MIN_20,
        history: Map<String, PassageHistory> = emptyMap(),
        sightLevel: Int = 0,
        sightDoneToday: Boolean = false,
    ) = SessionComposer.compose(
        plan,
        Curriculum,
        budget,
        history,
        learnedWithPrerequisites(plan),
        day,
        withEar,
        sightLevel = sightLevel,
        sightDoneToday = sightDoneToday,
    )

    @Test
    fun `ear skills never become the cold open or lesson`() {
        val plan = DailyPlan(listOf(state(earA), state(Skills.MIDDLE_C)), listOf(earB, Skills.HIGH_AND_LOW))
        val session = composeEar(plan)
        assertEquals(Skills.MIDDLE_C, assertIs<Card.ColdOpen>(session.cards.first()).skill)
        assertEquals(
            Skills.HAND_SHAPE,
            session.cards
                .filterIsInstance<Card.Lesson>()
                .single()
                .skill,
        )
        assertEquals(emptyList(), session.moreDue)
        val onlyEar = composeEar(DailyPlan(listOf(state(earA)), listOf(earB)), history = everyUnitClean)
        assertEquals(listOf<Class<*>>(Card.Ear::class.java), onlyEar.cards.map { it::class.java })
    }

    @Test
    fun `ear card lists due then new ear skills`() {
        val plan = DailyPlan(listOf(state(earB), state(earA)), listOf(earC))
        val ear = assertIs<Card.Ear>(composeEar(plan).cards.last())
        assertEquals(listOf(earB, earA, earC), ear.skills)
    }

    @Test
    fun `ear card count follows its minutes`() {
        val plan = DailyPlan(listOf(state(earA)), listOf(earB, earC))
        // 20 minutes with only the ear card (the course is done): it takes everything, so all three fit.
        assertEquals(3, assertIs<Card.Ear>(composeEar(plan, history = everyUnitClean).cards.single()).skills.size)
        // With a review and a lesson too, 15% of 20 minutes is 3 minutes at 1 per skill.
        val busy = DailyPlan(listOf(state(Skills.MIDDLE_C), state(earA)), listOf(Skills.HIGH_AND_LOW, earB, earC))
        val session = composeEar(busy, DailyBudget.MIN_15)
        val ear = session.cards.filterIsInstance<Card.Ear>().single()
        assertEquals(session.earMinutes, ear.minutes)
        assertEquals(maxOf(1, ear.minutes / Tunables.EAR_MINUTES_PER_SKILL), ear.skills.size)
        // Never fewer than one skill, even when its minutes round to zero.
        val tiny = composeEar(busy, DailyBudget.entries.minBy { it.minutes })
        assertEquals(
            1,
            tiny.cards
                .filterIsInstance<Card.Ear>()
                .single()
                .skills.size
                .coerceAtMost(1),
        )
    }

    @Test
    fun `no ear skills gives no ear card and shares its minutes`() {
        val plan = DailyPlan(listOf(state(Skills.MIDDLE_C)), listOf(Skills.HIGH_AND_LOW))
        val session = compose(plan, everyUnitClean)
        assertEquals(0, session.cards.count { it is Card.Ear })
        assertEquals(0, session.earMinutes)
        assertEquals(DailyBudget.MIN_20.minutes, session.reviewMinutes + session.lessonMinutes)
    }

    @Test
    fun `minutes sum to the budget with four shares`() {
        val plan =
            DailyPlan(
                listOf(state(Skills.MIDDLE_C), state(Skills.FINGER_NUMBER_TUNES, learned = true), state(earA)),
                listOf(Skills.HIGH_AND_LOW),
            )
        for (budget in DailyBudget.entries) {
            val s = composeEar(plan, budget, songTaught)
            assertEquals(budget.minutes, s.reviewMinutes + s.lessonMinutes + s.songMinutes + s.earMinutes)
            assertEquals(true, s.earMinutes > 0)
        }
        val twenty = composeEar(plan, history = songTaught)
        assertEquals(
            listOf(4, 7, 6, 3),
            listOf(twenty.reviewMinutes, twenty.lessonMinutes, twenty.songMinutes, twenty.earMinutes),
        )
    }

    private fun quizSkills(card: Card.Quizzes) = card.quizzes.map { it.skillId }

    @Test
    fun `the three most overdue quizzable due skills become the first card`() {
        val plan =
            DailyPlan(
                listOf(
                    state(Skills.MIDDLE_C),
                    state(Skills.HIGH_AND_LOW),
                    state(Skills.STEADY_BEAT),
                    state(Skills.WHITE_KEY_NAMES),
                ),
                emptyList(),
            )
        val session = composeWithQuizzes(plan)
        val quizzes = assertIs<Card.Quizzes>(session.cards.first())
        assertEquals(
            listOf(Skills.MIDDLE_C.id, Skills.HIGH_AND_LOW.id, Skills.STEADY_BEAT.id),
            quizSkills(quizzes),
        )
        assertEquals(1, quizzes.minutes)
        // The fourth is left for the cold open; the quizzed ones are not repeated by it.
        assertEquals(Skills.WHITE_KEY_NAMES, assertIs<Card.ColdOpen>(session.cards[1]).skill)
        assertEquals(emptyList(), session.moreDue)
    }

    @Test
    fun `a day's quiz is stable`() {
        val plan = DailyPlan(listOf(state(Skills.WHITE_KEY_NAMES)), emptyList())
        assertEquals(composeWithQuizzes(plan).cards.first(), composeWithQuizzes(plan).cards.first())
    }

    @Test
    fun `quizzes already done today count against the daily cap`() {
        val plan =
            DailyPlan(
                listOf(state(Skills.MIDDLE_C), state(Skills.HIGH_AND_LOW), state(Skills.STEADY_BEAT)),
                emptyList(),
            )
        val one = assertIs<Card.Quizzes>(composeWithQuizzes(plan, quizzesDone = 2).cards.first())
        assertEquals(listOf(Skills.MIDDLE_C.id), quizSkills(one))
        assertTrue(composeWithQuizzes(plan, quizzesDone = 3).cards.none { it is Card.Quizzes })
        assertTrue(composeWithQuizzes(plan, quizzesDone = 5).cards.none { it is Card.Quizzes })
    }

    @Test
    fun `a due passage skill still gets the cold open and no quizzes card`() {
        val plan = DailyPlan(listOf(state(Skills.HANDS_TOGETHER_HELD, learned = true)), emptyList())
        val session = composeWithQuizzes(plan)
        assertEquals(Skills.HANDS_TOGETHER_HELD, assertIs<Card.ColdOpen>(session.cards.first()).skill)
        assertTrue(session.cards.none { it is Card.Quizzes })
    }

    @Test
    fun `quiz minutes round up and are part of the review segment`() {
        val plan =
            DailyPlan(
                listOf(
                    state(Skills.MIDDLE_C),
                    state(Skills.HIGH_AND_LOW),
                    state(Skills.STEADY_BEAT),
                    state(Skills.HANDS_TOGETHER_HELD, learned = true),
                ),
                listOf(Skills.BLACK_KEY_GROUPS),
            )
        val session = composeWithQuizzes(plan, budget = DailyBudget.MIN_20)
        val quizzes = assertIs<Card.Quizzes>(session.cards.first())
        assertEquals(
            (Tunables.QUIZ_MAX_PER_DAY * Tunables.QUIZ_SECONDS + 59) / 60,
            quizzes.minutes,
        )
        assertEquals(
            DailyBudget.MIN_20.minutes,
            session.reviewMinutes + session.lessonMinutes + session.songMinutes + session.earMinutes,
        )
        assertEquals(
            session.reviewMinutes,
            quizzes.minutes + session.cards.filterIsInstance<Card.ColdOpen>().sumOf { it.minutes },
        )
    }

    @Test
    fun `ear skills and unknown skills get no quizzes`() {
        val plan = DailyPlan(listOf(state(earA), state(Skill("orphan", "Orphan", emptySet()))), emptyList())
        assertTrue(composeEar(plan).cards.none { it is Card.Quizzes })
    }

    private val fivePlan =
        DailyPlan(
            listOf(state(Skills.MIDDLE_C), state(Skills.FINGER_NUMBER_TUNES, learned = true), state(earA)),
            listOf(Skills.HIGH_AND_LOW),
        )

    private fun sightOf(session: Session) = session.cards.filterIsInstance<Card.SightReading>().singleOrNull()

    @Test
    fun sightCardWhenLevelOpenAndNotDone() {
        val card = assertNotNull(sightOf(composeEar(fivePlan, sightLevel = 3)))
        assertEquals(3, card.level)
        assertEquals(SightReadingGenerator.passage(3, day.toEpochDays()), card.passage)
        assertEquals(TempoRung.WAIT, card.rung)
        assertEquals(RunMode.PRACTICE, card.mode)
    }

    @Test
    fun noSightCardWhenClosed() {
        assertNull(sightOf(composeEar(fivePlan, sightLevel = 0)))
    }

    @Test
    fun noSightCardWhenDoneToday() {
        assertNull(sightOf(composeEar(fivePlan, sightLevel = 2, sightDoneToday = true)))
    }

    @Test
    fun sightCardComesAfterSong() {
        val kinds = composeEar(fivePlan, history = songTaught, sightLevel = 1).cards.map { it::class }
        assertEquals(
            listOf(
                Card.ColdOpen::class,
                Card.Lesson::class,
                Card.Song::class,
                Card.SightReading::class,
                Card.Ear::class,
            ),
            kinds,
        )
    }

    @Test
    fun sharesWithAllFiveCards() {
        val session = composeEar(fivePlan, history = songTaught, sightLevel = 1)
        // 20 minutes at 0.18 : 0.32 : 0.27 : 0.10 : 0.13 is 3.6 : 6.4 : 5.4 : 2.0 : 2.6; the two spare minutes go to
        // the largest remainders, the ear's (.6) and the review's (.6).
        assertEquals(
            listOf(4, 6, 5, 2, 3),
            listOf(
                session.reviewMinutes,
                session.lessonMinutes,
                session.songMinutes,
                session.sightMinutes,
                session.earMinutes,
            ),
        )
        assertEquals(listOf(4, 6, 5, 2, 3), session.cards.map { it.minutes })
    }

    @Test
    fun missingSightShareRedistributes() {
        val session = composeEar(fivePlan, history = songTaught)
        assertEquals(0, session.sightMinutes)
        assertEquals(
            DailyBudget.MIN_20.minutes,
            session.reviewMinutes + session.lessonMinutes + session.songMinutes + session.earMinutes,
        )
        assertEquals(listOf(4, 7, 6, 3), session.cards.map { it.minutes })
    }
}
