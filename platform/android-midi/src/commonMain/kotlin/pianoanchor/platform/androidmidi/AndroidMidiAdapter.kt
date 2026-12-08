package pianoanchor.platform.androidmidi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.MidiOutputPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.midi.MidiParser
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

private const val STATUS_MIN = 0x80
private const val BYTE_MASK = 0xFF
private const val HEX_RADIX = 16

/**
 * Driven adapter for both MIDI ports and Bluetooth LE discovery over Android's MIDI service: USB devices, Bluetooth
 * devices the system has already opened and Bluetooth LE devices connected through [connect], which it reopens in
 * [scope] after a drop. [lastPiano] gives the piano the app connected before, which [known] offers even when Android's
 * bond list does not show it. Create it on Android with `AndroidMidiAdapter(context, settings)`.
 * Contract: `MidiInputPortContractTest`, `MidiOutputPortContractTest`, `MidiDiscoveryPortContractTest`; details in
 * `docs/protocols/android-midi.md` and `docs/protocols/ble-midi.md`.
 */
@Suppress("TooManyFunctions") // One method per port member of three ports.
public class AndroidMidiAdapter internal constructor(
    private val system: MidiSystem,
    scope: CoroutineScope,
    private val lastPiano: suspend () -> MidiDevice? = { null },
    private val rawLog: ((String) -> Unit)? = null,
    private val nanoTime: () -> Long = System::nanoTime,
) : MidiInputPort,
    MidiOutputPort,
    MidiDiscoveryPort {
    private val listed: Flow<List<ListedDevice>> = system.devices.map(::identify)
    private val discovered = ConcurrentHashMap<String, String>() // Bluetooth address by device id, from scans
    private val senders = OpenSenders()
    private val receivers = ConcurrentHashMap<String, LinkReceiver>() // open receiver by device id
    private val stampers = ConcurrentHashMap<String, Stamper>() // one per device: stamps never go backwards
    private val bluetooth =
        BluetoothConnections(
            system,
            listed,
            scope,
            release = { id ->
                senders.closeOf(id)
                receivers.remove(id)?.close() // ends that device's events() flow, as a drop past the grace does
            },
        )
    private val dropGrace = DropGrace(system.devices, bluetooth.kept, scope)
    private val openInputs: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Also keeps a dropped Bluetooth device listed for `Tunables.BLE_DROP_GRACE_MS` while it is reopened. */
    override val inputDevices: Flow<List<MidiDevice>> =
        dropGrace.view
            .map { all -> all.filter { it.system.outputPorts > 0 }.map { it.device } }
            .distinctUntilChanged()

    override val outputDevices: Flow<List<MidiDevice>> =
        listed.map { all -> all.filter { it.system.inputPorts > 0 }.map { it.device } }

    /**
     * Also fails with [IllegalStateException] while another collector has [device] open. The link's receiver stays
     * open after the collector ends (until the link drops or the device is released), so running status survives a
     * handoff between screens. A kept Bluetooth device that drops emits `LinkDropped`, is waited for and reopened (see
     * [reopened]); the flow then carries on after a `LinkResumed`.
     */
    override fun events(device: MidiDevice): Flow<MidiEvent> =
        flow {
            var target =
                listed.first().outputOf(device) ?: throw MidiDeviceUnavailableException(device.id)
            check(openInputs.add(device.id)) { "MIDI device '${device.id}' is already open" }
            try {
                val stamper = stampers.getOrPut(device.id) { Stamper() }
                var resumed = false
                while (true) {
                    val link =
                        receiverFor(device.id, target, stamper)
                            ?: if (resumed) return@flow else throw MidiDeviceUnavailableException(device.id)
                    val channel = Channel<MidiEvent>(Channel.UNLIMITED)
                    link.attach(channel)
                    link.logRawFor(RAW_LOG_NANOS)
                    try {
                        if (resumed) emit(LinkResumed(stamper.resumedAt(System.nanoTime())))
                        emit(InputOpened(stamper.lastStampOrZero()))
                        for (event in channel) emit(event)
                    } finally {
                        link.detach()
                    }
                    if (device.id !in bluetooth.kept.value) return@flow
                    emit(LinkDropped(stamper.resumedAt(System.nanoTime())))
                    target = reopened(device, target) ?: return@flow
                    resumed = true
                }
            } finally {
                openInputs.remove(device.id)
            }
        }

    /** The live receiver of [target] (opened now if needed, after a new link's parser reset); null if it won't open. */
    private suspend fun receiverFor(
        id: String,
        target: SystemDevice,
        stamper: Stamper,
    ): LinkReceiver? {
        val existing = receivers.remove(id) // a closed receiver removed itself
        if (existing != null && existing.target == target) {
            receivers[id] = existing
            return existing
        }
        existing?.close()
        stamper.newLink()
        val link = LinkReceiver(target, stamper, rawLog, nanoTime) { receivers.remove(id, it) }
        val handle = system.openInput(target, link::onBytes, link::onClosed)
        if (handle != null) {
            receivers[id] = link
            // Closed while opening: onGone ran before it was listed, so a later reader must not reuse it.
            if (!link.opened(handle)) receivers.remove(id, link)
        }
        return link.takeIf { handle != null }
    }

    /** The system device that lists [device] again after [dead] closed, or null if not back within the grace. */
    private suspend fun reopened(
        device: MidiDevice,
        dead: SystemDevice,
    ): SystemDevice? {
        val probes = combine(listed, bluetooth.kept) { all, ids -> Probe(all.outputOf(device), device.id in ids) }
        // The grace starts when the system list drops the device, as the held entry in `inputDevices` does, so the
        // flow never ends while the device is still listed there.
        // A device that stays listed with its dead handle, or stops being kept, ends the flow too.
        val left = withTimeoutOrNull(Tunables.BLE_DROP_GRACE_MS) { probes.first { it.now != dead || !it.kept } }
        if (left == null || !left.kept) return null
        val notBack = setOf(null, dead)
        val back =
            withTimeoutOrNull(Tunables.BLE_DROP_GRACE_MS) {
                probes.first {
                    !it.kept ||
                        it.now !in notBack
                }
            }
        return back?.takeIf { it.kept }?.now
    }

    override suspend fun send(
        device: MidiDevice,
        bytes: ByteArray,
    ) {
        require(bytes.isNotEmpty()) { "MIDI message must not be empty" }
        require((bytes[0].toInt() and BYTE_MASK) >= STATUS_MIN) { "MIDI message must start with a status byte" }
        val current = listed.first()
        val target = current.find(device) { it.inputPorts > 0 }
        senders.lock.withLock {
            senders.closeGone(current.map { it.system.systemId }.toSet())
            val (systemId, sender) = senderFor(device, target)
            try {
                sender.send(bytes, 0, bytes.size)
            } catch (e: IOException) {
                // The device went away before Android updated the list: drop the dead port so a retry reopens it.
                senders.remove(systemId)
                sender.close()
                throw MidiDeviceUnavailableException(device.id).also { it.initCause(e) }
            }
        }
    }

    /** The open sender for [target] (opened now if needed) with its system id; call with `senders.lock` held. */
    private suspend fun senderFor(
        device: MidiDevice,
        target: SystemDevice?,
    ): Pair<Int, SystemSender> {
        if (target == null) throw MidiDeviceUnavailableException(device.id)
        val sender =
            senders[target.systemId]
                ?: system.openOutput(target)?.also { senders.put(target.systemId, device.id, it) }
                ?: throw MidiDeviceUnavailableException(device.id)
        return target.systemId to sender
    }

    override fun scan(): Flow<List<MidiDevice>> =
        flow {
            requireBluetooth()
            val alreadyListed = listed.first().map { it.device.id }.toSet()
            val found = LinkedHashMap<String, MidiDevice>()
            emit(emptyList())
            withTimeoutOrNull(Tunables.BLE_SCAN_TIMEOUT_MS) {
                system.scanBluetooth().collect { advertisement ->
                    val id = bluetoothId(advertisement.address)
                    if (id in alreadyListed || id in found) return@collect
                    found[id] = advertisement.toDevice()
                    discovered[id] = advertisement.address
                    emit(found.values.toList())
                }
            }
        }

    override suspend fun connect(device: MidiDevice) {
        requireBluetooth()
        // A scanned device has its address on record; a `ble:` id from an earlier run carries it in the id.
        val address =
            discovered[device.id] ?: bluetoothAddressOf(device.id) ?: throw MidiDeviceUnavailableException(device.id)
        if (!bluetooth.connect(device.id, address)) throw MidiDeviceUnavailableException(device.id)
    }

    override suspend fun disconnect(device: MidiDevice): Unit = bluetooth.disconnect(device.id)

    override suspend fun known(): List<MidiDevice> {
        if (system.bluetoothProblem() != null) return emptyList()
        val bonded = system.bondedBluetooth().map { it.toDevice() }
        val last = lastPiano()?.takeIf { it.transport == MidiTransport.BLUETOOTH }
        val listedIds = listed.first().map { it.device.id }.toSet()
        return (bonded + listOfNotNull(last)).distinctBy { it.id }.filter { it.id !in listedIds }
    }

    override suspend fun otherPaired(): List<MidiDevice> {
        if (system.bluetoothProblem() != null) return emptyList()
        // known() already leaves out listed devices and a Bluetooth last piano
        val excluded = known().map { it.id }.toSet() + listed.first().map { it.device.id }
        return system
            .otherBondedBluetooth()
            .map { it.toDevice() }
            .distinctBy { it.id }
            .filter { it.id !in excluded }
    }

    private fun requireBluetooth() {
        system.bluetoothProblem()?.let { throw BluetoothUnavailableException(it) }
    }

    private fun List<ListedDevice>.outputOf(device: MidiDevice): SystemDevice? = find(device) { it.outputPorts > 0 }

    private fun List<ListedDevice>.find(
        device: MidiDevice,
        hasPort: (SystemDevice) -> Boolean,
    ): SystemDevice? = firstOrNull { it.device.id == device.id && hasPort(it.system) }?.system
}

