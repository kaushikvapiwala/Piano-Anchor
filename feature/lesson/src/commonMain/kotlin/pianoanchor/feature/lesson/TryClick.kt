package pianoanchor.feature.lesson

import kotlinx.coroutines.delay
import pianoanchor.core.ports.ClockPort
import pianoanchor.core.ports.MetronomePort
import pianoanchor.engine.lesson.TryPulse
import pianoanchor.engine.matcher.beatNanos

private const val NANOS_PER_MILLI = 1_000_000L
private const val MIN_COUNT_IN_CLICKS = 4

/**
 * Starts [metronome] at [pulse] and counts in whole bars of at least four clicks (one bar in 4/4, two in 6/8 and 3/4),
 * the last three numbered "3, 2, 1" (each reported to [onNumeral], then null), so the first note lands on a downbeat.
 * [onAccepting] runs half a beat before the first beat: a first beat played a little early still counts. The caller
 * stops the click.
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
    val bars = (MIN_COUNT_IN_CLICKS + pulse.beatsPerBar - 1) / pulse.beatsPerBar
    val clicks = bars * pulse.beatsPerBar
    // The click starts a beat from now, then the count-in clicks, the last three numbered.
    delay(beatMs)
    for (i in 1..clicks) {
        val numeral = clicks + 1 - i
        onNumeral(numeral.takeIf { n -> n < MIN_COUNT_IN_CLICKS })
        if (i < clicks) {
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
