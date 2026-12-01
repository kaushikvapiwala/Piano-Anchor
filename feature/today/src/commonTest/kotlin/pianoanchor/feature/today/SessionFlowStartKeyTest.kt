package pianoanchor.feature.today

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.WrongNote
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.engine.session.Card
import pianoanchor.engine.session.Session
import pianoanchor.engine.session.SessionStep
import pianoanchor.testing.FakePiano
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SessionFlowStartKeyTest : SessionFlowFixture() {
    @Test
    fun `a safe Start key advances the between card with pedal control off`() =
        runTest(dispatcher) {
            val key = MidiNote(108)
            settings.update { it.copy(startKey = key.number, pedalControlOn = false) }
            val vm = flow()
            val targets = opened(vm)
            started(vm)
            vm.stepFinished()
            runCurrent()

            piano.press(key)
            runCurrent()
            assertNotNull(vm.state.value.between)
            piano.release(key)
            runCurrent()
            assertNull(vm.state.value.between)
            assertIs<TodayTarget.Practice>(targets.last())
            assertEquals(0, piano.openReaders)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `an unsafe Start key cannot advance the between card`() =
        runTest(dispatcher) {
            val key =
                passage.steps
                    .first()
                    .pitches
                    .first()
            settings.update { it.copy(startKey = key.number, pedalControlOn = false) }
            val vm = flow()
            started(vm)
            vm.stepFinished()
            runCurrent()

            piano.press(key)
            piano.release(key)
            runCurrent()
            assertNotNull(vm.state.value.between)
            vm.exit()
            runCurrent()
        }

    @Test
    fun `the Start key stays off before a timed step that offers any-key Tap`() =
        runTest(dispatcher) {
            val key = MidiNote(108)
            settings.update { it.copy(startKey = key.number, pedalControlOn = false) }
            val vm = flow()
            val uneven =
                passage.copy(
                    id = "test:uneven",
                    steps = NoteText.parse("C4q rq D4h", passage.timeSignature),
                )
            val timed = song.copy(passage = uneven, rung = TempoRung.P70)
            vm.start(session.copy(cards = listOf(lesson, timed)), emptySet())
            runCurrent()
            vm.stepFinished()
            runCurrent()

            piano.press(key)
            piano.release(key)
            runCurrent()
            assertNotNull(vm.state.value.between)
            vm.exit()
            runCurrent()
        }
}