/** What [AndroidMidiAdapter] sees of one device while it waits for a reopen: its listing, and whether it is kept. */
private class Probe(
    val now: SystemDevice?,
    val kept: Boolean,
)

/**
 * Parses one open device's bytes and stamps them. Android calls back on binder threads, so feeding is locked.
 * Stamps never go backwards: `max(previous stamp, platform timestamp)`.
 */
private class Stamper {
    private val parser = MidiParser()
    private var lastStamp = Long.MIN_VALUE

    /** A new link: bytes of the dead one (running status, half a SysEx) must not shape what the new one sends. */
    @Synchronized
    fun newLink() = parser.reset()

    /** The stamp of the latest message (0 before any), for a marker that must not move the clock. */
    @Synchronized
    fun lastStampOrZero(): Long = if (lastStamp == Long.MIN_VALUE) 0L else lastStamp

    /** The stamp for a message the adapter makes up at [nowNanos]; never before the last one. */
    @Synchronized
    fun resumedAt(nowNanos: Long): Long {
        lastStamp = maxOf(lastStamp, nowNanos)
        return lastStamp
    }

    @Synchronized
    fun feed(
        bytes: ByteArray,
        offset: Int,
        count: Int,
        timestampNanos: Long,
    ): List<MidiEvent> {
        lastStamp = maxOf(lastStamp, timestampNanos)
        return parser.feed(bytes, lastStamp, offset, count)
    }
}

