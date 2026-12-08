package pianoanchor.testing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.InputOpened
import pianoanchor.core.model.LinkDropped
import pianoanchor.core.model.LinkResumed
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiDeviceUnavailableException
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.MidiNote
import pianoanchor.core.ports.MidiDiscoveryPort
import pianoanchor.core.ports.MidiInputPort
import pianoanchor.core.ports.MidiOutputPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.midi.MidiParser

/** MIDI "no velocity sensing" default velocity; test-support only. */
const val DEFAULT_VELOCITY = 64

private const val NOTE_OFF_STATUS = 0x80
private const val NOTE_ON_STATUS = 0x90
private const val STATUS_MIN = 0x80
private val CHANNEL_RANGE = 0..15
private val DATA_RANGE = 0..127

/**
 * In-memory piano for tests; implements both MIDI ports for one wired [device] (listed from the start) and
 * discovery of the devices in [advertised] and [bonded], which are listed once connected.
 * Incoming bytes go through the real `MidiParser` and are stamped with [clock].
 */
class FakePiano(
    val clock: FakeClock = FakeClock(),
    val device: MidiDevice = MidiDevice(id = "fake-piano", name = "Fake Piano"),
) : MidiInputPort,
    MidiOutputPort,
    MidiDiscoveryPort {
    private val devices = MutableStateFlow(listOf(device))
    private val wiredInputOnly = MutableStateFlow(false)
    private val advertisedDevices = MutableStateFlow(emptyList<MidiDevice>())
    private val parser = MidiParser()
    private val collectors = mutableListOf<Collector>()
    private val sentCopies = mutableListOf<ByteArray>()
    private val reconnects = mutableMapOf<String, Job>()
    private val scanned = mutableSetOf<String>()
    private val connected = mutableSetOf<String>()

    /** Devices a [scan] finds (repeats allowed, as with real advertisements) and [connect] can open. */
    var advertised: List<MidiDevice>
        get() = advertisedDevices.value
        set(value) {
            advertisedDevices.value = value
        }

    /** Pianos [known] offers (when not listed) and [connect] can open without a scan, as bonded Bluetooth pianos. */
    var bonded: List<MidiDevice> = emptyList()

    /**
     * Paired devices [otherPaired] offers (when not listed or in [bonded]). [connect] opens one only if it is also
     * [advertised] with a `ble:` id, as a device that turns out to speak BLE MIDI; otherwise it fails.
     */
    var otherPaired: List<MidiDevice> = emptyList()

    /** Every device passed to [connect], in order, whether it succeeded or not. */
    val connectCalls = mutableListOf<MidiDevice>()

    /** When set, [scan] and [connect] fail with [BluetoothUnavailableException] for this reason. */
    var bluetoothProblem: BluetoothUnavailableException.Reason? = null

    /** When set, [connect] fails with [BluetoothUnavailableException] for this reason while [scan] still works. */
    var connectProblem: BluetoothUnavailableException.Reason? = null

    /** Every byte array passed to [send], in order (copies). */
    val sent: List<ByteArray> get() = sentCopies.map { it.copyOf() }

    /** When true, the wired device is listed as an input only: [outputDevices] leaves it out and [send] to it fails. */
    var inputOnly: Boolean
        get() = wiredInputOnly.value
        set(value) {
            wiredInputOnly.value = value
        }

    /** When true, [send] fails with [MidiDeviceUnavailableException] after checking its bytes (gone mid-send). */
    var failSends: Boolean = false

    /** Optional scripted reply: called for each [send]; non-null result is played back as incoming bytes. */
    var replyTo: (ByteArray) -> ByteArray? = { null }

    /** How many `events` flows were opened so far, closed ones included. */
    var opens: Int = 0
        private set

    /**
     * Virtual milliseconds an `events` flow takes to open: `InputOpened` comes after it and messages played meanwhile
     * are dropped, as with a real port.
     */
    var openDelayMs: Long = 0

    private var linkLost = false

    /** How many `events` flows are open now (a real adapter allows one reader per input). */
    val openReaders: Int get() = collectors.size

    override val inputDevices: Flow<List<MidiDevice>> get() = devices

    override val outputDevices: Flow<List<MidiDevice>>
        get() = combine(devices, wiredInputOnly) { all, inputOnly -> if (inputOnly) all - device else all }

    override fun events(device: MidiDevice): Flow<MidiEvent> =
        flow {
            requireListed(device)
            opens++
            if (openDelayMs > 0) delay(openDelayMs)
            val collector = Collector(device.id, Channel(Channel.UNLIMITED))
            collectors.add(collector)
            try {
                emit(InputOpened(clock.nowNanos()))
                for (event in collector.channel) emit(event)
            } finally {
                collectors.remove(collector)
            }
        }

    override suspend fun send(
        device: MidiDevice,
        bytes: ByteArray,
    ) {
        require(bytes.isNotEmpty()) { "MIDI message must not be empty" }
        require((bytes[0].toInt() and BYTE_MASK) >= STATUS_MIN) { "MIDI message must start with a status byte" }
        requireListed(device)
        if (failSends || (inputOnly && device.id == this.device.id)) throw MidiDeviceUnavailableException(device.id)
        val copy = bytes.copyOf()
        sentCopies.add(copy)
        replyTo(copy.copyOf())?.let(::play)
    }

    override fun scan(): Flow<List<MidiDevice>> =
        flow {
            requireBluetooth()
            val alreadyListed = devices.value.map { it.id }.toSet()
            val found = LinkedHashMap<String, MidiDevice>()
            emit(emptyList())
            withTimeoutOrNull(Tunables.BLE_SCAN_TIMEOUT_MS) {
                advertisedDevices.collect { all ->
                    val new = all.filter { it.id !in alreadyListed && found.put(it.id, it) == null }
                    scanned += new.map { it.id }
                    if (new.isNotEmpty()) emit(found.values.toList())
                }
            }
        }

    /**
     * Lists [device] if a [scan] found it or it is [advertised] with a `ble:` id (opened without a scan); the fake
     * connects at once.
     */
    override suspend fun connect(device: MidiDevice) {
        connectCalls += device
        requireBluetooth()
        connectProblem?.let { throw BluetoothUnavailableException(it) }
        val openable =
            device.id in scanned ||
                (device.id.startsWith("ble:") && advertisedDevices.value.any { it.id == device.id }) ||
                bonded.any { it.id == device.id }
        if (!openable) throw MidiDeviceUnavailableException(device.id)
        reconnects.remove(device.id)?.cancel()
        connected += device.id
        list(device)
    }

    /** Cancels a pending reconnect of [device] and, if it was connected, removes it from both device lists. */
    override suspend fun disconnect(device: MidiDevice) {
        reconnects.remove(device.id)?.cancel()
        if (connected.remove(device.id)) unlist(device)
    }

    override suspend fun known(): List<MidiDevice> =
        if (bluetoothProblem !=
            null
        ) {
            emptyList()
        } else {
            bonded.filter { known -> devices.value.none { it.id == known.id } }
        }

    override suspend fun otherPaired(): List<MidiDevice> =
        if (bluetoothProblem != null) {
            emptyList()
        } else {
            otherPaired
                .filter { other -> devices.value.none { it.id == other.id } && bonded.none { it.id == other.id } }
                .distinctBy { it.id }
        }

    /**
     * The link of connected [device] drops: it leaves both device lists and its open `events` flows complete.
     * Like a real adapter, the fake lists it again in [scope] after `Tunables.BLE_RECONNECT_INITIAL_MS`.
     */
    fun drop(
        device: MidiDevice,
        scope: CoroutineScope,
    ) {
        unlist(device)
        reconnects[device.id] =
            scope.launch {
                delay(Tunables.BLE_RECONNECT_INITIAL_MS)
                reconnects.remove(device.id)
                list(device)
            }
    }

    /**
     * The wired device's link drops: open `events` flows get a `LinkDropped` stamped now; [play] reaches nobody until
     * [resumeLink]. Does nothing while the link is already lost.
     */
    fun loseLink() {
        if (!isListed() || linkLost) return
        linkLost = true
        val dropped = LinkDropped(clock.nowNanos())
        collectors.filter { it.deviceId == device.id }.forEach { it.channel.trySend(dropped) }
    }

    /** The lost link is back: open `events` flows get `LinkResumed`, then `InputOpened`. Does nothing unless lost. */
    fun resumeLink() {
        if (!isListed() || !linkLost) return
        linkLost = false
        parser.reset()
        val resumed = LinkResumed(clock.nowNanos())
        collectors.filter { it.deviceId == device.id }.forEach {
            it.channel.trySend(resumed)
            it.channel.trySend(InputOpened(resumed.timestampNanos))
        }
    }

    /** `loseLink()` then `resumeLink()` at once (a drop that is ridden out with no gap). */
    fun dropLink() {
        loseLink()
        resumeLink()
    }

    /**
     * Plays raw bytes to the open `events` flows of [device], as if the wired piano sent them now; [stampNanos] is
     * the events' timestamp, earlier than now for a message a Bluetooth link delivered late.
     */
    fun play(
        bytes: ByteArray,
        stampNanos: Long = clock.nowNanos(),
    ) {
        if (!isListed() || linkLost) return
        parser.feed(bytes, stampNanos).forEach { event ->
            collectors.filter { it.deviceId == device.id }.forEach { it.channel.trySend(event) }
        }
    }

    /** Shortcut for a Note On (status 0x90 + [channel]). */
    fun press(
        note: MidiNote,
        velocity: Int = DEFAULT_VELOCITY,
        channel: Int = 0,
        stampNanos: Long = clock.nowNanos(),
    ) = playChannelMessage(NOTE_ON_STATUS, note, velocity, channel, stampNanos)

    /** Shortcut for a Note Off (status 0x80 + [channel], release velocity [velocity]). */
    fun release(
        note: MidiNote,
        velocity: Int = DEFAULT_VELOCITY,
        channel: Int = 0,
    ) = playChannelMessage(NOTE_OFF_STATUS, note, velocity, channel, clock.nowNanos())

    /** Removes the wired device from both device lists and completes its open `events` flows. */
    fun unplug() = unlist(device)

    /**
     * Lists the wired device under [name], same id, as Android does when only its metadata changes: open `events`
     * flows carry on and messages still arrive.
     */
    fun rename(name: String) = devices.update { all -> all.filterNot { it.id == device.id } + device.copy(name = name) }

    /** Lists the wired device again (starts plugged in) on a fresh link: parser state is reset. */
    fun plugIn() {
        parser.reset()
        list(device)
    }

    private fun list(listed: MidiDevice) =
        devices.update { all -> if (all.any { it.id == listed.id }) all else all + listed }

    /** The wired device is listed, under its own name or a [rename]d one. */
    private fun isListed() = devices.value.any { it.id == device.id }

    private fun unlist(gone: MidiDevice) {
        if (gone.id == device.id) linkLost = false // a lost link that ends is gone; a new listing starts fresh
        devices.update { all -> all.filterNot { it.id == gone.id } }
        collectors.filter { it.deviceId == gone.id }.forEach { it.channel.close() }
    }

    private fun requireBluetooth() {
        bluetoothProblem?.let { throw BluetoothUnavailableException(it) }
    }

    private fun playChannelMessage(
        status: Int,
        note: MidiNote,
        velocity: Int,
        channel: Int,
        stampNanos: Long,
    ) {
        require(channel in CHANNEL_RANGE) { "channel must be in $CHANNEL_RANGE, was $channel" }
        require(velocity in DATA_RANGE) { "velocity must be in $DATA_RANGE, was $velocity" }
        play(byteArrayOf((status + channel).toByte(), note.number.toByte(), velocity.toByte()), stampNanos)
    }

    private fun requireListed(requested: MidiDevice) {
        if (devices.value.none { it.id == requested.id }) throw MidiDeviceUnavailableException(requested.id)
    }

    private class Collector(
        val deviceId: String,
        val channel: Channel<MidiEvent>,
    )

    private companion object {
        const val BYTE_MASK = 0xFF
    }
}
