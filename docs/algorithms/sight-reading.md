# Sight-reading staircase

Sight-reading means playing music never seen before. Reading a tune that is already known tests memory, so the
exercises are generated from a seed and never repeat by design. The seed is stored in the exercise id
(`sight:<level>:<seed>`), so the same id always rebuilds the same exercise. The code is in
`engine/src/commonMain/kotlin/pianoanchor/engine/sight/`.

## Levels

Twenty-three levels, four bars each (`SIGHT_BARS`). A level opens when the learner has the skill that introduces its
material, and levels open in order: if level 3 is closed, level 4 stays closed even if bass clef is learned.

| Level | Opens with | Material |
|---|---|---|
| 1 | staff steps | right hand, C4 to G4, steps (or a repeat), quarters and halves, 4/4 |
| 2 | treble clef | adds skips of a third |
| 3 | grand staff, turns, rests | adds whole notes and quarter rests |
| 4 | bass clef, whole note | left hand alone, C3 to G3, the material of levels 1 to 3 |
| 5 | grand staff, turns, rests | hands take turns, one bar each, right hand first |
| 6 | 3/4 time | the turns of level 5 in 3/4, with dotted halves |
| 7 | hands together, held | right-hand tune over one held left-hand note per bar (C3 or G3) |
| 8 | melody and chords | right-hand tune over a held C, F or G triad per bar, last bar C |
| 9 | eighth notes | the right-hand material of level 3 plus beamed eighth pairs |
| 10 | dotted quarter | level 9 plus a dotted quarter followed by an eighth |
| 11 | right-hand G position | level 10's cells in right-hand G position (G4 to D5), key of G, from and back to G4 |
| 12 | G and D7 chords | the level 11 tune over one held left-hand chord per bar: G (G2 B2 D3), then G or D7, then D7, then G |
| 13 | pedal changes | per seed, level 8's exercise (C, F and G chords, key of C) or level 12's (G and D7, key of G), with one pedal span per bar drawn on the staff |
| 14 | the C major scale | right hand moving by step (and skips of a third) across the whole octave C4 to C5, quarters and halves, key of C, first and last note C4 or C5 |
| 15 | shifting the hand | right hand only, key of C, 4/4: two bars in C position (C4 to G4), then two in G position (G4 to D5) |
| 16 | waltz bass | a right-hand tune in G (G4 to D5) in 3/4 over a left-hand waltz bass on G and D7 |
| 17 | 6/8 | a right-hand tune over C4 to G4 in 6/8: dotted quarters and quarter-eighth cells, key of C |
| 18 | chord symbols | level 8's right-hand tune and C/F/G progression as a lead sheet with a free left hand |
| 19 | parallel motion | both hands in C, the left doubling the right-hand walk two octaves below |
| 20 | the C arpeggio | right-hand broken chords (eight eighths up and down) over a held left-hand root, C, F and G |
| 21 | the key of B-flat | right-hand five-finger walk in D position (even seed) or B-flat position (odd seed) |
| 22 | D minor | right-hand tune in E minor (even seed) or D minor (odd seed), closing with the raised seventh then the tonic |
| 23 | staccato | right-hand tune in G in 3/4 with slurred odd `q q q` bars and staccato even `q q q` bars |

Level 13 draws no new notes: its seed's first coin flip picks level 8 or level 12 and the exercise is that level's for the
same seed, so the pedal line is the only new thing to read. The spans fill each bar and touch, so the pedal changes at
every bar line. Notes are judged as before and the pedal never (marks are drawn, not graded). Levels 1 to 12 carry no
pedal marks and their exercises are unchanged for a seed.

Level 14 walks the eight white keys C4 to C5 (indices 0 to 7) by steps and skips of a third (never the same key twice), using level 1's rhythm
cells (quarters and halves, no rests). The first and last note are C4 or C5, and the walk must climb past G4 at least once (backtracking rejects a walk
that stays low), so the exercise uses the octave rather than the old five-key position. It draws from its own seeded
random, so levels 1 to 13 give the same exercise for a seed as before.

