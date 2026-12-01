# Algorithm notes

Short notes on **why** the engine works the way it does: the intent and evidence behind each algorithm.
Numbers are not repeated here; they live in `engine/src/commonMain/kotlin/pianoanchor/engine/Tunables.kt`,
where every value carries `Why:` and `Source:` in its KDoc (enforced by `architecture-tests/`).

One file per engine area (matcher, analysis, learner model, scheduler, session composer) is added together
with the code it explains. Update the note in the same PR whenever the approach changes.

## Index

- `docs/algorithms/sync-merge.md`: how two phones' progress snapshots merge without losing practice, and one round of sync.
- `docs/algorithms/bar-heat.md`: the per-bar slip heat of a passage's recent runs, shown on Results.
- `docs/algorithms/sight-reading.md`: the generated sight-reading exercises and the staircase that picks their level.
- `docs/algorithms/chord-fit.md`: how a free left hand is judged against the chord symbols of a lead sheet.
- `docs/algorithms/play-along.md`: chord lines, the chord backing and how a timed run and the session use it.
- `docs/algorithms/note-names.md`: which keys of a strip get a letter, and how the letters fade as key names are learned.
- `docs/algorithms/week-highlights.md`: how the piece score and the Progress week highlights are worked out.
- `docs/algorithms/take-replay.md`: how a saved take becomes tones and a note-timing lane for "Day 1 vs today".
