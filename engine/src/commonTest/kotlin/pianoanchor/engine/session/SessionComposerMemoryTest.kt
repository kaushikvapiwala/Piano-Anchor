package pianoanchor.engine.session

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.DailyBudget
import pianoanchor.core.model.MemoryState
import pianoanchor.core.model.RunMode
import pianoanchor.core.model.SkillState
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.DailyPlan
import pianoanchor.engine.matcher.TempoRung
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The Song card for a piece that is ready to be played from memory (`docs/algorithms/guidance.md`). */
class SessionComposerMemoryTest {
    private val day = LocalDate(2026, 11, 15)
    private val hot = checkNotNull(Curriculum.passage("builtin:hot-cross-buns"))
    private val top = setOf(TempoRung.P100.bpm(hot)!!)
    private val plan =
        DailyPlan(
            listOf(
                SkillState(
                    skillId = Skills.RH_C_POSITION.id,
                    memory = MemoryState(stability = 2.0, difficulty = 5.0),
                    introducedDay = day,
                    lastReviewDay = day,
                    dueDay = day,
                    cleanColdChecks = 0,
                    recalledColdChecks = 0,
                    unaidedRecalledChecks = 0,
                    learned = true,
                ),
            ),
            emptyList(),
        )

    private fun song(
        lastPlayed: Instant,
        starred: Set<String>,
    ): Card.Song =
        SessionComposer
            .compose(
                plan,
                Curriculum,
                DailyBudget.MIN_20,
                mapOf(hot.id to PassageHistory(lastPlayed, top)),
                setOf(Skills.RH_C_POSITION.id),
                day,
                starred = starred,
            ).cards
            .filterIsInstance<Card.Song>()
            .single()

    @Test
    fun aMemoryReadyPieceOnALaterDayIsTheSongPlayedFromMemoryAtWait() {
        val song = song(Instant.fromEpochSeconds(1), starred = emptySet())

        assertEquals(hot, song.passage)
        assertEquals(RunMode.MEMORY, song.mode)
        assertEquals(TempoRung.WAIT, song.rung)
    }

    @Test
    fun aPieceCleanAtP100ThatWasPlayedTodayIsNotPlayedFromMemoryYet() {
        val song = song(Instant.parse("2026-11-15T12:00:00Z"), starred = emptySet())

        assertEquals(RunMode.PRACTICE, song.mode)
        assertEquals(false, song.passage == hot)
    }

    @Test
    fun aPieceWhoseSkillsAreAllStarredIsNotPlayedFromMemory() {
        val song = song(Instant.fromEpochSeconds(1), starred = hot.skills.toSet())

        assertEquals(RunMode.PRACTICE, song.mode)
        assertEquals(false, song.passage == hot)
    }
}
