package pianoanchor.feature.lesson

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.LessonStep
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.TryCheck
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeTone
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val PROBE_MS = 100L
private val TRY_NOTES = listOf(60, 62, 64, 65, 67)

/** A dropped piano pauses the Try, not the learner's place (`docs/protocols/ble-midi.md`, "Resume after a drop"). */
@OptIn(ExperimentalCoroutinesApi::class)
class LessonViewModelRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano().apply { inputOnly = true }
    private val settings = FakeSettingsRepository()
    private val learnerRepository = FakeLearnerRepository()
    private val attempts = FakeAttemptRepository()
    private var connectGate: CompletableDeferred<Unit>? = null
    private var connectCalls = 0
    private var failConnect = false
    private val discovery =
        object : MidiDiscoveryPort by piano {
            override suspend fun connect(device: MidiDevice) {
                connectCalls++
                if (failConnect) throw MidiDeviceUnavailableException(device.id)
                connectGate?.await()
                piano.connect(device)
            }
        }
    private val autoConnect = PianoAutoConnect(discovery, piano, settings)
    private val opened = mutableListOf<LessonViewModel>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val metronome = FakeMetronome(piano.clock)

    private fun TestScope.lesson(
        recovers: Boolean = true,
        check: TryCheck = TryCheck.Sequence(TRY_NOTES),
    ): LessonViewModel {
        autoConnect.start(backgroundScope)
        runCurrent()
        val learner = LearnerModel(Curriculum.graph, learnerRepository)
        return LessonViewModel(
            piano.device,
            Skills.MIDDLE_C.id,
            piano,
            piano,
            FakeTone(),
            metronome,
            settings,
            attempts,
            FakeInstrumentRepository(),
            FakeWallClock(Instant.parse("2026-11-15T09:00:00Z")),
            learner,
            NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
            piano.clock,
            LessonStep.TRY,
            tryCheck = check,
            autoConnect = autoConnect.takeIf { recovers },
        ).also {
            opened += it
            runCurrent()
        }
    }

    private fun runLesson(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                opened.forEach { it.close() }
            }
        }

    private fun TestScope.play(count: Int) {
        TRY_NOTES.take(count).forEach {
            piano.press(MidiNote(it))
            piano.release(MidiNote(it))
            runCurrent()
        }
    }

    private fun TestScope.drop() {
        piano.unplug()
        runCurrent()
    }

    private fun TestScope.comeBack() {
        piano.plugIn()
        runCurrent()
        advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
        runCurrent()
    }

    @Test
    fun `a drop in Try keeps progress and resumes`() =
        runLesson {
            val vm = lesson()
            play(2)
            assertEquals(
                2,
                vm.state.value.tryProgress
                    ?.done,
            )

            drop()
            assertEquals(LessonConnection.RECOVERING, vm.state.value.connection)
            assertEquals(
                2,
                vm.state.value.tryProgress
                    ?.done,
            )
            assertNotNull(vm.state.value.recovery)

            comeBack()
            assertEquals(LessonConnection.CONNECTED, vm.state.value.connection)
            assertNull(vm.state.value.recovery)
            assertEquals(
                2,
                vm.state.value.tryProgress
                    ?.done,
            )

            piano.press(MidiNote(TRY_NOTES[2]))
            runCurrent()
            assertEquals(
                3,
                vm.state.value.tryProgress
                    ?.done,
            )
        }

    @Test
    fun `no dialog in the first 2 s`() =
        runLesson {
            val vm = lesson()
            drop()
            advanceTimeBy(Tunables.RECONNECT_DIALOG_DELAY_MS - 1)
            runCurrent()
            assertEquals(
                false,
                vm.state.value.recovery
                    ?.dialog,
            )

            advanceTimeBy(1)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.dialog,
            )
        }

    @Test
    fun `dialog then Pianos offer at 15 s`() =
        runLesson {
            val vm = lesson()
            drop()
            advanceTimeBy(Tunables.RESUME_HELP_AFTER_MS - 1)
            runCurrent()
            assertEquals(
                false,
                vm.state.value.recovery
                    ?.offerPianos,
            )

            advanceTimeBy(1)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.offerPianos,
            )
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.dialog,
            )
        }

    @Test
    fun `input is ignored while recovering`() =
        runLesson {
            val vm = lesson()
            play(1)
            drop()
            piano.press(MidiNote(TRY_NOTES[1]))
            runCurrent()

            assertEquals(
                1,
                vm.state.value.tryProgress
                    ?.done,
            )
            assertTrue(
                vm.state.value.litKeys
                    .isEmpty(),
            )
        }

    @Test
    fun `other steps keep working through a drop and show no dialog`() =
        runLesson {
            val vm = lesson()
            vm.goTo(LessonStep.USE)
            runCurrent()
            drop()
            advanceTimeBy(Tunables.RECONNECT_DIALOG_DELAY_MS)
            runCurrent()

            assertEquals(LessonStep.USE, vm.state.value.step)
            assertNull(vm.state.value.recovery)

            vm.goTo(LessonStep.TRY)
            runCurrent()
            assertEquals(
                true,
                vm.state.value.recovery
                    ?.dialog,
            )
        }

    @Test
    fun `without auto-connect a drop ends disconnected`() =
        runLesson {
            val vm = lesson(recovers = false)
            drop()

            assertEquals(LessonConnection.DISCONNECTED, vm.state.value.connection)
            assertNull(vm.state.value.recovery)
        }

    @Test
    fun `reconnectNow asks connectChosen once and a failure keeps waiting`() =
        runLesson {
            val vm = lesson()
            drop()
            failConnect = true
            vm.reconnectNow()
            runCurrent()
            assertEquals(1, connectCalls)
            assertEquals(LessonConnection.RECOVERING, vm.state.value.connection)

            failConnect = false
            connectGate = CompletableDeferred()
            vm.reconnectNow()
            runCurrent()
            vm.reconnectNow() // one runs already
            runCurrent()
            assertEquals(2, connectCalls)
            connectGate?.complete(Unit)
            runCurrent()
        }

    @Test
    fun `reconnectNow does nothing outside recovery`() =
        runLesson {
            val vm = lesson()
            vm.reconnectNow()
            runCurrent()

            assertEquals(0, connectCalls)
        }

    @Test
    fun `reconnectNow on a USB piano does nothing`() =
        runLesson {
            val usb = piano.device.copy(transport = pianoanchor.core.model.MidiTransport.USB)
            autoConnect.start(backgroundScope)
            runCurrent()
            val learner = LearnerModel(Curriculum.graph, learnerRepository)
            val vm =
                LessonViewModel(
                    usb,
                    Skills.MIDDLE_C.id,
                    piano,
                    piano,
                    FakeTone(),
                    FakeMetronome(piano.clock),
                    settings,
                    attempts,
                    FakeInstrumentRepository(),
                    FakeWallClock(Instant.parse("2026-11-15T09:00:00Z")),
                    learner,
                    NoteLabelsUseCase(settings, attempts, learner, TimeZone.UTC),
                    piano.clock,
                    LessonStep.TRY,
                    tryCheck = TryCheck.Sequence(TRY_NOTES),
                    autoConnect = autoConnect,
                )
            opened += vm
            runCurrent()
            drop()
            vm.reconnectNow()
            runCurrent()

            assertEquals(0, connectCalls)
        }

    @Test
    fun `pianos open on top stop the wait until they close`() =
        runLesson {
            val vm = lesson()
            assertFalse(vm.openPianos()) // nothing to wait for yet
            drop()
            assertTrue(vm.openPianos())
            piano.plugIn()
            runCurrent()
            advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
            runCurrent()
            assertEquals(LessonConnection.RECOVERING, vm.state.value.connection) // no reader opens under Pianos

            vm.pianosClosed()
            advanceTimeBy(Tunables.RESUME_RETRY_MS + PROBE_MS)
            runCurrent()
            assertEquals(LessonConnection.CONNECTED, vm.state.value.connection)
            vm.pianosClosed() // already back: nothing waits again
            runCurrent()
        }

    @Test
    fun `a wait restarted after Pianos keeps its dialog`() =
        runLesson {
            val vm = lesson()
            drop()
            advanceTimeBy(Tunables.RECONNECT_DIALOG_DELAY_MS)
            runCurrent()
            vm.openPianos()
            vm.pianosClosed()
            runCurrent()

            assertEquals(
                true,
                vm.state.value.recovery
                    ?.dialog,
            )
        }

    @Test
    fun `closing while recovering stops the wait`() =
        runLesson {
            val vm = lesson()
            drop()
            vm.close()
            comeBack()

            assertEquals(LessonConnection.RECOVERING, vm.state.value.connection)
        }

    @Test
    fun `a drop in a Try with a click stops it and the check starts over with a count-in`() =
        runLesson {
            val vm = lesson(check = TryCheck.Repeat(60, 4, 60))
            assertNotNull(metronome.running.value)

            drop()
            assertNull(metronome.running.value)
            assertNull(vm.state.value.countIn)

            comeBack()
            assertNotNull(metronome.running.value)
            assertEquals(
                0,
                vm.state.value.tryProgress
                    ?.done,
            )
        }
}
