package pianoanchor.feature.onboarding

import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PROFILE_NAME_MAX_LENGTH
import pianoanchor.engine.Tunables

/** The steps of the first-launch onboarding, in order. */
public enum class OnboardingStep {
    /** "What's your name?": the new learner's name; "Next" creates the learner. */
    NAME,

    /** "Press any key on your piano". */
    CONNECT,

    /** The piano plays C-E-G and the learner echoes it. */
    ECHO,

    /** "Test me" (the played placement test) or "Start from the beginning". */
    START_POINT,
}

/** Where the echo step is. */
public enum class EchoPhase {
    /** The piano is playing C-E-G. */
    PLAYING,

    /** Waiting for the learner's notes (the piano has played, or has no MIDI output). */
    LISTENING,

    /** The last attempt didn't match. */
    MISSED,

    /** The learner echoed C-E-G. */
    PASSED,
}

/** How a key the learner pressed in the echo lights up: accepted by the check, the note that broke it, or neither. */
public enum class KeyFlash { ACCEPTED, WRONG, OTHER }

/**
 * The piece of the placement test being played (or just played): [number] of [total] (1-based, "Piece 1 of 7"), the
 * [passageId] to host, and its [title].
 */
public data class PlacementPiece(
    val number: Int,
    val total: Int,
    val passageId: String,
    val title: String,
)

/** What the learner is told between two pieces of the placement test. */
public enum class PlacementVerdict {
    /** The piece passed and another follows: "Passed, next piece". */
    PASSED,

    /** The test is over: "That's where we'll start". */
    START_HERE,
}

/**
 * What the onboarding shows. In the [OnboardingStep.NAME] step [name] is what was typed (at most
 * `PROFILE_NAME_MAX_LENGTH` characters) and [canContinueName] is false while it is blank. [device] is the piano that
 * sent the first note (null while searching); while searching,
 * [listed] is a connected piano that hasn't sent a note yet (null when none is listed), so the screen can say it is
 * connected and only waits for a key; [pianoListHint] is true once nothing has come for
 * `Tunables.ONBOARDING_CONNECT_HINT_MS`. In the echo step [echo] is where it is, [keysHighlighted] is true when the
 * piano can't play C-E-G itself (no MIDI output) so the screen shows the keys instead, and [misses] counts the attempts
 * that didn't match. [echoAccepted] of C, E, G are ticked; [echoWrong] is the note that broke the attempt and the pitch
 * class that was expected (shown until the next note); [flashing] are the keys lit now (for
 * `Tunables.ECHO_FLASH_MS`); [pedalListening] is true once the echo passed and a pedal tap also leaves the step.
 * [storageFailed] is true when the learner or the start point could not be saved; [finished] is true
 * once it was
 * and the app can open Today. In the start step, [piece] is the piece of the placement test under way (null before
 * "Test me"): while [verdict] is null the app hosts a run of it, then [verdict] says how it went.
 */
public data class OnboardingState(
    val step: OnboardingStep = OnboardingStep.NAME,
    val device: MidiDevice? = null,
    val listed: MidiDevice? = null,
    val pianoListHint: Boolean = false,
    val echo: EchoPhase = EchoPhase.PLAYING,
    val keysHighlighted: Boolean = false,
    val misses: Int = 0,
    val echoAccepted: Int = 0,
    val echoWrong: Pair<MidiNote, Int>? = null,
    val flashing: Map<MidiNote, KeyFlash> = emptyMap(),
    val pedalListening: Boolean = false,
    val storageFailed: Boolean = false,
    val finished: Boolean = false,
    val piece: PlacementPiece? = null,
    val verdict: PlacementVerdict? = null,
    val name: String = "",
) {
    /** "Next" on the name step is enabled once the name isn't blank. */
    val canContinueName: Boolean get() = name.isNotBlank()

    /** True once the echo has been missed often enough to offer Skip. */
    val canSkipEcho: Boolean get() = misses >= Tunables.ONBOARDING_MISSES_BEFORE_SKIP
}
