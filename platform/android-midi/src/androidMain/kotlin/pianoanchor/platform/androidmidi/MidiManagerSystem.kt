package pianoanchor.platform.androidmidi

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import pianoanchor.core.model.BluetoothUnavailableException
import pianoanchor.core.model.BluetoothUnavailableException.Reason
import pianoanchor.core.model.ExcludeFromCoverage
import pianoanchor.core.ports.SettingsRepositoryPort
import kotlin.coroutines.resume

private const val GLUE = "thin android.media.midi glue; verified by the 1.4m owner test on a Pixel"

/** Logcat tag of the MIDI and Bluetooth LE glue (docs/debugging.md); debug and info lines are stripped from release. */
private const val TAG = "PianoAnchorMidi"

/** Service UUID that Bluetooth LE MIDI devices advertise (BLE MIDI specification). */
private const val BLE_MIDI_SERVICE_UUID = "03B80E5A-EDE8-4B33-A751-6CE34EC4C700"

/**
 * Creates the adapter over the system MIDI service of [context]; [settings] tells it the piano connected last, which
 * `known()` offers. It lives as long as the app: Bluetooth LE devices it connected are reopened after a drop in a
 * scope of its own.
 */
@ExcludeFromCoverage(GLUE)
public fun AndroidMidiAdapter(
    context: Context,
    settings: SettingsRepositoryPort,
): AndroidMidiAdapter =
    AndroidMidiAdapter(
        MidiManagerSystem(context),
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
        lastPiano = settings::lastPianoOrNull,
    )

/**
 * [MidiSystem] over `MidiManager`. Lists byte-stream (MIDI 1.0) devices only. One device callback, registered for
 * the life of this object (the adapter is app-scoped), keeps [devices] current, so reading it costs nothing.
 * Callbacks run on the main looper; received bytes arrive on Android's binder threads. On a device without the
 * MIDI feature it lists nothing. Logs device changes, opens and Bluetooth LE activity under [TAG].
 */
