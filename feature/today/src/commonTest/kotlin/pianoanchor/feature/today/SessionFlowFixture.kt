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
abstract class SessionFlowFixture : TodayViewModelFixture() {
    protected val passage = checkNotNull(Curriculum.passage("builtin:middle-c-march"))
    protected val lesson = Card.Lesson(passage, TempoRung.WAIT, 5, Skills.HAND_SHAPE, emptyList())
    protected val song = Card.Song(passage, TempoRung.WAIT, 6)
    protected val ear = Card.Ear(emptyList(), 2)
    protected val session = Session(listOf(lesson, song, ear), 0, 5, 6, 2, emptyList())

    protected fun TestScope.flow(stored: SessionProgress = progress): SessionFlowViewModel {
        autoConnect.start(backgroundScope)
        runCurrent()
        return SessionFlowViewModel(
            LearnerModel(Curriculum.graph, learnerRepository),
            settings,
            attempts,
            piano,
            autoConnect,
            clock,
            TimeZone.UTC,
            stored,
        ).also { runCurrent() }
    }

    protected fun TestScope.opened(vm: SessionFlowViewModel): MutableList<TodayTarget> {
        val targets = mutableListOf<TodayTarget>()
        backgroundScope.launch(dispatcher) { vm.opens.collect { targets += it } }
        runCurrent()
        return targets
    }

    protected fun TestScope.tapPedal() {
        piano.play(byteArrayOf(0xB0.toByte(), 64, 127))
        piano.play(byteArrayOf(0xB0.toByte(), 64, 0))
        runCurrent()
    }

    protected fun TestScope.started(
        vm: SessionFlowViewModel,
        skipped: Set<Int> = emptySet(),
    ) {
        vm.start(session, skipped)
        runCurrent()
    }
}
