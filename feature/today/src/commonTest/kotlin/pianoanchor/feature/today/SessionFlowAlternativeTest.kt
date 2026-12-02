package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.Passage
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.Session
import pianoanchor.engine.session.SessionStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Or play": the second taught song offered between the steps. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionFlowAlternativeTest : SessionFlowFixture() {
    private val hot = checkNotNull(Curriculum.passage("builtin:hot-cross-buns"))
    private val mary = checkNotNull(Curriculum.passage("builtin:mary-had-a-little-lamb"))

    private fun songWithAlternative(other: Passage = mary) =
        Card.Song(hot, TempoRung.WAIT, 8, alternative = Card.Song(other, TempoRung.P60, 8))

    private fun TestScope.betweenLessonAnd(
        vm: SessionFlowViewModel,
        song: Card.Song,
    ) {
        vm.start(Session(listOf(lesson, song), 0, 5, 8, 0, emptyList()), emptySet())
        runCurrent()
        vm.stepFinished()
        runCurrent()
    }

    @Test
    fun `Or play swaps the song and its play-along and starts it`() =
        runTest(dispatcher) {
            val song = songWithAlternative()
            val alternative = checkNotNull(song.alternative)
            val vm = flow()
            val targets = opened(vm)
            betweenLessonAnd(vm, song)

            vm.playAlternative()
            runCurrent()

            val steps = vm.state.value.steps
            assertEquals(
                listOf(SessionStep.Practise(alternative, 4), SessionStep.PlayAlong(alternative, 4)),
                steps.drop(1),
            )
            assertEquals(listOf("song:${mary.id}", "along:${mary.id}"), steps.drop(1).map { it.key() })
            assertNull(vm.state.value.between)
            assertEquals(mary.id, assertIs<TodayTarget.Practice>(targets.last()).passageId)
            assertEquals(TempoRung.P60, assertIs<TodayTarget.Practice>(targets.last()).rung)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `an alternative without chords drops the play-along`() =
        runTest(dispatcher) {
            val vm = flow()
            betweenLessonAnd(vm, songWithAlternative(passage))

            vm.playAlternative()
            runCurrent()

            assertEquals(2, vm.state.value.steps.size)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `an alternative with chords adds the play-along the song did not have`() =
        runTest(dispatcher) {
            val vm = flow()
            val song = Card.Song(passage, TempoRung.WAIT, 8, alternative = Card.Song(mary, TempoRung.P60, 8))
            betweenLessonAnd(vm, song)

            vm.playAlternative()
            runCurrent()

            assertEquals(
                listOf("song:${mary.id}", "along:${mary.id}"),
                vm.state.value.steps
                    .drop(1)
                    .map { it.key() },
            )
            assertEquals(
                8,
                vm.state.value.steps
                    .drop(1)
                    .sumOf { it.minutes },
            )
            vm.exit()
            runCurrent()
        }

    @Test
    fun `Or play is ignored before the play-along step`() =
        runTest(dispatcher) {
            val vm = flow()
            val targets = opened(vm)
            betweenLessonAnd(vm, songWithAlternative())
            vm.goNow()
            runCurrent()
            vm.stepFinished()
            runCurrent()
            val before = vm.state.value

            assertIs<SessionStep.PlayAlong>(assertNotNull(before.between).next)
            vm.playAlternative()
            runCurrent()

            assertEquals(before, vm.state.value)
            assertEquals(hot.id, assertIs<TodayTarget.Practice>(targets.last()).passageId)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `Or play does nothing without an alternative or a between card`() =
        runTest(dispatcher) {
            val vm = flow()
            vm.playAlternative()
            betweenLessonAnd(vm, Card.Song(hot, TempoRung.WAIT, 8))
            vm.playAlternative()
            runCurrent()

            assertEquals(hot.id, assertNotNull(vm.state.value.between).next.card.let { (it as Card.Song).passage.id })
            vm.exit()
            runCurrent()
        }

    @Test
    fun `Or play does nothing when the next step is not a song`() =
        runTest(dispatcher) {
            val vm = flow()
            started(vm)
            vm.stepFinished()
            runCurrent()
            vm.skipStep()
            vm.playAlternative()
            runCurrent()

            assertEquals(2, vm.state.value.steps.size)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `a pedal tap keeps the default`() =
        runTest(dispatcher) {
            val vm = flow()
            val targets = opened(vm)
            betweenLessonAnd(vm, songWithAlternative())

            tapPedal()

            assertEquals(hot.id, assertIs<TodayTarget.Practice>(targets.last()).passageId)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `Or play offers and swaps when a song opens the session`() =
        runTest(dispatcher) {
            val song = songWithAlternative()
            val alternative = checkNotNull(song.alternative)
            val vm = flow()
            val targets = opened(vm)

            vm.start(Session(listOf(song), 0, 0, 8, 0, emptyList()), emptySet())
            runCurrent()

            assertTrue(targets.isEmpty())
            assertEquals(-1, vm.state.value.current)
            assertEquals(SessionStep.Practise(song, 4), assertNotNull(vm.state.value.between).next)

            vm.playAlternative()
            runCurrent()

            assertEquals(
                listOf(SessionStep.Practise(alternative, 4), SessionStep.PlayAlong(alternative, 4)),
                vm.state.value.steps,
            )
            assertEquals(0, vm.state.value.current)
            assertNull(vm.state.value.between)
            assertEquals(mary.id, assertIs<TodayTarget.Practice>(targets.single()).passageId)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `opening with a song keeps the default when go now runs`() =
        runTest(dispatcher) {
            val song = songWithAlternative()
            val vm = flow()
            val targets = opened(vm)

            vm.start(Session(listOf(song), 0, 0, 8, 0, emptyList()), emptySet())
            runCurrent()
            vm.goNow()
            runCurrent()

            assertEquals(0, vm.state.value.current)
            assertNull(vm.state.value.between)
            assertEquals(hot.id, assertIs<TodayTarget.Practice>(targets.single()).passageId)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `opening with a song without an alternative or without a piano starts right away`() =
        runTest(dispatcher) {
            val vm = flow()
            val targets = opened(vm)

            vm.start(Session(listOf(Card.Song(hot, TempoRung.WAIT, 8)), 0, 0, 8, 0, emptyList()), emptySet())
            runCurrent()

            assertNull(vm.state.value.between)
            assertEquals(hot.id, assertIs<TodayTarget.Practice>(targets.single()).passageId)
            vm.exit()
            runCurrent()

            piano.unplug()
            val noPiano = flow()
            val noPianoTargets = opened(noPiano)
            noPiano.start(Session(listOf(songWithAlternative()), 0, 0, 8, 0, emptyList()), emptySet())
            runCurrent()

            assertNull(noPiano.state.value.between)
            assertEquals(listOf<TodayTarget>(TodayTarget.Pianos), noPianoTargets)
            noPiano.exit()
            runCurrent()
        }
}
