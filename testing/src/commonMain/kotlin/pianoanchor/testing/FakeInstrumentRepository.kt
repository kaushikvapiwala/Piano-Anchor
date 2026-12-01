package pianoanchor.testing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.model.isStableDeviceId
import pianoanchor.core.ports.InstrumentRepositoryPort
import kotlin.time.Instant

/** In-memory [InstrumentRepositoryPort]: safe to call from any thread, forgets everything when the process ends. */
class FakeInstrumentRepository : InstrumentRepositoryPort {
    private val instruments = MutableStateFlow(emptyMap<String, Instrument>())

    /** While true, every call throws [StorageUnavailableException]. */
    var failing: Boolean = false

    override suspend fun upsert(instrument: Instrument) {
        failIfFailing("upsert")
        instruments.update { all ->
            val stored = all[instrument.deviceId]
            val merged =
                if (stored == null) {
                    instrument
                } else {
                    instrument.copy(
                        // A reused unstable id is a new piano: it takes the given setting.
                        sustainPedal =
                            if (isStableDeviceId(
                                    instrument.deviceId,
                                )
                            ) {
                                stored.sustainPedal
                            } else {
                                instrument.sustainPedal
                            },
                        identity =
                            instrument.identity ?: stored.identity.takeIf { isStableDeviceId(instrument.deviceId) },
                        firstSeen = minOf(stored.firstSeen, instrument.firstSeen),
                    )
                }
            all + (instrument.deviceId to merged)
        }
    }

    override suspend fun get(deviceId: String): Instrument? {
        failIfFailing("get")
        return instruments.value[deviceId]
    }

    override suspend fun setSustainPedal(
        deviceId: String,
        sustainPedal: Boolean,
        at: Instant,
    ) {
        failIfFailing("setSustainPedal")
        instruments.update { all ->
            val stored = all[deviceId] ?: return@update all
            all + (deviceId to stored.copy(sustainPedal = sustainPedal, updatedAt = maxOf(stored.updatedAt, at)))
        }
    }

    override suspend fun latest(): Instrument? {
        failIfFailing("latest")
        return instruments.value.values.minWithOrNull(
            compareByDescending<Instrument> { it.lastSeen }.thenBy { it.deviceId },
        )
    }

    private fun failIfFailing(operation: String) {
        if (failing) throw StorageUnavailableException("$operation failed")
    }
}
