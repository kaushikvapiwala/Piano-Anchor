package pianoanchor.engine.content

import kotlinx.datetime.LocalDate
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PassageLookupTest {
    @Test
    fun `finds a built-in piece, a sight-reading exercise and a check by id`() {
        val piece = checkNotNull(Curriculum.passage("builtin:hot-cross-buns"))
        val sight = SightReadingGenerator.passage(1, 3)
        val check = checkNotNull(SkillCheckGenerator.passage(Skills.GRAND_STAFF_TURNS_RESTS.id, LocalDate(2026, 12, 2)))

        assertEquals(piece, PassageLookup.byId(piece.id))
        assertEquals(sight, PassageLookup.byId(sight.id))
        assertEquals(check, PassageLookup.byId(check.id))
        assertNull(PassageLookup.byId("nowhere"))
    }
}