@ExcludeFromCoverage(GLUE)
@Suppress("TooManyFunctions") // One method per MidiSystem member.
internal class MidiManagerSystem(
    context: Context,
) : MidiSystem {
    private val context: Context = context.applicationContext ?: context
    private val manager: MidiManager? = context.getSystemService(MidiManager::class.java)
    private val bluetooth: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val handler = Handler(Looper.getMainLooper())
    private val executor = context.mainExecutor
    private val list = MutableStateFlow<List<SystemDevice>>(emptyList())

    override val devices: StateFlow<List<SystemDevice>> = list

    init {
        if (manager == null) Log.w(TAG, "no MidiManager: this device lacks the MIDI feature")
        manager?.let { manager ->
            register(
                manager,
                object : MidiManager.DeviceCallback() {
                    override fun onDeviceAdded(device: MidiDeviceInfo) {
                        Log.i(TAG, "device ${device.id} added")
                        refresh(manager)
                    }

                    override fun onDeviceRemoved(device: MidiDeviceInfo) {
                        Log.i(TAG, "device ${device.id} removed")
                        refresh(manager)
                    }
                },
            )
            refresh(manager) // after registering, so no change between the snapshot and the callback is missed
        }
    }

    override suspend fun openInput(
        device: SystemDevice,
        onBytes: (ByteArray, Int, Int, Long) -> Unit,
        onClosed: () -> Unit,
    ): AutoCloseable? {
        val manager = manager ?: return null
        val receiver =
            object : MidiReceiver() {
                override fun onSend(
                    msg: ByteArray,
                    offset: Int,
                    count: Int,
                    timestamp: Long,
                ) = onBytes(msg, offset, count, timestamp)
            }
        // Registered before opening: a removal while the device is being opened is still seen.
        val removal =
            object : MidiManager.DeviceCallback() {
                override fun onDeviceRemoved(info: MidiDeviceInfo) {
                    if (info.id == device.systemId) {
                        Log.i(TAG, "input of device ${device.systemId} closed: the device went away")
                        onClosed()
                    }
                }
            }
        register(manager, removal)
        return openPort(manager, device) { it.openOutputPort(0) }
            ?.let { (opened, port) ->
                port.connect(receiver)
                Log.i(TAG, "input of device ${device.systemId} open")
                AutoCloseable {
                    Log.i(TAG, "input of device ${device.systemId} closing")
                    manager.unregisterDeviceCallback(removal)
                    port.disconnect(receiver)
                    port.close()
                    opened.close()
                }
            }.also {
                if (it == null) {
                    Log.w(TAG, "could not open the input of device ${device.systemId}")
                    manager.unregisterDeviceCallback(removal)
                }
            }
    }

    override suspend fun openOutput(device: SystemDevice): SystemSender? {
        val manager = manager ?: return null
        val ports = openPort(manager, device) { it.openInputPort(0) }
        if (ports == null) Log.w(TAG, "could not open the output to device ${device.systemId}")
        return ports?.let { (opened, port) ->
            Log.i(TAG, "output to device ${device.systemId} open")
            object : SystemSender {
                override fun send(
                    bytes: ByteArray,
                    offset: Int,
                    count: Int,
                ) = port.send(bytes, offset, count)

                override fun close() {
                    Log.i(TAG, "output to device ${device.systemId} closing")
                    port.close()
                    opened.close()
                }
            }
        }
    }

    override fun bluetoothProblem(): Reason? =
        when {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT).any {
                context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
            } -> {
                Reason.PERMISSION_DENIED
            }

            manager == null || bluetooth?.isEnabled != true || bluetooth.bluetoothLeScanner == null -> {
                Reason.BLUETOOTH_OFF
            }

            else -> {
                null
            }
        }

    // Callers check bluetoothProblem() first (permissions granted); a race still ends in SecurityException.
    @SuppressLint("MissingPermission")
    override fun scanBluetooth(): Flow<BluetoothAdvertisement> =
        callbackFlow {
            val scanner = bluetooth?.bluetoothLeScanner ?: throw BluetoothUnavailableException(Reason.BLUETOOTH_OFF)
            val seen = mutableSetOf<String>() // addresses logged so far; touched on the main looper only
            val callback =
                object : ScanCallback() {
                    override fun onScanResult(
                        callbackType: Int,
                        result: ScanResult,
                    ) {
                        val advertisement = BluetoothAdvertisement(result.device.address, result.scanRecord?.deviceName)
                        if (seen.add(advertisement.address)) Log.d(TAG, "scan found $advertisement")
                        trySend(advertisement)
                    }

                    override fun onBatchScanResults(results: List<ScanResult>) = results.forEach { onScanResult(0, it) }

                    override fun onScanFailed(errorCode: Int) {
                        Log.w(TAG, "Bluetooth LE scan failed: error $errorCode (ScanCallback.SCAN_FAILED_*)")
                        // Only "no BLE scanning on this device" reads as Bluetooth off; the rest is worth a retry.
                        val reason =
                            if (errorCode == ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED) {
                                Reason.BLUETOOTH_OFF
                            } else {
                                Reason.SCAN_FAILED
                            }
                        close(BluetoothUnavailableException(reason))
                    }
                }
            val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(BLE_MIDI_SERVICE_UUID)).build()
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            try {
                scanner.startScan(listOf(filter), settings, callback)
                Log.d(TAG, "Bluetooth LE scan started")
            } catch (e: SecurityException) {
                Log.w(TAG, "Bluetooth LE scan refused", e)
                throw BluetoothUnavailableException(Reason.PERMISSION_DENIED).apply { initCause(e) }
            } catch (e: IllegalStateException) {
                // Bluetooth was switched off just now
                Log.w(TAG, "Bluetooth LE scan failed to start", e)
                throw BluetoothUnavailableException(Reason.BLUETOOTH_OFF).apply { initCause(e) }
            }
            awaitClose {
                if (bluetooth.isEnabled) scanner.stopScan(callback)
                Log.d(
                    TAG,
                    if (bluetooth.isEnabled) "Bluetooth LE scan stopped" else "Bluetooth LE scan ended: Bluetooth off",
                )
            }
        }

    // Bonded devices need only BLUETOOTH_CONNECT; a revoked permission or a Bluetooth switched off just now ends in
    // an empty list. `uuids` is the service list Android cached when it bonded (or last refreshed) the device.
    @SuppressLint("MissingPermission")
    override fun bondedBluetooth(): List<BluetoothAdvertisement> {
        val adapter = bluetooth
        if (adapter == null || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return try {
            adapter.bondedDevices
                .orEmpty()
                .filter(
                    ::isBondedMidiDevice,
                ).map { BluetoothAdvertisement(it.address, it.name) }
        } catch (e: SecurityException) {
            Log.w(TAG, "listing bonded devices refused", e)
            emptyList()
        }
    }

    // Bonded LE or dual devices with no cached services: the BLE MIDI service may just never have been recorded.
    @SuppressLint("MissingPermission")
    override fun otherBondedBluetooth(): List<BluetoothAdvertisement> {
        val adapter = bluetooth
        if (adapter == null || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        return try {
            adapter.bondedDevices
                .orEmpty()
                .filter(::isBondedUnknownServicesDevice)
                .map { BluetoothAdvertisement(it.address, it.name) }
        } catch (e: SecurityException) {
            Log.w(TAG, "listing bonded devices refused", e)
            emptyList()
        }
    }

    // Called only when bluetoothProblem() is null (permissions granted).
    @SuppressLint("MissingPermission")
    override suspend fun openBluetooth(address: String): AutoCloseable? {
        val manager = manager
        val device = bluetooth?.takeIf { BluetoothAdapter.checkBluetoothAddress(address) }?.getRemoteDevice(address)
        if (manager == null || device == null) {
            // Warnings reach release logs: no Bluetooth address in them (docs/adr/0024-glue-logging.md).
            Log.w(TAG, "cannot open a Bluetooth device: no MIDI service, no adapter or an invalid address")
            return null
        }
        Log.i(TAG, "opening Bluetooth device $address")
        val opened =
            suspendCancellableCoroutine<MidiDevice?> { continuation ->
                manager.openBluetoothDevice(
                    device,
                    { opened -> continuation.resume(opened) { _, value, _ -> value?.close() } },
                    handler,
                )
            }
        if (opened ==
            null
        ) {
            Log.w(TAG, "a Bluetooth device did not open")
        } else {
            Log.i(TAG, "Bluetooth device $address open")
        }
        return opened
    }

    private fun refresh(manager: MidiManager) =
        synchronized(list) {
            list.value = currentInfos(manager).map(::toSystemDevice)
            Log.d(TAG, "devices: ${list.value}")
        }

    /** Opens [device] and one of its ports with [openPort]; null, with nothing left open, if either fails. */
    private suspend fun <P : Any> openPort(
        manager: MidiManager,
        device: SystemDevice,
        openPort: (MidiDevice) -> P?,
    ): Pair<MidiDevice, P>? {
        val opened = open(manager, device) ?: return null
        val port =
            runCatching { openPort(opened) }
                .onFailure {
                    Log.w(TAG, "opening a port of device ${device.systemId} failed", it)
                    opened.close()
                }.getOrThrow()
        if (port == null) opened.close()
        return port?.let { opened to it }
    }

    /** Opens the device that is still listed under [device]'s system id; null if it is gone or fails to open. */
    private suspend fun open(
        manager: MidiManager,
        device: SystemDevice,
    ): MidiDevice? {
        val info = currentInfos(manager).firstOrNull { it.id == device.systemId }
        if (info == null) {
            Log.d(TAG, "device ${device.systemId} is no longer listed") // the caller warns
            return null
        }
        return suspendCancellableCoroutine { continuation ->
            manager.openDevice(
                info,
                { opened -> continuation.resume(opened) { _, value, _ -> value?.close() } },
                handler,
            )
        }
    }

    private fun register(
        manager: MidiManager,
        callback: MidiManager.DeviceCallback,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, executor, callback)
        } else {
            @Suppress("DEPRECATION")
            manager.registerDeviceCallback(callback, handler)
        }
    }

    private fun currentInfos(manager: MidiManager): List<MidiDeviceInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).toList()
        } else {
            @Suppress("DEPRECATION")
            manager.devices.toList()
        }
}

