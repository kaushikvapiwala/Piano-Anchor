package pianoanchor.engine.lesson

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.BarRange
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.summary
import pianoanchor.engine.content.Skills
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant

class SkillChecksTest {
    private val zone = TimeZone.UTC
    private val skill = Skills.GRAND_STAFF_TURNS_RESTS.id
    private val other = Skills.THREE_FOUR_TIME.id
    private val passedDay = LocalDate(2026, 11, 2)
    private val passedOn = mapOf(skill to passedDay, other to passedDay)

    private fun check(
        id: String = "a-1",
        passageId: String = SkillChecks.idOf(skill, "7"),
        at: String = "2026-11-03T12:00:00Z",
        band: Band = Band.CLEAN,
        tempoBpm: Int? = 80,
        hintShown: Boolean = false,
        spot: BarRange? = null,
    ) = Attempt(
        id = id,
        passageId = passageId,
        deviceId = "usb-1",
        startedAt = Instant.parse(at),
        durationNanos = 1,
        stepCount = 1,
        wrongNotes = 0,
        incompleteChords = 0,
        accuracy = 1.0,
        band = band,
        events = emptyList(),
        tempoBpm = tempoBpm,
        playedNotes = emptyList(),
        hintShown = hintShown,
        mode = RunMode.PERFORM,
        spot = spot,
    )

    private fun transferred(vararg checks: Attempt) = SkillChecks.transferred(passedOn, checks.toList(), zone)

    @Test
    fun `an id names the skill and the variant`() {
        assertEquals("check:$skill:7", SkillChecks.idOf(skill, "7"))
        assertEquals(SkillCheckId(skill, "7"), SkillChecks.parse("check:$skill:7"))
    }

    @Test
    fun `other ids are not checks`() {
        assertNull(SkillChecks.parse("sight:3:42"))
        assertNull(SkillChecks.parse("check:$skill"))
        assertNull(SkillChecks.parse("check::7"))
        assertNull(SkillChecks.parse("check:$skill:"))
        assertNull(SkillChecks.parse("check:$skill:7:8"))
    }

    @Test
    fun `an id part that is blank or holds a colon is rejected`() {
        assertFailsWith<IllegalArgumentException> { SkillChecks.idOf(skill, " ") }
        assertFailsWith<IllegalArgumentException> { SkillChecks.idOf("a:b", "1") }
    }

    @Test
    fun `a clean timed unaided check on a later day transfers its skill`() =
        assertEquals(setOf(skill), transferred(check()))

    @Test
    fun `a check on the day the skill was passed does not count`() =
        assertEquals(emptySet(), transferred(check(at = "2026-11-02T20:00:00Z")))

    @Test
    fun `the learner day starts at four so a check just before it belongs to the day before`() {
        assertEquals(emptySet(), transferred(check(at = "2026-11-03T03:59:00Z")))
        assertEquals(setOf(skill), transferred(check(at = "2026-11-03T04:00:00Z")))
    }

    @Test
    fun `a check of a skill not passed yet does not count`() =
        assertEquals(emptySet(), SkillChecks.transferred(emptyMap(), listOf(check()), zone))

    @Test
    fun `only the checked skill transfers`() =
        assertEquals(setOf(other), transferred(check(passageId = SkillChecks.idOf(other, "1"))))

    @Test
    fun `an aided check does not count`() = assertEquals(emptySet(), transferred(check(hintShown = true)))

    @Test
    fun `a wait-mode check does not count`() = assertEquals(emptySet(), transferred(check(tempoBpm = null)))

    @Test
    fun `a spot loop does not count`() = assertEquals(emptySet(), transferred(check(spot = BarRange(1, 2))))

    @Test
    fun `a check short of clean does not count`() = assertEquals(emptySet(), transferred(check(band = Band.GOOD)))

    @Test
    fun `a variant replayed from an earlier day does not count`() =
        assertEquals(
            emptySet(),
            transferred(
                check(id = "a-1", band = Band.GOOD),
                check(id = "a-2", at = "2026-11-04T12:00:00Z"),
            ),
        )

    @Test
    fun `a second take on the variant's first day still counts`() =
        assertEquals(
            setOf(skill),
            transferred(
                check(id = "a-1", band = Band.GOOD),
                check(id = "a-2", at = "2026-11-03T13:00:00Z"),
            ),
        )

    @Test
    fun `a new variant on a later day counts after a failed one`() =
        assertEquals(
            setOf(skill),
            transferred(
                check(id = "a-1", band = Band.KEEP_PRACTISING),
                check(id = "a-2", passageId = SkillChecks.idOf(skill, "8"), at = "2026-11-04T12:00:00Z"),
            ),
        )

    @Test
    fun `duplicate clean checks give one mark`() =
        assertEquals(setOf(skill), transferred(check(id = "a-1"), check(id = "a-2", at = "2026-11-03T12:05:00Z")))

    @Test
    fun `a later failed check keeps the mark`() =
        assertEquals(
            setOf(skill),
            transferred(
                check(id = "a-1"),
                check(
                    id = "a-2",
                    passageId = SkillChecks.idOf(skill, "8"),
                    at = "2026-11-05T12:00:00Z",
                    band = Band.KEEP_PRACTISING,
                    hintShown = true,
                ),
            ),
        )

    @Test
    fun `attempts that are not checks are ignored`() =
        assertEquals(
            emptySet(),
            transferred(check(passageId = "sight:3:42"), check(id = "a-2", passageId = "check:bad")),
        )

    private fun summaries(vararg checks: Attempt) = checks.map { it.summary }

    @Test
    fun `a take counts only on the first learner day of its variant`() {
        val first = check(id = "a-1", at = "2026-11-03T12:00:00Z", band = Band.KEEP_PRACTISING)
        val later = check(id = "a-2", at = "2026-11-04T12:00:00Z")
        assertEquals(false, SkillChecks.counts(later, summaries(first, later), zone))
        assertEquals(true, SkillChecks.counts(later, summaries(later), zone))
    }

    @Test
    fun `a take that does not qualify does not count`() {
        val aided = check(hintShown = true)
        val loop = check(spot = BarRange(1, 2))
        assertEquals(false, SkillChecks.counts(aided, summaries(aided), zone))
        assertEquals(false, SkillChecks.counts(loop, summaries(loop), zone))
        assertEquals(true, SkillChecks.counts(check(), summaries(check()), zone))
    }
}
