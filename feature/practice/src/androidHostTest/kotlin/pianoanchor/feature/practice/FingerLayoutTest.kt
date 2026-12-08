package pianoanchor.feature.practice

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerLayoutTest {
    @Test
    fun whiteKeyWithNoLettersLiftsTheFullBadge30Dp() {
        val placement = badgePlacement(black = false, keyHeight = 120.dp, lettersHeight = 0.dp)
        assertEquals(BadgePlacement(30.dp, 26.dp, lettersShown = true), placement)
    }

    @Test
    fun blackKeyWithSharpOverFlatOn46DpKeyGetsTheCrowdedBadgeAboveTheLetters() {
        val placement = badgePlacement(black = true, keyHeight = 46.dp, lettersHeight = 24.dp)
        assertEquals(18.dp, placement.diameter)
        assertEquals(28.dp, placement.bottom)
        assertTrue(placement.lettersShown)
    }

    @Test
    fun atFontScale1Point3AShortBlackKeyHidesItsLettersInsteadOfOverlapping() {
        val placement = badgePlacement(black = true, keyHeight = 46.dp, lettersHeight = 32.dp)
        assertFalse(placement.lettersShown)
        assertEquals(18.dp, placement.bottom)
        assertEquals(26.dp, placement.diameter)
    }

    @Test
    fun aTallBlackKeyKeepsTheFullBadge() {
        val placement = badgePlacement(black = true, keyHeight = 90.dp, lettersHeight = 24.dp)
        assertEquals(BadgePlacement(28.dp, 26.dp, lettersShown = true), placement)
    }

    @Test
    fun aKeyTooShortForAnyBadgeStaysInsideTheKey() {
        val placement = badgePlacement(black = true, keyHeight = 10.dp, lettersHeight = 0.dp)
        assertEquals(0.dp, placement.bottom)
    }

    @Test
    fun laneTopRoomIsZeroWithNoFingers() = assertEquals(0.dp, laneTopRoom(0.dp, looped = false))

    @Test
    fun laneTopRoomFitsAThreeNoteStack() = assertEquals(60.dp, laneTopRoom(60.dp, looped = false))

    @Test
    fun laneTopRoomAddsTheBracketGapStrokeAndLabelWhenLooped() = assertEquals(88.dp, laneTopRoom(60.dp, looped = true))
}
