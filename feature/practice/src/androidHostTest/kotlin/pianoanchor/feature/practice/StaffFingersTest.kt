package pianoanchor.feature.practice

import pianoanchor.core.model.Passage
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.notation.Engraving
import pianoanchor.engine.notation.Staff
import pianoanchor.testing.TEST_RIGHTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StaffFingersTest {
    private fun passage(text: String) =
        Passage(
            id = "test:staff-fingers",
            title = "Staff fingers",
            steps = NoteText.parse(text, TimeSignature(4, 4)),
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
        )

    @Test
    fun fingersSplitByTheStaffTheirNoteIsOn() {
        val p = passage("[C3/5 E4/3]w")
        val split = fingersByStaff(p, placedNotes(Engraving.engrave(p)), 0)
        assertEquals(mapOf(Staff.TREBLE to listOf(3), Staff.BASS to listOf(5)), split)
    }

    @Test
    fun aNoteTheEngravingDoesNotKnowGoesToTheTrebleStaff() {
        val p = passage("[C3/5 E4/3]w")
        assertEquals(mapOf(Staff.TREBLE to listOf(5, 3)), fingersByStaff(p, emptyMap(), 0))
    }

    @Test
    fun aLowBassStackGrowsTheStaffBox() {
        val p = passage("[C2/5 E2/3 G2/1]w")
        assertTrue(bassFingerRoomDp(p, Engraving.engrave(p)) > 0f)
    }

    @Test
    fun trebleOnlyFingersReserveNoRoom() {
        val p = passage("C4/1h D4/2h")
        assertEquals(0f, bassFingerRoomDp(p, Engraving.engrave(p)))
    }
}
