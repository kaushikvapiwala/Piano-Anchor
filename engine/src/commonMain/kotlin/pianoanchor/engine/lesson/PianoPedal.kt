package pianoanchor.engine.lesson

import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.InstrumentRepositoryPort

/** Whether the course may teach the pedal concepts on the piano in use (`docs/course/beginner-course.md`, No pedal). */
public object PianoPedal {
    /**
     * The stored setting of the piano [deviceId]; with no device, that of the piano seen last; true when none is
     * stored. A known device that isn't stored yet is a new piano: Yes, never the last piano's value. A storage
     * failure counts as true (the course as it was).
     */
    public suspend fun has(
        instruments: InstrumentRepositoryPort,
        deviceId: String?,
    ): Boolean =
        try {
            val piano = if (deviceId != null) instruments.get(deviceId) else instruments.latest()
            piano?.sustainPedal ?: true
        } catch (_: StorageUnavailableException) {
            true
        }
}
