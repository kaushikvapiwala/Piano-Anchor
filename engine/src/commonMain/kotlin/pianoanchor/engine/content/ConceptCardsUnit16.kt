package pianoanchor.engine.content

import pianoanchor.core.model.ConceptCard

/** The concept cards of Unit 16, "Classical pieces" (`docs/course/beginner-course.md`), appended by [ConceptCards]. */
internal val UNIT_16_CARDS: List<ConceptCard> =
    listOf(
        ConceptCard(
            Skills.PHRASING.id,
            what = "A slur is a curved line over notes: join them, then lift at its end.",
            why = "Slurs shape music into phrases, like breaths in speech.",
            how = "Join the keys under the slur; lift the hand gently after its last note.",
            whenMet = "Now, in classical pieces.",
        ),
        ConceptCard(
            Skills.STACCATO.id,
            what = "A dot over or under a note: play it short and detached.",
            why = "Staccato makes music bounce and sparkle.",
            how = "Let each key spring back up at once, as if the key were hot.",
            whenMet = "Now, wherever a note has a dot.",
        ),
        ConceptCard(
            Skills.MINUET.id,
            what = "Minuet in G, a dance in 3/4 with slurs and staccato.",
            why = "One of the best-known early classical pieces.",
            how = "Join each slurred group of eighths; keep the repeated Gs short.",
            whenMet = "Now, the first classical piece.",
        ),
        ConceptCard(
            Skills.FUR_ELISE.id,
            what = "The opening of Für Elise, in A minor, 3/8.",
            why = "Beethoven's famous theme, ending course 4.",
            how = "Rock between E and D sharp lightly; the left hand holds the bass note.",
            whenMet = "Now, to finish course 4.",
        ),
    )
