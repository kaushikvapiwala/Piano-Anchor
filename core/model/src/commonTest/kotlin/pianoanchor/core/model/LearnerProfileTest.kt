package pianoanchor.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class LearnerProfileTest {
    private val at = Instant.fromEpochMilliseconds(1_000)

    @Test
    fun aNameOfOneToThirtyCharactersIsAccepted() {
        assertEquals("A", LearnerProfile("p", "A", at).name)
        assertEquals(PROFILE_NAME_MAX_LENGTH, LearnerProfile("p", "x".repeat(PROFILE_NAME_MAX_LENGTH), at).name.length)
    }

    @Test
    fun anEmptyBlankUntrimmedOrTooLongNameIsRejected() {
        listOf("", "   ", " Ann", "Ann ", "x".repeat(PROFILE_NAME_MAX_LENGTH + 1)).forEach { name ->
            assertFailsWith<IllegalArgumentException>(name) { LearnerProfile("p", name, at) }
        }
    }

    @Test
    fun toProfileNameTrims() {
        assertEquals("Ann", "  Ann\t".toProfileName())
    }

    @Test
    fun toProfileNameRejectsBlankAndTooLongNames() {
        assertFailsWith<IllegalArgumentException> { "   ".toProfileName() }
        assertFailsWith<IllegalArgumentException> { "".toProfileName() }
        assertFailsWith<IllegalArgumentException> { "x".repeat(PROFILE_NAME_MAX_LENGTH + 1).toProfileName() }
        assertEquals(PROFILE_NAME_MAX_LENGTH, " ${"x".repeat(PROFILE_NAME_MAX_LENGTH)} ".toProfileName().length)
    }
}
