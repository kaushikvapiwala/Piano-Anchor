package pianoanchor.core.ports

import kotlinx.coroutines.flow.Flow
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent

/**
 * Driven port: MIDI messages arriving from instruments.
 * Contract: `pianoanchor.testing.MidiInputPortContractTest`.
 */
public interface MidiInputPort {
    /**
     * Input devices currently available. Emits the current list as soon as it is collected,
     * then a new list after every change. Never completes. A Bluetooth device that drops stays listed for up to
     * the adapter's drop grace (`Tunables.BLE_DROP_GRACE_MS`) while it is reopened.
     */
    public val inputDevices: Flow<List<MidiDevice>>

    /**
     * Opens [device] while collected. The first element is [pianoanchor.core.model.InputOpened], emitted once the
     * input is open and this collector owns it (and again after each `LinkResumed`); then its messages in arrival
     * order, each stamped in the `ClockPort` clock domain with non-decreasing timestamps. Messages that arrive while
     * nobody collects are dropped, but the adapter keeps parsing them so running status stays right.
     * A dropped Bluetooth device the adapter keeps connected keeps the flow open: it emits
     * [pianoanchor.core.model.LinkDropped] at the drop, then [pianoanchor.core.model.LinkResumed] if it is reopened
     * within the grace period; the flow completes normally when the device stays gone.
     * Cancelling the collector ends the flow; the link stays open until it drops or the device is released.
     * Fails with [MidiDeviceUnavailableException] if [device] is not listed when collection starts.
     */
    public fun events(device: MidiDevice): Flow<MidiEvent>
}
