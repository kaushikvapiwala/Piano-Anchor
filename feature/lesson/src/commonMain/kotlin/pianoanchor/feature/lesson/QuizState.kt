package pianoanchor.feature.lesson

import pianoanchor.engine.lesson.NoteLabels
import pianoanchor.engine.lesson.Quiz
import pianoanchor.engine.lesson.TryProgress
import pianoanchor.engine.midi.RecoveryView

/** How a finished set of quizzes went: [clean] of [count] had no wrong key and weren't skipped. */
public data class QuizSummary(
    val count: Int,
    val clean: Int,
)

/**
 * What the quiz screen shows: quiz [number] of [count] ([quiz] is null once the [summary] shows), the [progress] of its
 * Try, the keys held now ([litKeys]), the [countIn] numeral of a quiz with a click and the piano's [connection].
 * [storageFailed] is true when a result could not be saved. [pedalControl] is true while a pedal tap may press Done.
 */
public data class QuizState(
    val number: Int,
    val count: Int,
    val quiz: Quiz?,
    val progress: TryProgress?,
    val litKeys: Set<Int>,
    val countIn: Int?,
    val connection: LessonConnection,
    val summary: QuizSummary?,
    val storageFailed: Boolean,
    val pedalControl: Boolean = false,
    val noteLabels: NoteLabels = NoteLabels(),
    /** True while the piano's reader is open, so a pedal tap is heard (the hint waits for it). */
    val listening: Boolean = false,
    /** The wait for the dropped piano ([connection] is RECOVERING). */
    val recovery: RecoveryView? = null,
) {
    /**
     * True when the summary shows "Tap the pedal to continue": a pedal tap acts as Done, the piano is
     * connected and its reader is open (`InputOpened`).
     */
    val pedalHint: Boolean get() =
        pedalControl && listening && summary != null &&
            connection == LessonConnection.CONNECTED

    /** The keys the strip shows. */
    val keyRange: IntRange get() = keyRange(quiz?.check)

    /** The expected key, glowing in the accent after a wrong key (as in the lesson's Try). */
    val glowKeys: Set<Int>
        get() {
            val current = progress?.takeIf { !it.finished && it.lastWrong != null } ?: return emptySet()
            return setOfNotNull(current.expected)
        }
}

/** What the user can do on the [QuizScreen]; the composition root wires these to the ViewModel and navigation. */
public data class QuizActions(
    val onBack: () -> Unit = {},
    val onSkip: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onReconnectNow: () -> Unit = {},
    /** Opens the pianos on top (null: none); offered by the reconnect dialog after a while. */
    val onOpenPianos: (() -> Unit)? = null,
    /** System Back on the reconnect dialog: the host's leave path. */
    val onRecoveryBack: () -> Unit = {},
)
