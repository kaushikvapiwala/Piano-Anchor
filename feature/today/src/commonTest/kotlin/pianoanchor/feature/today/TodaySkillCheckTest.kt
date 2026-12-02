package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Band
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.lesson.SkillChecks
import pianoanchor.engine.lesson.skillCheckAttempts
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.SessionRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TodaySkillCheckTest : TodayViewModelFixture() {
    private val restSkill = Skills.GRAND_STAFF_TURNS_RESTS.id

    private fun firstCard(vm: TodayViewModel) = assertNotNull(vm.state.value.session).cards.first()

    private suspend fun takeCheck(
        id: String,
        hour: String,
    ) = playedOn(
        "2026-11-18",
        id,
        Band.GOOD,
        tempoBpm = 60,
        passageId = SkillChecks.idOf(restSkill, "2026-11-18"),
        hour = hour,
    )

    @Test
    fun `a due check adds the warm-up card first`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            val vm = viewModel()

            val check = assertIs<Card.SkillCheck>(firstCard(vm))
            assertEquals(restSkill, check.skillId)
            assertEquals(SkillCheckGenerator.passage(restSkill, today), check.passage)
            assertEquals(
                TodayTarget.Practice(piano.device, check.passage.id, TempoRung.P70, RunMode.PERFORM, check = true),
                targetOf(check, piano.device),
            )
        }

    @Test
    fun `no card on the day it was passed`() =
        runTest(dispatcher) {
            Curriculum.passages.forEachIndexed { i, passage ->
                playedOn("2026-11-18", "tick-$i", Band.CLEAN, null, passage.id, pedalPresses = passage.pedal.size)
            }
            val vm = viewModel()

            assertTrue(assertNotNull(vm.state.value.session).cards.none { it is Card.SkillCheck })
        }

    @Test
    fun `the left-hand check follows after the two rest takes are used`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            takeCheck("check-1", "09")
            assertIs<Card.SkillCheck>(firstCard(viewModel()))
            takeCheck("check-2", "10")

            val check = assertIs<Card.SkillCheck>(firstCard(viewModel()))
            val hands = Skills.HANDS_TOGETHER_HELD.id
            assertEquals(hands, check.skillId)
            assertEquals(SkillCheckGenerator.passage(hands, today), check.passage)
        }

    @Test
    fun `the left-hand check follows once the rest skill is transferred`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            playedOn(
                "2026-11-12",
                "clean-check",
                Band.CLEAN,
                tempoBpm = 60,
                passageId = SkillChecks.idOf(restSkill, "2026-11-12"),
            )

            val check = assertIs<Card.SkillCheck>(firstCard(viewModel()))
            val hands = Skills.HANDS_TOGETHER_HELD.id
            assertEquals(hands, check.skillId)
            assertEquals(SkillCheckGenerator.passage(hands, today), check.passage)
        }

    @Test
    fun `skip changes nothing`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            val vm = viewModel()
            val session = assertNotNull(vm.state.value.session)

            val steps = SessionRunner.steps(session, setOf(0))

            assertTrue(steps.none { it.card is Card.SkillCheck })
            assertTrue(attempts.skillCheckAttempts().isEmpty())
            vm.refresh()
            runCurrent()
            assertIs<Card.SkillCheck>(firstCard(vm))
        }

    @Test
    fun `c arpeggio and key of D follow once earlier checkable skills are transferred`() =
        runTest(dispatcher) {
            passTheWholeCourse()
            val earlier =
                listOf(
                    Skills.GRAND_STAFF_TURNS_RESTS.id,
                    Skills.HANDS_TOGETHER_HELD.id,
                    Skills.G_AND_F_CHORDS.id,
                    Skills.HIGH_LEDGER_NOTES.id,
                    Skills.CHORD_SYMBOLS.id,
                )
            earlier.forEachIndexed { index, skill ->
                playedOn(
                    "2026-11-12",
                    "clean-$index",
                    Band.CLEAN,
                    tempoBpm = 60,
                    passageId = SkillChecks.idOf(skill, "2026-11-12"),
                )
            }

            val arpeggioCheck = assertIs<Card.SkillCheck>(firstCard(viewModel()))
            assertEquals(Skills.C_ARPEGGIO.id, arpeggioCheck.skillId)
            assertEquals(SkillCheckGenerator.passage(Skills.C_ARPEGGIO.id, today), arpeggioCheck.passage)

            playedOn(
                "2026-11-12",
                "clean-arpeggio",
                Band.CLEAN,
                tempoBpm = 60,
                passageId = SkillChecks.idOf(Skills.C_ARPEGGIO.id, "2026-11-12"),
            )

            val keyOfDCheck = assertIs<Card.SkillCheck>(firstCard(viewModel()))
            assertEquals(Skills.KEY_OF_D.id, keyOfDCheck.skillId)
            assertEquals(SkillCheckGenerator.passage(Skills.KEY_OF_D.id, today), keyOfDCheck.passage)
        }
}
