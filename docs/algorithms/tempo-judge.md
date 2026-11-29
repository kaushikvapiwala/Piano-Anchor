# Tempo judge

`TempoJudge` (in `:engine`, package `matcher`) tells the learner, note by note and while they play, whether a key was
right, wrong or off time in a tempo run. It is deliberately approximate: it needs an answer within a frame, so it
looks at one note at a time and never revisits. The performance analyser grades the whole take afterwards and has the
last word; the live marks are only feedback.

## The clock
A run at a rung's tempo puts tick 0 at `startNanos`, the beat after the count-in. The judge turns every step's written
onset into a time from that. `cursorStep(now)` is the last step whose onset has passed, clamped to the first and last
step. The run ends one beat after the last note's written end (`endNanos`).

`tickAt(nanos)` is the score position at a moment, in ticks: `(nanos − startNanos) / nanosPerTick`, fractional, and
negative during the count-in. It uses the same clock and anchors as the judge, without the latency offset (like
`cursorStep`), so a note sounds as it crosses the play line; the scrolling staff calls the same function
(`scoreTickAt`) with the run's anchors each frame. The count-in lasts `countInBars(bpm)` bars: two below
`COUNT_IN_TWO_BARS_BELOW_BPM`, else one, so `startNanos` is that many bars after the count-in's first click.

## The rule
The judge first subtracts the piano's latency offset from the NoteOn time (`docs/algorithms/latency-calibration.md`).
A NoteOn is matched to the nearest score note that is still unjudged, has the same pitch, and whose written onset is
within half the gap to its neighbouring steps (the first and last steps use their one neighbour, a lone step one
beat). Halving the gap makes the windows of neighbouring steps meet without overlapping, so a note can belong to only
one step.

- A match within the early/late band (`TIMING_TOLERANCE_MS` or `TIMING_TOLERANCE_BEAT_FRACTION` of a beat, whichever
  is larger, the analyser's own band; the Gentle and Strict presets use their own pair, see "Strictness" in
  `docs/algorithms/grading.md`) is `Correct`; further off it is `TimingOff` with the deviation in milliseconds
  (plus late, minus early).
- No match is `Wrong`: a pitch the score doesn't ask for here, a repeat of a judged note, or a note too far from any
  step.

A judged score note is never matched again, so a repeated key is `Wrong` even if it would fit.

## Keep going
A wrong note, a missed note or a note off time never stops a run. The judge only marks (a wrong key flashes grey, an
early or late note gets its tag); the cursor runs on and the run ends one beat after the last written note, whatever
was played. The analyser then grades the whole take and the attempt is saved with its slips, so the learner's hands
stay on the keys and the slips show up as findings: a practice run with slips loops its worst bars next
(`docs/algorithms/guidance.md`, "Ladder climb"). The judge keeps no list of missed notes: only the analyser knows
them. A take with no key in it at all (nobody was there) is not saved; the run arms again, and after
`TEMPO_IDLE_TAKES_BEFORE_PAUSE` such takes in a row the screen pauses ("Paused. Play any key to start.", no click) until
a key is played; that key starts the run and is not judged. A key in a take, a rung or a mode change starts the count
again.

## Why it can differ from the analyser
The analyser aligns the whole take, tolerates a drifting tempo and hesitations, treats brushed keys as mistouches and
judges note length. The judge sees none of that. A learner who is a beat late throughout is `TimingOff` on every note
live, and the analyser may read the same take differently. Both use the same tolerance so they usually agree.
