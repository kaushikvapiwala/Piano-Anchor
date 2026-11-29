package pianoanchor.platform.androidmidi

import kotlinx.coroutines.flow.first
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.SettingsRepositoryPort

/** The piano remembered in the settings, or null when none is or the store can't be read (so callers never fail). */
internal suspend fun SettingsRepositoryPort.lastPianoOrNull(): MidiDevice? =
    try {
        settings.first().lastPiano
    } catch (_: StorageUnavailableException) {
        null
    }
