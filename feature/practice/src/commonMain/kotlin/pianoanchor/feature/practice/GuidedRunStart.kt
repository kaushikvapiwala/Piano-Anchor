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

/** The shared button and pedal start for one prepared timed run. */
internal class GuidedRunStart(
    private val settings: SettingsRepositoryPort,
) {
    private val pedalControlOn = MutableStateFlow(false)
    private val detector = PedalTapDetector()
    private var signal: CompletableDeferred<Unit>? = null
    private var sustainHeld = false
    private var mustRelease = false

    fun pedalHint(state: Flow<PracticeState>): Flow<Boolean> =
        combine(pedalControlOn, state) { enabled, current ->
            enabled && current.phase == RunPhase.PREPARED && current.passage.pedal.isEmpty()
        }

    fun pedalStartsRun(passage: Passage): Boolean = pedalControlOn.value && passage.pedal.isEmpty()

    suspend fun watchSettings() {
        try {
            settings.settings.collect { pedalControlOn.value = it.pedalControlOn }
        } catch (_: StorageUnavailableException) {
            pedalControlOn.value = false
        }
    }

    fun prepare(): CompletableDeferred<Unit> {
        mustRelease = sustainHeld
        detector.reset()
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
    }

    fun trackSustain(event: MidiEvent) {
        if (event !is ControlChange || event.controller != SUSTAIN_CONTROLLER) return
        when {
            event.value >= Tunables.PEDAL_DOWN_VALUE -> sustainHeld = true
            event.value < Tunables.PEDAL_UP_VALUE -> sustainHeld = false
        }
    }

    /** The link dropped: a pedal release sent meanwhile is lost, so no pedal counts as held until it is seen again. */
    fun linkLost() {
        sustainHeld = false
        mustRelease = false
        detector.reset()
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
