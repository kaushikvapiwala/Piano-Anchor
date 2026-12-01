package pianoanchor.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Settings
import pianoanchor.engine.midi.PianoAutoConnect
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeProfileRepository
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStartKeyTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val repository = FakeSettingsRepository(Settings(startKey = 99))
    private val connect = PianoAutoConnect(piano, piano, repository)
    private val c8 = MidiNote(108)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.model(ready: Boolean = true): SettingsViewModel {
        if (ready) connect.start(backgroundScope)
        return SyncKit(repository).viewModel(FakeProfileRepository(), piano, connect).also { runCurrent() }
    }

    @Test
    fun capturesTheFirstNoteAndIgnoresControlChanges() =
        runTest(dispatcher) {
            val vm = model()
            vm.captureStartKey()
            runCurrent()
            assertTrue(vm.state.value.capturingStartKey)
            piano.play(byteArrayOf(0xb0.toByte(), 64, 127))
            runCurrent()
            assertEquals(99, vm.state.value.startKey)
            piano.press(c8)
            piano.press(MidiNote.MIDDLE_C)
            runCurrent()
            assertEquals(108, vm.state.value.startKey)
            assertFalse(vm.state.value.capturingStartKey)
            assertEquals(0, piano.openReaders)
        }

    @Test
    fun cancellationAndLossOfTheReadyPianoReleaseTheReader() =
        runTest(dispatcher) {
            val vm = model()
            vm.captureStartKey()
            runCurrent()
            vm.cancelStartKey()
            runCurrent()
            assertEquals(0, piano.openReaders)
            assertFalse(vm.state.value.capturingStartKey)
            vm.captureStartKey()
            runCurrent()
            piano.unplug()
            runCurrent()
            assertEquals(0, piano.openReaders)
            assertFalse(vm.state.value.capturingStartKey)
            assertEquals(99, repository.settings.first().startKey)
        }

    @Test
    fun captureWithoutAReadyPianoAsksToConnectAndClearTurnsItOff() =
        runTest(dispatcher) {
            val vm = model(ready = false)
            vm.captureStartKey()
            assertTrue(vm.state.value.startKeyNeedsPiano)
            assertEquals(0, piano.openReaders)
            vm.clearStartKey()
            runCurrent()
            assertFalse(vm.state.value.startKeyNeedsPiano)
            assertEquals(null, vm.state.value.startKey)
        }

    @Test
    fun storageFailureLeavesTheOldAssignment() =
        runTest(dispatcher) {
            val vm = model()
            vm.captureStartKey()
            runCurrent()
            repository.failing = true
            piano.press(c8)
            runCurrent()
            assertTrue(vm.state.value.storageFailed)
            assertEquals(99, vm.state.value.startKey)
            assertEquals(0, piano.openReaders)
        }
}
