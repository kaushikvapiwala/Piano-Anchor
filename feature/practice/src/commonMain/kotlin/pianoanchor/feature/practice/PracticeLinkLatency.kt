package pianoanchor.feature.practice

import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.CalibrationRepositoryPort
import pianoanchor.core.ports.ClockPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.MidiOutputPort
import pianoanchor.engine.midi.defaultLinkLatencyNanos
import pianoanchor.engine.midi.measureLinkLatencyNanos

/** Resolves latency before a timed run opens its reader. A measured link delay is reused on this screen. */
internal class PracticeLinkLatency(
    private val device: MidiDevice,
    private val calibration: CalibrationRepositoryPort,
    private val input: MidiInputPort,
    private val output: MidiOutputPort,
    private val time: ClockPort,
) {
    private var measured: Long? = null

    suspend fun offsetNanos(): Long {
        val stored =
            try {
                calibration.latencyOffsetNanos(device.id)
            } catch (_: StorageUnavailableException) {
                null
            }
        return stored ?: measured ?: (
            measureLinkLatencyNanos(device, input, output, time) ?: defaultLinkLatencyNanos(device.transport)
        ).also { measured = it }
    }
}