Level 15 shifts the hand. Bars 1 and 2 walk C4 D4 E4 F4 G4 by steps and skips of a third (it may stay on a key), starting
on C4; bars 3 and 4 walk G4 A4 B4 C5 D5 the same way, starting and ending on G4. The rhythm cells are level 1's (quarters
and halves, no rests). Bar 2's last note is a half note or longer, so the shift happens on a long note, and bar 4's last
note is its longest, as in the other levels. The exercise is in the key of C with no skills, has no ledger notes (those
stay in lessons) and uses its own seeded random, so levels 1 to 14 give the same exercise for a seed as before.

Level 16 recasts level 12 into 3/4. The right hand uses the cells dotted half, half then quarter, quarter then half and
three quarters (level 6's cells without the rest), and walks G4 A4 B4 C5 D5 by steps and skips of a third, starting and
ending on G4, with the last bar closing on its longest note. Beat 1 of each bar is a tone of that bar's chord (G: G B D;
D7: A C D). The chords run G, then G or D7, then D7, then G. The left hand plays a waltz bass in every bar: the root on
beat 1 (G2 for G, D3 for D7), then the upper chord notes on beats 2 and 3 (B2 D3 for G; C3 F#3 for D7, kept below middle C so the bass stays on its staff), all quarters.
The exercise is in the key of G, has no skills and uses its own seeded random, so levels 1 to 15 give the same exercise
for a seed as before.

Level 17 reads 6/8. It is right hand only, four bars, key of C, over C4 to G4, and each bar is one of five cells (ticks;
a quarter is 960 and a 6/8 bar is 2880): `1440 1440` (two dotted quarters), `960 480 1440`, `1440 960 480`,
`960 480 960 480` (long-short twice) and `2880` (a dotted half). Only `1440 1440` and `2880` may close the phrase, so it
ends on a long note. The pitches follow level 2's walk (steps and skips of a third, the same key may repeat), starting
and ending on C4. The metre is 6/8, so beaming and rests come from the compound-metre engraving
(`docs/algorithms/engraving.md`). It uses its own seeded random, so levels 1 to 16 give the same exercise for a seed as
before.

Level 18 turns level 8 into a lead sheet: it builds level 8 for the same seed, drops the written left-hand notes,
copies the per-bar C/F/G progression into `chords`, and sets `freeLeftHand = true`. Chord fit judges the left hand and
chord symbols draw above the staff. Levels 1 to 17 give the same exercise for a seed as before.

Level 19 doubles level 2's tune in parallel two octaves apart: the right hand plays level 2's walk (C4 to G4, steps and
skips of a third, starting and ending on C4, in level 1's quarters and halves), and the left hand plays the same notes
24 semitones lower (C2 to G2) with equal lengths. Key of C, 4/4.

Level 20 plays broken chords in 4/4, key of C. Bar chords come from C, F and G, with the first and last bar C. In each
bar the right hand plays eight eighths up and back down the chord (`root, third, fifth, octave, octave, fifth, third, root`:
C4 E4 G4 C5, F4 A4 C5 F5, or G4 B4 D5 G5) while the left hand holds the root as a whole note (C3, F2, or G2).

Level 21 moves the five-finger walk into keys with two accidentals: even seeds play in D position (D4 to A4, two sharps)
and odd seeds play in B-flat position (Bb4 to F5, two flats), using level 2's walk rules (steps and thirds, starting and
ending on the tonic) and level 1's rhythm cells in 4/4.

Level 22 reads harmonic minor in 4/4: even seeds in E minor (E4 to B4, one sharp, raised seventh D#4) and odd seeds in
D minor (D4 to A4, one flat, raised seventh C#4). Bars 1 to 3 walk the five minor-position keys from the tonic in level 1's
cells (ending near the tonic so the jump to the leading tone stays within a third), and bar 4 closes with the raised seventh
as a quarter note followed by the tonic as a dotted half.

Level 23 reads articulation marks in 3/4, key of G, right hand only (G4 to D5, level 16's tune cells without the waltz
bass, starting and ending on G4). In each `q q q` bar, odd bars (1 and 3) carry a `Slur` from the first note to the third,
and even bars (2 and 4) mark all three notes staccato. Every exercise has at least one slurred bar and one staccato bar
(if a draw lacks either, one of those bars is set to `q q q`). Marks are drawn, not judged. Levels 19 to 23 each use
their own seeded random so earlier levels are unchanged for a seed.

Levels 9 and 10 stay in the right hand, C4 to G4, 4/4, with no left hand. Level 9 needs melody and chords as well as
eighth notes, because the levels open in order. Their new rhythm cells (ticks; a quarter is 960):

| Level | Cells added |
|---|---|
| 9 | 480 480 960 960 960; 960 960 480 480 960; 960 480 480 1920; 480 480 480 480 1920 |
| 10 | 1440 480 960 960; 1440 480 1920; 960 1440 480 960 |

Levels 11 and 12 add no cells: they draw from level 10's.

## Generating an exercise

Each bar is filled from a short fixed list of rhythm cells that each add up to one bar. The pitches are a walk over the
five white keys from the level's tonic, moving by the level's allowed jump (a step, plus a skip from level 2) or staying put, and never
leaving the range. The walk starts and ends on the tonic, the first key of the position (C4 for levels 1 to 3 and 7 to 10, C3 for 4, the turns levels keep C4 and C3, G4 for 11 and 12); the last bar uses only a cell with no rest whose last note is its
longest, so the phrase closes on a long tonic (rule unchanged at levels 9 and 10: a cell ending on an eighth or a dotted quarter never closes it). At level 8 the chords are C, then F or G, then F or G, then C, and the
right-hand note on beat 1 of each bar is a tone of that bar's chord. At level 12 the chords are G, then G or D7, then D7, then G, and the beat-1 note is a tone of G (G B D) or of D7 (A C D). Each exercise carries its key: C for levels 1 to 10 and G for 11 and 12, so the staff draws the sharp. Because those constraints can leave a dead end, the
walk backtracks and tries another note; a valid walk always exists. The tempo is only a placeholder, since sight
reading runs in wait mode. The passage lists no skills, so saving a sight attempt records no skill review.

The later-day rest check uses level 3's pitches and note values and adds rhythm cells with a quarter rest before
another note in the same bar. It tries up to eight consecutive seeds from the learner day and skill. Each day's
phrase has its own check id.

## The staircase

The level is derived from saved attempts; nothing else is stored. Only the first play of each exercise counts, in
`startedAt` order, so replaying a piece cannot be used to climb. Starting at level 1: a CLEAN first play adds to a
streak and `SIGHT_UP_STREAK` of them in a row move up one level; GOOD keeps the level and ends the streak; KEEP_PRACTISING
moves down one level. The level is clamped to 1 and the highest open level after every attempt. Every counted attempt
moves the walk by its grade, whichever level it was played at.

A staircase that goes up after two successes and down after one failure settles at the level where about 70% of plays
are clean (Levitt, 1971), hard enough to stretch and not enough to discourage.

## The daily card

Today offers one exercise a day (`docs/algorithms/session-composer.md`): the staircase level is computed from the
saved attempts whose passage id starts with `sight:` and the level the learner's skills have opened, and the exercise
is generated from that level and the learner day's epoch day, so it is new each day and stable within it. Once a
sight-reading attempt has started on the current learner day (the day that begins at `LEARNER_DAY_START_HOUR`), the card is gone until tomorrow. Practice plays it in wait mode
from the staff alone: no key hints, no hear-first, no tempo rungs, no perform mode, no spot loop. Results name the
level ("Sight-reading · level 3") with no run number and one line on how the level moved, found by comparing the
staircase over the attempts up to this one with the staircase over those before it; a replay of the same exercise
says only the first play moves the level.

### Steady left-hand check

The daily independent-hands check draws a level 7 melody from the learner-day seed. Each held bass note becomes a
pulse of quarter notes on the four beats of its bar. The standard level 7 sight exercise still uses held bass notes.
