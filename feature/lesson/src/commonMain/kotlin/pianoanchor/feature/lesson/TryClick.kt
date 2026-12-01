package pianoanchor.feature.lesson

import kotlinx.coroutines.delay
import pianoanchor.core.ports.ClockPort
import pianoanchor.core.ports.MetronomePort
import pianoanchor.engine.lesson.TryPulse
import pianoanchor.engine.matcher.beatNanos

private const val NANOS_PER_MILLI = 1_000_000L
private const val COUNT_IN_CLICKS = 4

/**
 * Starts [metronome] at [pulse] and counts four clicks in ("3, 2, 1", each reported to [onNumeral], then null). [onAccepting]
 * runs half a beat before the first beat: a first beat played a little early still counts. The caller stops the click.
 */
internal suspend fun countIn(
    metronome: MetronomePort,
    time: ClockPort,
    pulse: TryPulse,
    onNumeral: (Int?) -> Unit,
    onAccepting: () -> Unit,
) {
    val beat = beatNanos(pulse.bpm)
    metronome.start(time.nowNanos() + beat, beat, pulse.beatsPerBar)
    val beatMs = beat / NANOS_PER_MILLI
    // The count-in is four clicks: the click starts a beat from now, then four clicks, the last three numbered.
    delay(beatMs)
    for (i in 1..COUNT_IN_CLICKS) {
        val numeral = COUNT_IN_CLICKS + 1 - i
        onNumeral(numeral.takeIf { n -> n < COUNT_IN_CLICKS })
        if (i < COUNT_IN_CLICKS) {
            delay(beatMs)
        } else {
            // A first beat played a little early still counts: notes count from half a beat before it.
            delay(beatMs - beatMs / 2)
            onAccepting()
            delay(beatMs / 2)
        }
    }
    onNumeral(null)
}
