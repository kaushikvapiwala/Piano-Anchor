package pianoanchor.feature.practice

/**
 * Pulses of lead-in in these ViewModel tests: a 4/4 piece on the 60 % rung runs below 60 pulses a minute (48), which
 * counts in two bars (`Tunables.COUNT_IN_TWO_BARS_BELOW_PULSE_BPM`).
 */
internal const val COUNT_IN_BEATS = 8

/** Steps of [COUNT_IN_POLL_MS] a test may wait for a timed run to start playing: 20 s of virtual time at most. */
internal const val COUNT_IN_POLL_LIMIT = 400

/** One wait step, in milliseconds, while a test waits for the count-in to end. */
internal const val COUNT_IN_POLL_MS = 50L
