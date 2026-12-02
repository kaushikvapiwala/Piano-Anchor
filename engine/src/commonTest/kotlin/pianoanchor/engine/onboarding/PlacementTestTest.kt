package pianoanchor.engine.onboarding

import pianoanchor.core.model.Band
import pianoanchor.engine.content.Curriculum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlacementTestTest {
    @Test
    fun startsWithUnit0() = assertEquals(0, PlacementTest.next(emptyList()))

    @Test
    fun goodPasses() {
        assertTrue(PlacementTest.passes(Band.GOOD))
        assertTrue(PlacementTest.passes(Band.CLEAN))
    }

    @Test
    fun keepPractisingFails() = assertFalse(PlacementTest.passes(Band.KEEP_PRACTISING))

    @Test
    fun stopsAtFirstFailure() {
        val bands = listOf(Band.CLEAN, Band.KEEP_PRACTISING)
        assertNull(PlacementTest.next(bands))
        assertEquals(1, PlacementTest.startUnit(bands))
    }

    @Test
    fun passedPiecesLeadToTheNext() {
        assertEquals(1, PlacementTest.next(listOf(Band.GOOD)))
        assertEquals(3, PlacementTest.next(listOf(Band.GOOD, Band.CLEAN, Band.GOOD)))
    }

    @Test
    fun allSeventeenPassedStartsAt17() {
        val bands = List(17) { Band.GOOD }
        assertNull(PlacementTest.next(bands))
        assertEquals(17, PlacementTest.startUnit(bands))
        assertEquals(17, PlacementTest.passageIds.size)
        assertEquals("builtin:minuet-in-g", PlacementTest.passageIds.last())
        PlacementTest.passageIds.forEach { assertNotNull(Curriculum.passage(it), it) }
    }

    @Test
    fun failingMinuetInGStartsAt16() {
        val bands = List(16) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(16, PlacementTest.startUnit(bands))
        assertEquals(16, PlacementTest.next(List(16) { Band.GOOD }))
        assertEquals("builtin:minuet-in-g", PlacementTest.passageIds[16])
    }

    @Test
    fun failingLanternSongStartsAt15() {
        val bands = List(15) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(15, PlacementTest.startUnit(bands))
        assertEquals("builtin:lantern-song", PlacementTest.passageIds[15])
    }

    @Test
    fun failingOhSusannaStartsAt14() {
        val bands = List(14) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(14, PlacementTest.startUnit(bands))
        assertEquals("builtin:oh-susanna", PlacementTest.passageIds[14])
    }

    @Test
    fun failingRisingChordsStartsAt13() {
        val bands = List(13) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(13, PlacementTest.startUnit(bands))
        assertEquals("builtin:rising-chords", PlacementTest.passageIds[13])
    }

    @Test
    fun failingJoyBothHandsStartsAt12() {
        val bands = List(12) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(12, PlacementTest.startUnit(bands))
        assertEquals("builtin:joy-both-hands", PlacementTest.passageIds[12])
    }

    @Test
    fun failingGreensleevesStartsAt11() {
        val bands = List(11) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(11, PlacementTest.startUnit(bands))
        assertEquals(11, PlacementTest.next(List(11) { Band.GOOD }))
        assertEquals("builtin:greensleeves", PlacementTest.passageIds[11])
    }

    @Test
    fun failingSilentNightStartsAt10() {
        val bands = List(10) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(10, PlacementTest.startUnit(bands))
        assertEquals("builtin:silent-night", PlacementTest.passageIds[10])
    }

    @Test
    fun failingDaisyBellStartsAt9() {
        val bands = List(9) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(9, PlacementTest.startUnit(bands))
        assertEquals("builtin:daisy-bell", PlacementTest.passageIds[9])
    }

    @Test
    fun failingTheUnit8PieceStartsAt8() {
        val bands = List(8) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(8, PlacementTest.startUnit(bands))
        assertEquals("builtin:twinkle-twinkle", PlacementTest.passageIds[8])
    }

    @Test
    fun failingTheUnit7PieceStartsAt7() {
        val bands = List(7) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(7, PlacementTest.startUnit(bands))
        assertEquals(7, PlacementTest.next(List(7) { Band.GOOD }))
    }

    @Test
    fun failingTheUnit6PieceStartsAt6() {
        val bands = List(6) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(6, PlacementTest.startUnit(bands))
        assertEquals(6, PlacementTest.next(List(6) { Band.GOOD }))
    }

    @Test
    fun failingTheUnit5PieceStartsAt5() {
        val bands = List(5) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(5, PlacementTest.startUnit(bands))
        assertEquals(5, PlacementTest.next(List(5) { Band.GOOD }))
    }

    @Test
    fun failingTheUnit4PieceStartsAt4() {
        val bands = List(4) { Band.GOOD } + Band.KEEP_PRACTISING
        assertNull(PlacementTest.next(bands))
        assertEquals(4, PlacementTest.startUnit(bands))
        assertEquals(4, PlacementTest.next(List(4) { Band.GOOD }))
    }

    @Test
    fun firstFailedStartsAt0() {
        val bands = listOf(Band.KEEP_PRACTISING)
        assertNull(PlacementTest.next(bands))
        assertEquals(0, PlacementTest.startUnit(bands))
    }

    @Test
    fun sameBandsSameStart() {
        val bands = listOf(Band.CLEAN, Band.GOOD, Band.KEEP_PRACTISING)
        assertEquals(PlacementTest.startUnit(bands), PlacementTest.startUnit(bands.toList()))
        assertEquals(2, PlacementTest.startUnit(bands))
    }
}