/**
 * One open input port of a device: every byte goes through the device's [Stamper] (so running status is right even
 * while no screen collects) and on to the collector attached now, if any. It lives until the link drops or the
 * device is released, not as long as one collector.
 */
private class LinkReceiver(
    val target: SystemDevice,
    private val stamper: Stamper,
    private val rawLog: ((String) -> Unit)?,
    private val nanoTime: () -> Long,
    private val onGone: (LinkReceiver) -> Unit,
) {
    private val lock = Any()
    private var logUntil = 0L
    private var handle: AutoCloseable? = null
    private var sink: Channel<MidiEvent>? = null
    private var closed = false

    /** Keeps [opened] to close later; closes it now and returns false if the port closed while opening. */
    fun opened(opened: AutoCloseable): Boolean {
        val closeNow =
            synchronized(lock) {
                handle = opened
                closed
            }
        if (closeNow) opened.close()
        return !closeNow
    }

    /** Messages go to [channel] from now on; a channel of a closed receiver ends at once. */
    fun attach(channel: Channel<MidiEvent>) {
        val closeNow =
            synchronized(lock) {
                sink = channel
                closed
            }
        if (closeNow) channel.close()
    }

    fun detach() = synchronized(lock) { sink = null }

    /** Logs the raw bytes for the next [nanos] (debug builds only: [rawLog] is null elsewhere). */
    fun logRawFor(nanos: Long) {
        synchronized(lock) { logUntil = nanoTime() + nanos }
    }

    private fun logRaw(
        bytes: ByteArray,
        offset: Int,
        count: Int,
        timestampNanos: Long,
    ) {
        val log = rawLog ?: return
        if (nanoTime() >= synchronized(lock) { logUntil }) return
        val end = minOf(bytes.size, offset + count) // a bad range is clipped here and fails the flow in onBytes
        val hex =
            (offset.coerceAtLeast(0) until end).joinToString(" ") {
                (bytes[it].toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0')
            }
        log("$timestampNanos $hex")
    }

    fun onBytes(
        bytes: ByteArray,
        offset: Int,
        count: Int,
        timestampNanos: Long,
    ) {
        logRaw(bytes, offset, count, timestampNanos)
        // A platform thread: a bad range fails the collector's flow instead of crashing that thread.
        try {
            val events = stamper.feed(bytes, offset, count, timestampNanos)
            synchronized(lock) { sink }?.let { channel -> events.forEach { channel.trySend(it) } }
        } catch (e: IllegalArgumentException) {
            synchronized(lock) { sink }?.close(e) // first, so the collector sees the error and not a plain end
            close()
        }
    }

    /** The platform closed the port (the device went away). */
    fun onClosed() = close()

    /** Closes the port and ends the attached collector's flow. */
    fun close() {
        val (toClose, channel) =
            synchronized(lock) {
                val first = !closed
                closed = true
                if (first) handle to sink else null
            } ?: return
        onGone(this)
        channel?.close()
        toClose?.close()
    }
}

private const val RAW_LOG_NANOS = 3_000_000_000L // how long after a reader starts the raw bytes are logged
