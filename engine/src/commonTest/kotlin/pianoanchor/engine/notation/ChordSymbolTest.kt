package pianoanchor.engine.notation

import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.NoteText
import pianoanchor.testing.TEST_RIGHTS
import kotlin.test.Test
import kotlin.test.assertEquals

class ChordSymbolTest {
    private fun symbol(
        root: Int,
        quality: ChordQuality,
        key: KeySignature = KeySignature.C,
    ) = ChordMark(0, root, quality).symbol(key)

    @Test
    fun `C major is C`() = assertEquals("C", symbol(0, ChordQuality.MAJOR))

    @Test
    fun `A minor is Am`() = assertEquals("Am", symbol(9, ChordQuality.MINOR, KeySignature(0, KeyMode.MINOR)))

    @Test
    fun `G dominant 7 is G7`() = assertEquals("G7", symbol(7, ChordQuality.DOMINANT_7))

    @Test
    fun `E major is E`() = assertEquals("E", symbol(4, ChordQuality.MAJOR))

    @Test
    fun `B flat in F is spelled with a flat`() = assertEquals("Bb", symbol(10, ChordQuality.MAJOR, KeySignature.F))

    @Test
    fun `F sharp in G is spelled with a sharp`() = assertEquals("F#", symbol(6, ChordQuality.MAJOR, KeySignature.G))

    @Test
    fun `in C and A minor the flat third, sixth and seventh are flats`() {
        val aMinor = KeySignature(0, KeyMode.MINOR)
        assertEquals("Bb", symbol(10, ChordQuality.MAJOR, aMinor))
        assertEquals("Ab", symbol(8, ChordQuality.MAJOR, aMinor))
        assertEquals("Eb", symbol(3, ChordQuality.MAJOR))
        assertEquals("C#m", symbol(1, ChordQuality.MINOR))
        assertEquals("F#", symbol(6, ChordQuality.MAJOR))
    }

    @Test
    fun `sharp keys spell black keys as sharps`() = assertEquals("A#", symbol(10, ChordQuality.MAJOR, KeySignature.G))

    @Test
    fun `every pitch class has a name in a flat key`() =
        assertEquals(
            listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B"),
            (0..11).map { symbol(it, ChordQuality.MAJOR, KeySignature(-3)) },
        )

    @Test
    fun `engraving numbers a symbol before the first full bar as the pickup bar`() {
        val ts = TimeSignature(4, 4)
        val passage =
            Passage(
                id = "test:pickup",
                title = "Pickup",
                steps = NoteText.parseWithPickup("G4q | C5w", ts).steps,
                timeSignature = ts,
                tempoBpm = 80,
                rights = TEST_RIGHTS,
                pickupTicks = TICKS_PER_QUARTER,
                chords = listOf(ChordMark(0, 0, ChordQuality.MAJOR), ChordMark(ts.barTicks, 7, ChordQuality.MAJOR)),
                freeLeftHand = true,
            )

        assertEquals(listOf(0 to "C", 1 to "G"), Engraving.engrave(passage).chordSymbols.map { it.bar to it.text })
    }
}
