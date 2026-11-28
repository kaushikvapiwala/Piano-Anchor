# Week highlights and the piece score

The Progress tab's right column says what went well in the shown week and what comes next. It is pure engine code
(`PieceScore`, `WeekHighlights` in the `progress` package); the screen only draws it.

## Piece score
`PieceScore.percent` takes one full run of a piece and counts its score notes that carry no pitch finding: a wrong
note, a missed note or a chord step with a note left out. The analysis is the one Results uses, latency-corrected and
judged by the standard strictness. Timing, length, extra-note and mistouch findings don't count, so a run that is late
but right still scores 100. The result is a whole percent, rounded half up. A run with no analysis (an older wait-mode
run with no stored notes) has no score.

## The items, in order
1. **New concept**: a course concept first passed in the week (Monday to Sunday). "Passed" is the Songs rule
   (`CourseProgress.passedOn`: the earliest clean wait-mode run without a hint, by learner day). Concepts placed at
   onboarding were never passed by playing, so they are left out. Earliest first, map order within a day.
2. **Piece gain**, at most one: for each piece, the best score of its complete full runs started in the week against the
   best before the week (`AttemptRepositoryPort.fullRunsBetween`). A piece with no earlier or no scored run in the
   week doesn't count; only curriculum pieces are compared, so sight-reading exercises never are.
   Octave slips are deliberately not counted, as in the Results pitch tile. The piece with the biggest gain is shown when the gain is at
   least `Tunables.HIGHLIGHT_MIN_GAIN_POINTS`.
3. **Streak**: offered when the streak, counted as Today counts it (`WeekStatusUseCase`) up to the week's last day
   that has happened, is at least one week, with the weekly goal in days.

The list is cut to `Tunables.HIGHLIGHT_MAX_ITEMS`. **Next week** is the first course concept not passed
(`CourseProgress.next`); it is given for the current week only, and not at all once the course is complete. An empty
list shows the quiet-week line.