/** A bonded Bluetooth LE (or dual-mode) device whose cached services include the BLE MIDI service. */
@SuppressLint("MissingPermission")
@ExcludeFromCoverage(GLUE)
private fun isBondedMidiDevice(device: BluetoothDevice): Boolean =
    (device.type == BluetoothDevice.DEVICE_TYPE_LE || device.type == BluetoothDevice.DEVICE_TYPE_DUAL) &&
        device.uuids.orEmpty().any { it.uuid.toString().equals(BLE_MIDI_SERVICE_UUID, ignoreCase = true) }

/** A bonded Bluetooth LE (or dual-mode) device whose cached service list is null or empty; never classic-only. */
@SuppressLint("MissingPermission")
@ExcludeFromCoverage(GLUE)
private fun isBondedUnknownServicesDevice(device: BluetoothDevice): Boolean =
    mayBeUnrecordedMidi(
        leOrDual = device.type == BluetoothDevice.DEVICE_TYPE_LE || device.type == BluetoothDevice.DEVICE_TYPE_DUAL,
        serviceUuids = device.uuids?.map { it.uuid.toString() },
    )

@ExcludeFromCoverage(GLUE)
private fun toSystemDevice(info: MidiDeviceInfo): SystemDevice {
    val properties = info.properties
    return SystemDevice(
        systemId = info.id,
        transport =
            when (info.type) {
                MidiDeviceInfo.TYPE_USB -> Transport.USB
                MidiDeviceInfo.TYPE_BLUETOOTH -> Transport.BLUETOOTH
                else -> Transport.OTHER
            },
        inputPorts = info.inputPortCount,
        outputPorts = info.outputPortCount,
        manufacturer = properties.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER),
        product = properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT),
        serial = properties.getString(MidiDeviceInfo.PROPERTY_SERIAL_NUMBER),
        name = properties.getString(MidiDeviceInfo.PROPERTY_NAME),
        bluetoothAddress = bluetoothDevice(properties)?.address,
    )
}

@ExcludeFromCoverage(GLUE)
private fun bluetoothDevice(properties: Bundle): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        properties.getParcelable(MidiDeviceInfo.PROPERTY_BLUETOOTH_DEVICE, BluetoothDevice::class.java)
    } else {
        @Suppress("DEPRECATION")
        properties.getParcelable(MidiDeviceInfo.PROPERTY_BLUETOOTH_DEVICE) as? BluetoothDevice
    }
