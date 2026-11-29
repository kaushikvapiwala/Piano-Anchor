package pianoanchor.platform.androidmidi

import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.Settings
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LastPianoTest {
    private val remembered = MidiDevice("ble:AA:BB:CC:DD:EE:01", "Acme MIDI", MidiTransport.BLUETOOTH)

    @Test
    fun `the remembered piano is returned`() =
        runTest {
            assertEquals(remembered, FakeSettingsRepository(Settings(lastPiano = remembered)).lastPianoOrNull())
        }

    @Test
    fun `no remembered piano is null`() =
        runTest {
            assertNull(FakeSettingsRepository().lastPianoOrNull())
        }

    @Test
    fun `an unreadable store is null instead of a failure`() =
        runTest {
            val store = FakeSettingsRepository(Settings(lastPiano = remembered))
            store.failing = true
            assertNull(store.lastPianoOrNull())
        }
}
