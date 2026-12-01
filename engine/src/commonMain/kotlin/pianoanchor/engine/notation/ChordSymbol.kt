package pianoanchor.engine.notation

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage

private val SHARP_NAMES = "C C# D D# E F F# G G# A A# B".split(" ")
private val FLAT_NAMES = "C Db D Eb E F Gb G Ab A Bb B".split(" ")

/**
 * The chord's symbol: its root letter, spelled as [key] does (flats in a flat key, sharps in every other), then "m" for
 * a minor chord or "7" for a dominant 7th ("C", "Am", "G7"). Music notation, so not translated.
 */
public fun ChordMark.symbol(key: KeySignature): String {
    val names = if (key.sharps < 0) FLAT_NAMES else SHARP_NAMES
    val suffix =
        when (quality) {
            ChordQuality.MAJOR -> ""
            ChordQuality.MINOR -> "m"
            ChordQuality.DOMINANT_7 -> "7"
        }
    return names[root] + suffix
}

/** The symbol of each chord mark of [passage], with the number of the bar it starts in. */
internal fun chordSymbols(
    passage: Passage,
    bars: List<EngravedBar>,
): List<EngravedChordSymbol> =
    passage.chords.map { mark ->
        val bar = bars.lastOrNull { it.startTicks <= mark.onsetTicks } ?: bars.first()
        EngravedChordSymbol(mark.onsetTicks, bar.number, mark.symbol(passage.keySignature))
    }
