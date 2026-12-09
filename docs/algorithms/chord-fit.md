# Chord fit

A lead-sheet passage (`Passage.freeLeftHand`) writes only the melody. The left hand plays any accompaniment that fits
the chord symbols (`Passage.chords`), so there is no written left hand to match note by note. Chord fit is the rule
that judges it, and it feeds the existing grade: there is no new tile.

## Rules
1. **Hand split.** Notes below `HAND_SPLIT_MARGIN_SEMITONES` under the passage's lowest written (melody) note are left
   hand; the split is worked out once per passage. A melody note played an octave below the split is judged as a left
   hand note. Everything
   else is judged against the melody as before. A passage without the flag changes nothing.
2. **Wait mode.** A left-hand NoteOn is checked against every chord sounding from the current melody step's onset up
   to the next step's onset (a whole-note melody can sit over two chords), and for `CHORD_CLUSTER_MS` after a melody
   note moved on, against the span that just closed too. It fits when it is in any of them, and every fitted span is
   remembered. A note whose pitch class is in the chord says nothing and is remembered for that
   chord span; any other is a `WrongNote` and progress is untouched. When the matcher plays a step, every span that step closes (also a chord that starts
   inside a held melody note) with no fitting note remembered gets one `ChordIncomplete`, in span order, with the chord's notes in
   octave 3 as `missing` (for display). Wait mode advances on melody steps only, and timing inside a span is free.
   **The last chord's grace.** A bass note up to `CHORD_CLUSTER_MS` after the last melody note still counts for the
   spans that step closes: they are held for that long and then reported, and the run ends no later than that, on the
   practice screen too (rules in `wait-mode-matcher.md`, rule 4). Only held spans can be fitted then, never an earlier
   step's.
3. **Timed runs.** Left-hand notes are placed on the score between the matched melody onsets around them (so a pause
   in the melody does not shift later chords), else from the run's start. A note not in the chord at its tick is a
   wrong note with a ref of its own (the key played), so it counts on its own and spoils no melody note, and each span (chord mark to the
   next, or to the end) with no chord-tone onset counts as one incomplete chord. A bass note up to `CHORD_CLUSTER_MS`
   before a chord change counts for the new chord (it fits that chord and fills its span; a tone both chords share fills both), in the analysis and live. The left hand is never an "extra
   note" against the melody. A take with no timebase to place the notes on (an untimed analysis) adds nothing.
   **Live verdicts.** The live judge (`TempoJudge`) uses the same rule (`ChordFit.fittingSpanNear`) for a left-hand
   note of a free-left-hand passage: `ChordTone` when it fits, `Wrong` when it does not, and `Neutral` when no chord
   sounds yet or comes within the allowance. The practice screen flashes a `ChordTone` correct without a live mark and
   shows no flash for `Neutral`. A left-hand note never consumes a melody note.
4. **Before the first chord mark** (a pickup or count-in) a left-hand note is neutral: it is neither right nor wrong.
   Within `CHORD_CLUSTER_MS` of that mark it already belongs to the first chord (rule 3).
5. **Pedal.** The pedal never matters here.

## Chord tones
A major chord is the root, +4 and +7 semitones; a minor chord the root, +3 and +7; a dominant seventh adds +10.

## Worked example
Melody E4 G4 | A4 C5 with C major from bar 1 and F major from bar 2. A learner plays C3 under the first bar and nothing
under the second: wait mode is silent in bar 1 and emits one `ChordIncomplete` (F, A, C in octave 3) `CHORD_CLUSTER_MS` after the last
melody note. A D-flat (49) played under C is a `WrongNote`. In a timed take the same notes give one wrong
note and one incomplete chord, so a clean melody with an empty span is not CLEAN.
