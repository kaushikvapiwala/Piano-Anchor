package pianoanchor.platform.androidmidi

/** Service UUID that Bluetooth LE MIDI devices advertise and list in their cached services (BLE MIDI specification). */
internal const val BLE_MIDI_SERVICE_UUID = "03B80E5A-EDE8-4B33-A751-6CE34EC4C700"

/** What a bonded Bluetooth device may be for this app. */
internal enum class BondedKind {
    /** Its cached services include the BLE MIDI service: `known()`. */
    KNOWN_MIDI,

    /** LE or dual-mode with no cached services: Android may just never have recorded MIDI; `otherPaired()`. */
    MAY_BE_MIDI,

    /** Classic-only (Bluetooth Audio) or an LE device whose services are cached without MIDI. */
    NOT_OFFERED,
}

/** The one place that decides from a bonded device's type ([leOrDual]) and cached [serviceUuids] what it may be. */
internal fun classifyBonded(
    leOrDual: Boolean,
    serviceUuids: Collection<String>?,
): BondedKind =
    when {
        !leOrDual -> BondedKind.NOT_OFFERED
        serviceUuids.isNullOrEmpty() -> BondedKind.MAY_BE_MIDI
        serviceUuids.any { it.equals(BLE_MIDI_SERVICE_UUID, ignoreCase = true) } -> BondedKind.KNOWN_MIDI
        else -> BondedKind.NOT_OFFERED
    }
