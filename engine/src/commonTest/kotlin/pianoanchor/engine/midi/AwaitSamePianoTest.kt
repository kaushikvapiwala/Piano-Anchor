package pianoanchor.engine.midi

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.MidiDevice
import pianoanchor.engine.Tunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AwaitSamePianoTest {
    private val piano = MidiDevice(id = "ble:frp", name = "FRP-NUVOLA EX")
    private val other = MidiDevice(id = "usb:fp30", name = "FP-30X")

    @Test
    fun `a quick return shows no dialog`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Idle)
            val views = mutableListOf<RecoveryView>()
            val back = async { awaitSamePiano(state, piano, opens = { true }, onView = { views += it }) }
            advanceTimeBy(500)
            state.value = AutoConnectState.Ready(piano)
            advanceTimeBy(Tunables.RESUME_RETRY_MS + 1)
            runCurrent()
            assertEquals(piano, back.await())
            assertTrue(views.none { it.dialog })
        }

    @Test
    fun `the dialog opens after the delay`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Idle)
            val views = mutableListOf<RecoveryView>()
            val back = async { awaitSamePiano(state, piano, opens = { true }, onView = { views += it }) }
            advanceTimeBy(Tunables.RECONNECT_DIALOG_DELAY_MS + 1)
            runCurrent()
            assertEquals(RecoveryView(piano, dialog = true, offerPianos = false), views.last())
            back.cancel()
        }

    @Test
    fun `Pianos are offered after the help deadline`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Idle)
            val views = mutableListOf<RecoveryView>()
            val back = async { awaitSamePiano(state, piano, opens = { true }, onView = { views += it }) }
            advanceTimeBy(Tunables.RESUME_HELP_AFTER_MS + 1)
            runCurrent()
            assertEquals(RecoveryView(piano, dialog = true, offerPianos = true), views.last())
            back.cancel()
        }

    @Test
    fun `a Ready that does not open keeps waiting`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Ready(piano))
            var probes = 0
            val back = async { awaitSamePiano(state, piano, opens = { probes++ > 0 }, onView = {}) }
            advanceTimeBy(3 * Tunables.RESUME_RETRY_MS)
            runCurrent()
            assertEquals(piano, back.await())
            assertEquals(2, probes)
        }

    @Test
    fun `another piano becoming Ready is ignored`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Ready(other))
            val back = async { awaitSamePiano(state, piano, opens = { true }, onView = {}) }
            advanceTimeBy(5 * Tunables.RESUME_RETRY_MS)
            runCurrent()
            assertTrue(back.isActive)
            back.cancel()
        }

    @Test
    fun `the device as now listed is returned and probed`() =
        runTest {
            val renamed = piano.copy(name = "FRP-NUVOLA EX MIDI")
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Ready(renamed))
            val probed = CompletableDeferred<MidiDevice>()
            val back = async { awaitSamePiano(state, piano, opens = { probed.complete(it) }, onView = {}) }
            advanceTimeBy(Tunables.RESUME_RETRY_MS + 1)
            runCurrent()
            assertEquals(renamed, back.await())
            assertEquals(renamed, probed.await())
        }

    @Test
    fun `a Ready that goes away during the retry wait is not used`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Ready(piano))
            val back = async { awaitSamePiano(state, piano, opens = { true }, onView = {}) }
            advanceTimeBy(Tunables.RESUME_RETRY_MS / 2)
            state.value = AutoConnectState.Idle
            advanceTimeBy(Tunables.RESUME_RETRY_MS)
            runCurrent()
            assertTrue(back.isActive)
            state.value = AutoConnectState.Ready(piano)
            advanceTimeBy(Tunables.RESUME_RETRY_MS + 1)
            runCurrent()
            assertEquals(piano, back.await())
        }

    @Test
    fun `another piano taking over during the retry wait is not used`() =
        runTest {
            val state = MutableStateFlow<AutoConnectState>(AutoConnectState.Ready(piano))
            val back = async { awaitSamePiano(state, piano, opens = { true }, onView = {}) }
            advanceTimeBy(Tunables.RESUME_RETRY_MS / 2)
            state.value = AutoConnectState.Ready(other)
            advanceTimeBy(Tunables.RESUME_RETRY_MS)
            runCurrent()
            assertTrue(back.isActive)
            back.cancel()
        }
}
