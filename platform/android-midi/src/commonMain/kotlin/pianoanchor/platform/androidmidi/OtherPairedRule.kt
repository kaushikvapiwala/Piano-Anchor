package pianoanchor.platform.androidmidi

/**
 * Whether a bonded Bluetooth device may be a piano Android never recorded as MIDI: it speaks LE ([leOrDual], so not a
 * classic-only Bluetooth Audio peer) and its cached service list ([serviceUuids]) is null or empty. A device that
 * lists services is either a `known()` piano (BLE MIDI present) or not a piano at all.
 */
internal fun mayBeUnrecordedMidi(
    leOrDual: Boolean,
    serviceUuids: Collection<String>?,
): Boolean = leOrDual && serviceUuids.isNullOrEmpty()
