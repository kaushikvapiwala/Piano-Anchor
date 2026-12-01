package pianoanchor.core.model

/**
 * How a run is played: [PRACTICE] shows live verdicts and the key hints of the Wait rung; [PERFORM] is one take with no
 * hints and no live verdicts, like playing from a music stand; [MEMORY] shows the staff without its notes and no hint
 * at all, so the learner plays from memory (`docs/algorithms/guidance.md`); [TAP] and [TAP_HOLD] are pitch-free rhythm
 * runs (`docs/algorithms/tempo-judge.md`). Perform needs a timed rung; Memory is open on every rung once the piece has
 * a clean run.
 */
public enum class RunMode { PRACTICE, PERFORM, MEMORY, TAP, TAP_HOLD }
