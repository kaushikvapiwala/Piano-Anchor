# Chord fit

A lead-sheet passage (`Passage.freeLeftHand`) writes only the melody. The left hand plays any accompaniment that fits
the chord symbols (`Passage.chords`), so there is no written left hand to match note by note. Chord fit is the rule
that judges it, and it feeds the existing grade: there is no new tile.

## Rules
1. **Hand split.** Notes below one semitone under the passage's lowest written (melody) note are left hand. Everything
   else is judged against the melody as before. A passage without the flag changes nothing.
2. **Wait mode.** A left-hand NoteOn is checked against the chord sounding at the current melody step's onset (the
   last chord mark at or before it). A note whose pitch class is in the chord says nothing and is remembered for that
   chord span; any other is a `WrongNote` and progress is untouched. When the matcher moves past a span's last melody
   step with no fitting note remembered, it emits one `ChordIncomplete` for that span, with the chord's notes in
   octave 3 as `missing` (for display). Wait mode advances on melody steps only, and timing inside a span is free.
3. **Timed runs.** Left-hand notes are placed on the score from the run's timebase (the run's start, else the first
   matched melody note). A note not in the chord at its tick counts as a wrong note, and each span (chord mark to the
   next, or to the end) with no chord-tone onset counts as one incomplete chord. The left hand is never an "extra
   note" against the melody. A take with no timebase to place the notes on (an untimed analysis) adds nothing.
4. **Pedal.** The pedal never matters here.

## Chord tones
A major chord is the root, +4 and +7 semitones; a minor chord the root, +3 and +7; a dominant seventh adds +10.

## Worked example
Melody E4 G4 | A4 C5 with C major from bar 1 and F major from bar 2. A learner plays C3 under the first bar and nothing
under the second: wait mode is silent in bar 1 and emits one `ChordIncomplete` (F, A, C in octave 3) when the last
melody step is played. A D-flat (49) played under C is a `WrongNote`. In a timed take the same notes give one wrong
note and one incomplete chord, so a clean melody with an empty span is not CLEAN.
