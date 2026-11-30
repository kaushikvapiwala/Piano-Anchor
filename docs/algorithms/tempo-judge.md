# Tempo judge

`TempoJudge` (in `:engine`, package `matcher`) tells the learner, note by note and while they play, whether a key was
right, wrong or off time in a tempo run. It is deliberately approximate: it needs an answer within a frame, so it
looks at one note at a time and never revisits. The performance analyser grades the whole take afterwards and has the
last word; the live marks are only feedback.

## The clock
A timed run has one musical timebase (`RunTimebase` in `:engine`, package `matcher`): the count-in clicks, the backing,
the written onsets, the judge's windows and the position the screen draws all read it, so they cannot disagree. It is
anchored at the first lead-in click. The click sounds the felt pulse of the meter: a quarter in 4/4 and 3/4, a dotted
quarter in 6/8 (two a bar), accent on 1; eighth subdivision clicks are a separate option, off by default. The lead-in is
one bar, two when the pulse is below `COUNT_IN_TWO_BARS_BELOW_PULSE_BPM`. Stored tempos stay in quarter notes; the
tempo the learner sees is converted once to pulses a minute. An initial rest or pickup keeps its place in the bar.

A run at a rung's tempo puts tick 0 at `startNanos`, the beat after the count-in. The judge turns every step's written
onset into a time from that. `cursorStep(now)` is the last step whose onset has passed, clamped to the first and last
step. The run ends one beat after the last note's written end (`endNanos`).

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

The scrolling staff reads the same timebase: its position is `tickAt(frame time)`, so the note meets the play line at the instant the judge expects it.
