package pianoanchor.platform.androidmidi

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** An open [sender] to the device with id [deviceId]. */
private class OpenSender(
    val deviceId: String,
    val sender: SystemSender,
)

/**
 * The output senders [AndroidMidiAdapter] holds, by `SystemDevice.systemId`, each recorded with the id of its device.
 * Everything except [closeOf] needs [lock] held by the caller. A Bluetooth link stays up while any client holds the
 * device open, so [closeOf] is how a disconnect lets the piano go.
 */
internal class OpenSenders {
    /** Guards the map and every send, as senders are used one at a time. */
    val lock = Mutex()
    private val senders = mutableMapOf<Int, OpenSender>()

    operator fun get(systemId: Int): SystemSender? = senders[systemId]?.sender

    fun put(
        systemId: Int,
        deviceId: String,
        sender: SystemSender,
    ) {
        senders[systemId] = OpenSender(deviceId, sender)
    }

    fun remove(systemId: Int) {
        senders.remove(systemId)
    }

    /** Closes the senders of devices that have left the list ([present] are the system ids still listed). */
    fun closeGone(present: Set<Int>) {
        val gone = senders.filterKeys { it !in present }
        gone.forEach { (systemId, open) ->
            senders.remove(systemId)
            open.sender.close()
        }
    }

    /** Closes the senders held for device [deviceId]. */
    suspend fun closeOf(deviceId: String) {
        lock.withLock {
            val mine = senders.filterValues { it.deviceId == deviceId }
            mine.forEach { (systemId, open) ->
                senders.remove(systemId)
                open.sender.close()
            }
        }
    }
}
