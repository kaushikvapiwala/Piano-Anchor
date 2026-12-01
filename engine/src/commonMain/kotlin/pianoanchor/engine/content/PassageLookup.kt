package pianoanchor.engine.content

import pianoanchor.core.model.Passage
import pianoanchor.engine.lesson.SkillCheckGenerator
import pianoanchor.engine.sight.SightReadingGenerator

/** Finds a passage by the id an attempt or a route stores: a built-in piece, a sight-reading exercise or a check. */
public object PassageLookup {
    /** The passage named by [id], or null when no built-in, generated exercise or check has that id. */
    public fun byId(id: String): Passage? =
        Curriculum.passage(id) ?: SightReadingGenerator.fromId(id) ?: SkillCheckGenerator.passageOf(id)
}
