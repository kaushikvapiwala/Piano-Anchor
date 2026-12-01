package pianoanchor.feature.songs

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Band
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.RunMode
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.PieceView
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.matcher.TempoRung
import pianoanchor.engine.progress.LaneDot

/**
 * What the Songs screen shows. [pieces] is null until they have loaded (or when [storageFailed]); [piano] is the
 * selected (Ready) piano, or null while none is. [passed] are the ids of the course concepts passed (a clean wait-mode
 * run with no hint, or placed), [learned] those of them that came back as a quiz on a later day and were passed again,
 * and [next] the id of the suggested one, null when the course is done or not loaded. [withTakes] are the ids of the
 * pieces that have a full run (their card shows "Takes") and [takes] is the open takes sheet, null while closed.
 */
public data class SongsState(
    val pieces: List<PieceView>? = null,
    val piano: MidiDevice? = null,
    val storageFailed: Boolean = false,
    val passed: Set<String> = emptySet(),
    val learned: Set<String> = emptySet(),
    val next: String? = null,
    val withTakes: Set<String> = emptySet(),
    val takes: TakesState? = null,
) {
    /** Whether [piece] has course concepts and every one of them is passed: its row shows a tick. */
    public fun isPassed(piece: PieceView): Boolean =
        courseSkills(piece).let { it.isNotEmpty() && passed.containsAll(it) }

    /** Whether [piece] has course concepts and every one of them is learned: its tick gets a star. */
    public fun isLearned(piece: PieceView): Boolean =
        courseSkills(piece).let {
            it.isNotEmpty() &&
                learned.containsAll(it)
        }

    private fun courseSkills(piece: PieceView) = piece.passage.skills.filter { it in courseSkillIds }

    /** Whether [piece] exercises the suggested concept: its row shows the "Next" chip. */
    public fun isNext(piece: PieceView): Boolean = next != null && next in piece.passage.skills
}

private val courseSkillIds: Set<String> = CourseProgress.skills(Curriculum).mapTo(HashSet()) { it.id }

/**
 * The takes sheet of piece [pieceId] ([title]). [rows] is null while loading or when [failed] (the store couldn't be
 * read: the sheet offers Retry); [playing] is the attempt id of the take that sounds, if any.
 */
public data class TakesState(
    val pieceId: String,
    val title: String,
    val rows: List<TakeRow>? = null,
    val failed: Boolean = false,
    val playing: String? = null,
)

/**
 * One take on the sheet: its [attemptId], local [date], [tempoBpm] (null for wait mode), [band] and its timing-lane
 * [dots]. The first row of a sheet is the pinned Day 1 run (`TakeList.of`).
 */
public data class TakeRow(
    val attemptId: String,
    val date: LocalDate,
    val tempoBpm: Int?,
    val band: Band,
    val dots: List<LaneDot>,
)

/** Where tapping an unlocked piece leads. */
public sealed interface SongsTarget {
    /** Practice [passageId] on [device] at [rung]. */
    public data class Practice(
        val device: MidiDevice,
        val passageId: String,
        val rung: TempoRung,
        val mode: RunMode = RunMode.PRACTICE,
    ) : SongsTarget

    /** No piano is connected: the Pianos screen. */
    public data object Pianos : SongsTarget
}
