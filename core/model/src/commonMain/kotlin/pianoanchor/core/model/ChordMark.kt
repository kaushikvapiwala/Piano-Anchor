package pianoanchor.core.model

private val PITCH_CLASSES = 0..11

/** The kinds of chord a chord line uses: a major or minor triad, or a major triad with a minor seventh. */
public enum class ChordQuality { MAJOR, MINOR, DOMINANT_7 }

/**
 * One chord of a chord line: from [onsetTicks] (>= 0) until the next chord, a chord on [root] (pitch class 0..11,
 * C = 0) of [quality].
 */
public data class ChordMark(
    val onsetTicks: Int,
    val root: Int,
    val quality: ChordQuality,
) {
    init {
        require(onsetTicks >= 0) { "chord at $onsetTicks ticks must not have a negative onset" }
        require(root in PITCH_CLASSES) { "chord root must be a pitch class in $PITCH_CLASSES, was $root" }
    }
}

private const val SEMITONES_PER_OCTAVE = 12
private const val MAJOR_THIRD = 4
private const val MINOR_THIRD = 3
private const val FIFTH = 7
private const val MINOR_SEVENTH = 10

/** The pitch classes of this chord (major: root, +4, +7; minor: root, +3, +7; dominant 7: root, +4, +7, +10). */
public fun ChordMark.tones(): Set<Int> {
    val intervals =
        when (quality) {
            ChordQuality.MAJOR -> listOf(0, MAJOR_THIRD, FIFTH)
            ChordQuality.MINOR -> listOf(0, MINOR_THIRD, FIFTH)
            ChordQuality.DOMINANT_7 -> listOf(0, MAJOR_THIRD, FIFTH, MINOR_SEVENTH)
        }
    return intervals.mapTo(LinkedHashSet()) { (root + it) % SEMITONES_PER_OCTAVE }
}
