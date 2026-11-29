package pianoanchor.platform.androidmidi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import pianoanchor.engine.Tunables
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The Bluetooth LE devices [AndroidMidiAdapter] has connected, by device id: opens them through [system], keeps each
 * one open while it is in [listed], and reopens it in [scope] after a drop (see `docs/protocols/ble-midi.md`).
 * [release] runs with a device id whenever the device is let go (disconnected, or the keeper gave up) so the owner can
 * close what else it holds for it.
 *
 * The [lock] guards only the bookkeeping, never a wait for Android: an open in flight does not hold it, so
 * [disconnect] never waits for a hung open.
 */
internal class BluetoothConnections(
    private val system: MidiSystem,
    private val listed: Flow<List<ListedDevice>>,
    private val scope: CoroutineScope,
    private val release: suspend (id: String) -> Unit,
) {
    private val lock = Mutex()
    private val openLocks = ConcurrentHashMap<String, Mutex>() // one connect per device at a time
    private val disconnects = ConcurrentHashMap<String, AtomicInteger>() // disconnects so far, by device id
    private val keepers = ConcurrentHashMap<String, Job>() // keep-alive job by device id
    private val keptIds = MutableStateFlow(emptySet<String>())

    /** The ids of the devices being kept connected (reopened after a drop), changing as they are added or forgotten. */
    val kept: StateFlow<Set<String>> = keptIds

    /**
     * Opens the device at [address] and keeps it connected; true once device [id] is listed, false if it can't be
     * opened or isn't listed in time. A device that is connected and listed is left as it is; one that is waiting to
     * be reopened is opened again at once.
     */
    suspend fun connect(
        id: String,
        address: String,
    ): Boolean =
        openLocks.getOrPut(id) { Mutex() }.withLock {
            val seen = disconnectsOf(id).get()
            lock.withLock {
                if (keepers.containsKey(id) && listed.first().lists(id)) return true
                // Removed first, so the old job's cleanup leaves the id in `kept` while it is replaced.
                keepers.remove(id)?.cancelAndJoin()
            }
            val handle =
                openListed(id, address) ?: run {
                    keptIds.update { it - id }
                    return false
                }
            // Not cancellable: a caller cancelled while waiting for the lock would otherwise leave the handle open with
            // no keeper to close it.
            withContext(NonCancellable) {
                lock.withLock {
                    if (disconnectsOf(id).get() != seen) {
                        handle.close() // disconnected while it was opening: the late device must not stay held
                        false
                    } else {
                        // Undispatched, so the job is inside its try block (which owns the handle) before anyone can
                        // cancel it.
                        keepers[id] =
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { keepConnected(id, address, handle) }
                        keptIds.update { it + id }
                        true
                    }
                }
            }
        }

    private fun disconnectsOf(id: String) = disconnects.getOrPut(id) { AtomicInteger() }

    /**
     * Stops reconnecting device [id], lets go of what [release] holds for it and closes it if open. An open still in
     * flight is closed when it answers. No-op if unknown.
     */
    suspend fun disconnect(id: String) {
        lock.withLock {
            disconnectsOf(id).incrementAndGet()
            val keeper = keepers.remove(id)
            keptIds.update { it - id } // before the link closes, so the device list drops it at once
            release(id)
            keeper?.cancelAndJoin()
        }
    }

    /**
     * Holds [first] (device [id], listed) open; after each drop closes the dead handle and reopens [address] with
     * [ReconnectPolicy] backoff. Ends, forgetting the device, when the policy gives up or the job is cancelled.
     */
    private suspend fun keepConnected(
        id: String,
        address: String,
        first: AutoCloseable,
    ) {
        val policy = ReconnectPolicy()
        var handle = first
        try {
            while (true) {
                try {
                    listed.first { !it.lists(id) }
                } finally {
                    handle.close() // dead after a drop; closing on cancel disconnects
                }
                handle =
                    reopen(id, address, policy) ?: run {
                        keptIds.update { it - id } // gave up: no longer kept, so the device list drops it at once
                        release(id)
                        return
                    }
                policy.reset()
            }
        } finally {
            keepers.remove(id, currentCoroutineContext().job)
        }
    }

    /**
     * Waits as [policy] says and tries [openListed] until it succeeds (the new handle) or the policy gives up. While
     * Bluetooth can't be used it only polls, every `Tunables.BLE_RECONNECT_INITIAL_MS`, without using up the policy.
     */
    private suspend fun reopen(
        id: String,
        address: String,
        policy: ReconnectPolicy,
    ): AutoCloseable? {
        while (true) {
            if (system.bluetoothProblem() != null) {
                delay(Tunables.BLE_RECONNECT_INITIAL_MS)
                continue
            }
            delay(policy.nextDelayMs() ?: return null)
            if (system.bluetoothProblem() == null) openListed(id, address)?.let { return it }
        }
    }

    /**
     * Opens [address] within `Tunables.BLE_OPEN_TIMEOUT_MS`, then waits up to `Tunables.BLE_LISTED_TIMEOUT_MS` for
     * device [id] to be listed. Returns the handle, or null (also when Android never answers) with nothing left open.
     */
    private suspend fun openListed(
        id: String,
        address: String,
    ): AutoCloseable? {
        // Kept in a variable, not returned from the block: a timeout that fires just as the open answers would
        // otherwise drop the handle unclosed.
        var opened: AutoCloseable? = null
        withTimeoutOrNull(Tunables.BLE_OPEN_TIMEOUT_MS) { opened = system.openBluetooth(address) }
        val handle = opened ?: return null
        val shown =
            try {
                withTimeoutOrNull(Tunables.BLE_LISTED_TIMEOUT_MS) { listed.first { it.lists(id) } } != null
            } catch (e: CancellationException) {
                handle.close()
                throw e
            }
        if (!shown) handle.close()
        return handle.takeIf { shown }
    }
}

private fun List<ListedDevice>.lists(id: String) = any { it.device.id == id }
