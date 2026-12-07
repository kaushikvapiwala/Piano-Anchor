package pianoanchor.feature.practice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import pianoanchor.core.model.ControlChange
import pianoanchor.core.model.MidiEvent
import pianoanchor.core.model.Passage
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.SettingsRepositoryPort
import pianoanchor.engine.Tunables
import pianoanchor.engine.midi.PedalTapDetector
import pianoanchor.engine.midi.SUSTAIN_CONTROLLER
import pianoanchor.engine.midi.StartKey
import pianoanchor.engine.midi.StartKeyTap

/** The shared button and pedal start for one prepared timed run. */
internal class GuidedRunStart(
    private val settings: SettingsRepositoryPort,
) {
    private val pedalControlOn = MutableStateFlow(false)

    /** Whether the piano's reader is open, so a pedal tap is heard: the hint waits for it. */
    val listening = MutableStateFlow(false)
    private val detector = PedalTapDetector()
    private val startKey = MutableStateFlow<Int?>(null)
    private var keyTap: StartKeyTap? = null
    private var signal: CompletableDeferred<Unit>? = null
    private var sustainHeld = false
    private var mustRelease = false

    fun pedalHint(state: Flow<PracticeState>): Flow<Boolean> =
        combine(pedalControlOn, listening, state) { enabled, ears, current ->
            enabled && ears && current.phase == RunPhase.PREPARED && current.passage.pedal.isEmpty()
        }

    fun keyHint(state: Flow<PracticeState>): Flow<Int?> =
        combine(startKey, state) { key, current ->
            key?.takeIf {
                current.phase == RunPhase.PREPARED && StartKey.safeFor(it, current.passage, current.tap != null)
            }
        }

    /** Tracks presses in all phases. A non-null result consumes a safe shortcut event during preparation. */
    fun keyEvent(
        event: MidiEvent,
        preparedPassage: Passage? = null,
    ): Boolean? {
        val tap = keyTap ?: return null
        val completed = tap.onEvent(event)
        val key = checkNotNull(startKey.value)
        return completed.takeIf {
            preparedPassage != null && tap.matches(event) && StartKey.safeFor(key, preparedPassage)
        }
    }

    fun pedalStartsRun(passage: Passage): Boolean = pedalControlOn.value && passage.pedal.isEmpty()

    suspend fun watchSettings() {
        try {
            settings.settings.collect {
                pedalControlOn.value = it.pedalControlOn
                if (startKey.value != it.startKey) {
                    keyTap = it.startKey?.let(::StartKeyTap)
                    startKey.value = it.startKey
                }
            }
        } catch (_: StorageUnavailableException) {
            pedalControlOn.value = false
            startKey.value = null
            keyTap = null
        }
    }

    fun prepare(): CompletableDeferred<Unit> {
        mustRelease = sustainHeld
        detector.reset()
        keyTap?.reset()
        return CompletableDeferred<Unit>().also { signal = it }
    }

    fun start(): Boolean {
        val pending = signal ?: return false
        signal = null
        return pending.complete(Unit)
    }

    fun cancel() {
        signal?.cancel()
        signal = null
        keyTap = startKey.value?.let(::StartKeyTap)
    }

    /** Whether the sustain pedal is down as far as the runs have seen. */
    val sustainDown: Boolean get() = sustainHeld

    fun trackSustain(event: MidiEvent) {
        if (event !is ControlChange || event.controller != SUSTAIN_CONTROLLER) return
        when {
            event.value >= Tunables.PEDAL_DOWN_VALUE -> sustainHeld = true
            event.value < Tunables.PEDAL_UP_VALUE -> sustainHeld = false
        }
    }

    fun linkResumed() {
        mustRelease = mustRelease || sustainHeld
        detector.reset()
    }

    fun tapped(event: ControlChange): Boolean {
        if (!mustRelease) return detector.onEvent(event)
        if (!sustainHeld) mustRelease = false
        return false
    }
}
