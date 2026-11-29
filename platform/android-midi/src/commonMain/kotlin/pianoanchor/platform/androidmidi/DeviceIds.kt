package pianoanchor.platform.androidmidi

import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiTransport
import pianoanchor.core.model.UNSTABLE_DEVICE_ID_PREFIX

/** Display name when Android reports neither a name nor a product (UI string resource comes with the monitor). */
internal const val FALLBACK_DEVICE_NAME = "MIDI device"

/** A platform device with the [MidiDevice] the ports list it as. */
internal data class ListedDevice(
    val system: SystemDevice,
    val device: MidiDevice,
)

/**
 * Gives each platform device a stable id (see `docs/protocols/android-midi.md`):
 * `usb:<manufacturer>/<product>/<serial>`, `ble:<ADDRESS>`, else `sys:<systemId>`. Devices are taken in
 * [SystemDevice.systemId] order (Android numbers connections in order, so the earlier one keeps its id) and a device
 * whose id is already taken gets `#<systemId>` appended until it is unique. Ids are computed over the whole list,
 * so input and output listings agree. The result is in [SystemDevice.systemId] order.
 */
internal fun identify(devices: List<SystemDevice>): List<ListedDevice> {
    val taken = mutableSetOf<String>()
    return devices.sortedBy { it.systemId }.map { system ->
        var id = baseId(system)
        while (!taken.add(id)) id = "$id#${system.systemId}"
        ListedDevice(system, MidiDevice(id = id, name = displayName(system), transport = system.transport.toModel()))
    }
}

/** The id of the Bluetooth device at [address]: `ble:<ADDRESS>`, so it is the same before and after connecting. */
internal fun bluetoothId(address: String): String = "$BLUETOOTH_ID_PREFIX${address.uppercase()}"

/** The Bluetooth device this advertisement (or bond) stands for: `ble:<ADDRESS>`, the name or a placeholder. */
internal fun BluetoothAdvertisement.toDevice(): MidiDevice =
    MidiDevice(bluetoothId(address), name.present() ?: FALLBACK_DEVICE_NAME, MidiTransport.BLUETOOTH)

private const val BLUETOOTH_ID_PREFIX = "ble:"

/** The address in a Bluetooth device [id] (`ble:<ADDRESS>`), or null for any other id. */
internal fun bluetoothAddressOf(id: String): String? =
    id.removePrefix(BLUETOOTH_ID_PREFIX).takeIf { id.startsWith(BLUETOOTH_ID_PREFIX) && it.isNotBlank() }

private fun baseId(device: SystemDevice): String {
    val manufacturer = device.manufacturer.present()
    val product = device.product.present()
    val serial = device.serial.present()
    val address = device.bluetoothAddress.present()
    return when {
        device.transport == Transport.USB && manufacturer != null && product != null && serial != null -> {
            "usb:$manufacturer/$product/$serial"
        }

        device.transport == Transport.BLUETOOTH && address != null -> {
            bluetoothId(address)
        }

        else -> {
            "$UNSTABLE_DEVICE_ID_PREFIX${device.systemId}"
        }
    }
}

private fun displayName(device: SystemDevice): String =
    device.name.present() ?: device.product.present() ?: FALLBACK_DEVICE_NAME

internal fun String?.present(): String? = this?.takeIf { it.isNotBlank() }

private fun Transport.toModel(): MidiTransport =
    when (this) {
        Transport.USB -> MidiTransport.USB
        Transport.BLUETOOTH -> MidiTransport.BLUETOOTH
        Transport.OTHER -> MidiTransport.OTHER
    }
