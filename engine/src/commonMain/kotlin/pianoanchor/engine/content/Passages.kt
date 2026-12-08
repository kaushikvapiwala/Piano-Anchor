package pianoanchor.engine.content

import kotlinx.datetime.LocalDate
import pianoanchor.core.model.Passage
import pianoanchor.core.model.Rights
import pianoanchor.core.model.RightsStatus

/** Passages built into the app; [Curriculum] is the full list. */
public object Passages {
    /**
     * C4 – D4 – E4 in 4/4 at 80 BPM: two quarter notes, then a half note that closes the phrase. The first
     * `rh-c-position` passage in unit 1.
     */
    public val CDE: Passage =
        Passage(
            id = "builtin:cde",
            title = "C-D-E",
            steps = NoteText.parse("C4/1q D4/2q E4/3h", FOUR_FOUR),
            timeSignature = FOUR_FOUR,
            tempoBpm = CDE_TEMPO_BPM,
            rights =
                Rights(
                    status = RightsStatus.ORIGINAL,
                    origin = "Piano Anchor, 2026",
                    basis = "Three notes of a rising scale, written for Piano Anchor.",
                    checkedOn = LocalDate(2026, 11, 15),
                ),
            skills = setOf(Skills.RH_C_POSITION.id),
        )
}

/** A gentle beginner pace for the first passage. */
private const val CDE_TEMPO_BPM = 80
