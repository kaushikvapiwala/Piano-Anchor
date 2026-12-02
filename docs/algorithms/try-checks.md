# Try checks

Each of the 81 course concepts ends its Try step with one small task the piano can check: play the glowing key, find
every C, hold a note for two clicks. `TryRun` in the engine's lesson package turns live note events into progress for
the lesson screen and, later, review quizzes. It is pure and immutable: every event returns the next run. The check
data (`TryCheck`) is in `core/model`; the table of checks is `TryChecks.kt` in the engine's content package, read
through `Curriculum.tryCheck(skillId)`.

## Progress
`TryProgress` carries `done` of `total` parts, the `expected` key (the next one to play, or null where no single key is
next: any key, chords), the `lastWrong` key for the gentle hint, `finished`, `wrongCount` and `timing` (why the last attempt reset in time: `EARLY` or `LATE` for a rhythm, an even sequence or a pedal, `GAP` or `OVERLAP` for a legato, `LONG` for a staccato note held too long, else null, for the
hint). Once finished, further
events change nothing. A note-off is ignored except by a hold, a legato, a staccato and a pedal hold. Timing is not judged, except where it is the concept
itself (hold length, the beat-1 accent, the spacing of a rhythm's taps). `TryCheck.rhythmPrep` (`RhythmPrep`: `NONE`,
`TAP`, `HOLD`) says whether the concept's Use step opens Practice with a tap or tap-and-hold preparation step;
`holdFirst` is true when `rhythmPrep == RhythmPrep.HOLD` (set on `quarter-and-half`, `bass-clef-whole-note`, and
`dotted-quarter`).

## Kinds
- **Any key:** the first press finishes; the app cannot see fingers and trusts the learner.
- **Play key:** the right note finishes; another key is wrong and the run waits. `lit` only says whether the strip glows it.
- **Find all:** every key of a pitch class in a range, once each, in any order. A repeat counts nothing. A key of
  another pitch class is wrong and `expected` is the unfound target nearest to it (the lower one on a tie); a key of the
  right pitch class outside the range counts nothing either way (a quiz's "Play every F" names no range). The range is the 88-key piano (A0 to C8), so "every C" is 8 keys; using the connected piano's range is a
  later follow-up.
- **Sequence:** like wait mode: the next note is expected, a wrong note waits.
- **Repeat:** each press of the note counts, however it is timed; other keys are wrong.
- **Hold:** the note-off must come at least `clicks x 60000 / bpm x (1 - TRY_HOLD_TOLERANCE)` ms after the note-on.
  An earlier release resets to 0 and adds to `wrongCount`, with no wrong key.
- **Soft then loud:** a press at or under `TRY_SOFT_MAX_VELOCITY`, then one at or over `TRY_LOUD_MIN_VELOCITY`. A press
  at the wrong level does not count and adds to `wrongCount`.
- **Stress beat one:** `bars x 4` presses, then the mean velocity of presses 1, 5, 9, ... must beat the mean of the rest
  by `TRY_STRESS_MIN_DELTA`; otherwise the count resets and `wrongCount` grows. Other keys are wrong and count no press.
- **Rhythm:** `Rhythm(note, lengths, bpm, timeSignature)` (4/4 unless set) is a pattern of at least two lengths in ticks (`TICKS_PER_QUARTER` = a
  quarter), played on one note with the click. Only presses of `note` count; another key is wrong (`lastWrong`,
  `wrongCount` + 1, the count stays). Press 1 starts the pattern at any moment. Press k (k of 2 or more) is judged twice: its gap must be
  `lengths[k-2] x 60000 / (bpm x 960)` ms after press k-1, and its drift must be zero against where it should fall
  counting from the first press (the sum of `lengths[0..k-2]` in the same ms), each give or take
  `TRY_RHYTHM_TOLERANCE x 30000 / bpm` ms (a fraction of an eighth note, each side). The drift check stops a steady
  tempo off the click from slipping through. A press outside either window adds to `wrongCount`, sets `timing` to
  `EARLY` or `LATE` (the sign of the gap error if the gap failed, else of the drift error), and itself becomes press 1
  of a fresh attempt (`done` = 1), so a learner who tapped late can carry on from that tap. The judging is one helper
  taking the expected onsets (`pressTimed`), which the even-sequence check also uses. `total` is `lengths.size` and the run finishes when `done` reaches it; the last note's length is not
  judged and note-offs are ignored. Presses before the count-in ends count nothing (the lesson screen starts the
  run after it, as for Repeat and Hold). The See step also says the count, such as "1 & 2 &" (`rhythmCount`: a number
  for a tap on a beat, "&" for a tap halfway, brackets for a beat held through).
- **EvenSequence:** `EvenSequence(notes, bpm)`, at least two notes and a tempo above 0: Sequence for the notes, Rhythm for
  the timing with every length one quarter. Note k is `expected`; a wrong key is `lastWrong`, adds to `wrongCount` and
  the count stays. A right note is judged by the same timing helper as Rhythm (gap and drift each within
  `TRY_RHYTHM_TOLERANCE x 30000 / bpm` ms). A miss adds to `wrongCount`, sets `timing` to `EARLY` or `LATE` and restarts
  the attempt; the press counts as note 1 only when it is `notes[0]`, else `done` is 0 and `notes[0]` is expected. Note 1
  starts at any moment after the count-in. `total` is `notes.size`. The lesson hints are "Steady: wait for the click."
  (early) and "Keep going with the click." (late). The app cannot see fingers, so an
  even scale stands in for a smooth thumb-under.
- **Chord:** all notes within `CHORD_CLUSTER_MS` of the cluster's first. A note later than that, or outside the chord,
  fails the cluster (`wrongCount` + 1, `done` back to 0); a late chord note starts a new cluster. A repeat inside the
  cluster is ignored.
- **Legato:** `Legato(notes)`, at least two notes, like Sequence: the next note is expected and a wrong key waits
  (`lastWrong`). A note after the first must go down within `TRY_LEGATO_MAX_GAP_MS` of the note before coming up, else
  the attempt fails with `timing` = `GAP` (`wrongCount` + 1, `done` 0; the press counts as note 1 of a fresh attempt
  when it is the first note). A note may go down while the one before is still held (an overlap), but the older one must
  come up within `TRY_LEGATO_MAX_OVERLAP_MS` of that press, judged at its note-off, or at the next press if it is still
  down: else `OVERLAP` and the same reset. The pedal is not read. The run finishes when the last note goes down after a
  clean join; its own release is not judged.
- **Staccato:** `Staccato(notes, bpm)`, at least two notes and a tempo above 0: notes in order, one per click. Presses
  are judged like an even sequence (right note, in time with the click, through the shared timing helper), so a wrong key
  waits and a timing miss restarts. Each key must also come up before `TRY_STACCATO_MAX_HOLD_FRACTION` of a beat (half
  a beat by default) after it went down: judged at its note-off, or at the next press if the key is still down. A longer
  hold fails the rep with `timing` = `LONG` (`wrongCount` + 1, `done` 0; the press counts as note 1 of a fresh attempt
  when it is the first note). The run finishes when the last key comes up in time. The click is `TryPulse(bpm, 4)` and
  the demo sounds each note for a quarter of a beat. Only the Try judges staccato: Practice runs never do.
- **Pedal hold:** `PedalHold(chord)`, `total` 3. Part 1: every chord note goes down within `CHORD_CLUSTER_MS` while the
  pedal is down (pedal first, or pedal down within that window after the cluster's first note). Part 2: every chord key
  comes up with the pedal still down. Part 3: the pedal stays down `TRY_PEDAL_RING_MS` after the last key came up,
  judged when the pedal comes up. A pedal lifted too soon (`timing` = `EARLY`), a note outside the chord, or a cluster
  or pedal that is late each add to `wrongCount` and reset `done` to 0. A late cluster is noticed at the next event and resets with `timing` = `LATE` and `lateStart` (its own hint: press the pedal with the chord, or just before it).
  A pedal pressed and lifted with no note played is not an attempt.
- **Pedal change:** `PedalChange(chords)`, at least two chords, `total` = number of chords, `expected` null. Chord 1 is
  part 1 of a pedal hold. Each later chord: its notes within `CHORD_CLUSTER_MS`; the pedal must come up at or after its
  first note and down again within `TRY_PEDAL_CHANGE_MAX_MS` of that note. A pedal lifted before the chord's first note
  fails with `EARLY` (the sound breaks); no change in the window, or the next chord started first, fails with `LATE`
  (the chords blur). With no timer, a missed window is judged at the next event past it. Both reset `done` to 0.
- **Legato, last pair:** the last note finishes the run at its press only when the note before has already come up; if
  it is still down the run waits and finishes when that note comes up within `TRY_LEGATO_MAX_OVERLAP_MS` (else `OVERLAP`).
- **The pedal in the run:** `TryRun.onPedal(value, atMs)` takes CC 64. The pedal is down at `PEDAL_DOWN_VALUE` or more
  and up again below `PEDAL_UP_VALUE`; only those crossings count. Checks that do not read the pedal ignore it. The
  lesson screen feeds the pedal to the run in Try only. A rep that starts while the pedal is held is seeded with it down (`TryRun(check, pedalDown)`). The three kinds use no click and no count-in.

Practice runs count pedal presses with the same two thresholds (`PedalPresses`, `docs/glossary.md`: sustain pedal): a press is
CC 64 reaching `PEDAL_DOWN_VALUE` while the pedal is up, and the pedal is up again below `PEDAL_UP_VALUE`. The count
runs from the run's start (a Wait run) or from the end of the count-in (a timed run) to its end, so a pedal tap that
starts a prepared run is not counted, and is saved on the attempt as `pedalPresses` (synced with it). Pedal marks stay
drawn and are never judged.
- **Passage:** piece concepts play the concept's first passage in wait mode with right notes. The practice screen
  checks it, so `TryRun` rejects it.

Practice runs record pedal presses with the same two thresholds (`PedalPresses`): a press is CC 64 reaching
`PEDAL_DOWN_VALUE` while the pedal is up, and the pedal is up again below `PEDAL_UP_VALUE`. The count runs from the
first judged moment (a Wait run's start, or the end of a timed run's count-in) to the run's end. A pedal already held
at that moment counts as one press; a pedal tap that started a prepared run is up again by then, so it doesn't count.
After a link drop in a Wait run the pedal counts as up, so the next real press counts. The count is saved on the
attempt as `pedalPresses` (tap runs save 0) and synced with it. Pedal marks don't affect the band, but gate passing a pedal concept.

## The table
| Skill | Check |
|---|---|
| hand-shape | any key |
| middle-c | play C4, lit |
| black-key-groups | play C4, not lit |
| high-and-low | find every C |
| steady-beat | C4 eight times at 60 BPM |
| quarter-and-half | hold C4 for 2 clicks |
| white-key-names | find every F |
| rh-c-position | C D E F G F E D C |
| steps-and-skips | E4 then G4 |
| bars-and-counting | stress beat one, 2 bars |
| staff-steps | C D E |
| treble-clef | play G4, not lit |
| soft-and-loud | C4 soft then loud |
| lh-c-position | play C3, lit |
| bass-clef-whole-note | hold C3 for 4 clicks |
| c-chord | C E G together |
| sharps-and-flats | play C#4, not lit |
| eighth-notes | C4 in eight eighths at 60 BPM (eight taps 500 ms apart) |
| eighth-pairs | C4 in quarter, quarter, eighth, eighth, quarter at 60 BPM: 1 2 3 & 4 |
| dotted-quarter | C4 in dotted quarter, eighth, half at 60 BPM: 1 (2) & 3 |
| rh-g-position | G A B C D C B A G (G4 up to D5 and back) |
| lh-g-position | D3 C3 B2 A2 G2 (thumb to little finger) |
| key-of-g | find every F sharp (7 keys) |
| g-and-d7-chords | F#2 C3 D3 together |
| legato-touch | C D E F G F E D C joined (`Legato`) |
| sustain-pedal | the C chord (C3 E3 G3) with the pedal, hands lifted, left to ring (`PedalHold`) |
| pedal-changes | C, F, G, C chords (C3 E3 G3; A2 C3 F3; B2 D3 G3) with a pedal change after each (`PedalChange`) |
| thumb-under | C D E F G A G F E D C evenly at 60 BPM (`EvenSequence`; C D E, thumb under to F, up to A and back) |
| c-major-scale | C4 to C5 and back, 15 notes evenly at 60 BPM (`EvenSequence`) |
| g-major-scale | G4 to G5 with F#5 and back, 15 notes evenly at 60 BPM (`EvenSequence`) |
| lh-c-scale | C3 to C4 and back, 15 notes evenly at 60 BPM (`EvenSequence`) |
| two-octave-scale | C4 to C6 and back, 29 notes evenly at 60 BPM (`EvenSequence`; the thumb passes under three times going up) |
| c-arpeggio | C E G C E G C4 to C6 and back, 13 notes evenly at 60 BPM (`EvenSequence`) |
| g-and-f-arpeggios | G B D G B D G4 to G6 and back, 13 notes evenly at 60 BPM (`EvenSequence`; the F shape is practised in Use) |
| key-of-d | find every C sharp (`FindAll`) |
| d-scale-and-chords | D4 to D5 and back, 15 notes evenly at 60 BPM (`EvenSequence`; the chords are practised in Use) |
| key-of-b-flat | find every E flat (`FindAll`) |
| b-flat-scale-and-chords | B-flat4 to B-flat5 and back, 15 notes evenly at 60 BPM (`EvenSequence`; the chords are practised in Use) |
| natural-minor | E4 to E5 and back in E natural minor, 15 notes evenly at 60 BPM (`EvenSequence`) |
| harmonic-minor | E4 to E5 and back with D sharp, 15 notes evenly at 60 BPM (`EvenSequence`) |
| d-minor | D4 to D5 and back in D harmonic minor (B flat, C sharp), 15 notes evenly at 60 BPM (`EvenSequence`) |
| middle-c-position | F3 to G4 by step, 9 notes (`Sequence`) |
| hand-shift | C4 E4 G4, then G4 B4 D5: the hand moves up (`Sequence`) |
| high-ledger-notes | play C6, not lit |
| low-ledger-notes | play C2, not lit |
| inversions | the C chord in first inversion, E3 G3 C4 together (`Chord`) |
| broken-chords | C3 G3 E3 G3 evenly at 60 BPM (`EvenSequence`) |
| six-eight | C4 on four dotted quarters (`Rhythm` in 6/8, 90 quarter-note BPM, a dotted-quarter pulse of 60) |
| six-eight-swing | C4 in quarter, eighth, quarter, eighth, then a dotted quarter (`Rhythm` in 6/8, 90 quarter-note BPM) |
| chord-symbols | the G chord (G2 B2 D3) together (`Chord`) |
| alternating-bass | C3 G3 C3 G3 evenly at 60 BPM (`EvenSequence`) |
| key-of-f | find every B flat (`FindAll`) |
| a-minor | the E chord (E2 G#2 B2) together (`Chord`) |
| phrasing | the slurred phrase G4 A4 B4 C5 D5 joined (`Legato`) |
| staccato | G4 G4 A4 A4 B4 short, one per click at 72 BPM (`Staccato`) |
| the twenty-six passage concepts | their first passage (rhythm-song: Jingle Bells; melody-chords-in-g: Go Tell Aunt Rhody; pedal-song: Amazing Grace; legato-song: Evening song; scale-song: Joy to the World; shift-song: Twinkle, Twinkle; waltz-bass: Waltz in the bass; waltz-song: Daisy Bell; pickup: Up-beat start; six-eight-song: Silent Night; lead-sheet-song: Greensleeves; contrary-motion: Mirror scale; parallel-motion: Side by side; g-scale-hands-together: G scale together; both-hands-song: Joy to the World, both hands; arpeggio-piece: Rising Chords; d-song: Oh! Susanna; minor-song: Lantern Song; minuet: Minuet in G; fur-elise: Für Elise) |

The thresholds are `TRY_*` tunables in `Tunables.kt`, with the reasons beside each.

## See demos
The lesson's See step plays what the Try asks for (`LessonDemo`), on the piano when it lists as an output, else on the
phone speaker, lighting the keys as they sound:

| Check | Demo |
|---|---|
| PlayKey | the note |
| FindAll | every target, low to high |
| Sequence | the notes in order |
| Repeat, Hold, StressBeatOne | on the click, one beat after it starts; StressBeatOne accents beat 1 by velocity |
| EvenSequence | the notes in order on the click, one beat after it starts, each sounding a full beat (legato); the lesson shows no hand (a position-based hand would draw the wrong fingering), the card's How gives the fingering |
| Rhythm | the pattern on the click, one beat after it starts, each note sounding half its written length |
| SoftThenLoud | the note at velocity `LESSON_DEMO_SOFT_VELOCITY`, then at `LESSON_DEMO_LOUD_VELOCITY` |
| Chord | the notes together |
| Passage | the passage at its written tempo |
| AnyKey | nothing to hear: the screen says "Watch the hand" |

### The hand
`HandDemo.of(demo, hand, position)` turns a demo into a `HandTimeline`. The thumb goes over the lowest white key of the
concept's hand position (for the left hand the highest), so a demo that stops short of the position's edge keeps the
position's fingering: the single key C3 of left-hand C position is finger 5. The position is the concept card scene's
stage keys, used only when that scene has a hand, holds at most `HAND_MAX_WHITE_SPAN` white keys and contains every
demo note; otherwise the thumb goes over the lowest white key the demo plays (left: the highest). Finger k is over the
white key k - 1 places further (left: lower). Each tone becomes
a `FingerPress` for the finger over its key, so a repeated note keeps its finger and a chord presses several at once.
There is no hand (null, and the See step looks plain) when the demo has no tones, plays a black key, or spans more
than `HAND_MAX_WHITE_SPAN` white keys: the app never invents a fingering. The lesson passes the concept's hand (its
card scene's, right when it has none). The ViewModel exposes the timeline and the time into the demo; the screen
puts a finger down while its press is active, keeps the hand `HAND_HOLD_AFTER_MS` after the last press, fades it and
shows "Your turn". A See step that moves on by itself and shows a hand waits for that cue first (`HAND_HOLD_AFTER_MS` +
`HAND_FADE_MS` + `HAND_YOUR_TURN_MS`, the same with reduce motion; a pedal tap skips the rest of the wait, "Play again" or
leaving cancels it); one without a hand moves on at once. The step then drops the hand.

A Rhythm check carries a metre. In a compound metre (6/8) the click, the count-in and the See demo click run in dotted
quarters (`tryPulseOf`: 60 BPM at quarter 90, accented every two clicks; the pulse and its tempo come from `pulseOf` and
`pulseBpm`, as in a practice run) and the shown count numbers the eighths 1-6, with "(n)" for an eighth held through. Judging still
uses the quarter tempo and tick lengths.

A Try with a click (Repeat, Hold, StressBeatOne, Rhythm, EvenSequence) starts the metronome with a count-in of whole bars, at least four clicks
(one bar in 4/4, two in 6/8 and 3/4; the last three numbered "3, 2, 1") before notes
count. A Try passes after `tryRepsNeeded` clean checks in a row: `LESSON_TRY_REPS`, or `LESSON_TRY_REPS_LONG` when the
check has `LESSON_TRY_LONG_NOTES` or more notes, or 1 for a check the app can't verify (`AnyKey`, `Passage`). A wrong
key (or a hold released early) sets the count to 0 and the check goes on; a check finished with a wrong key doesn't
count. The screen shows "Clean 2 of 3" beside the check's own progress (not when 1 is needed). Each finished check
shows its tick for `LESSON_TRY_DONE_PAUSE_MS`, then the next check starts, or the lesson moves to Use after the last. An ordinary `Passage` check is part of Use. A passage with a separate Use passage opens a guided
Try at Wait and prepares a 70 % take after a clean Wait run. When `rhythmPrep` is `RhythmPrep.TAP`, the learner first completes the any-key timing exercise before
playing the pitches. Rest steps uses both options.

### Legato and pedal demos
A legato demo plays its notes in order, each for a full beat at 60 BPM into the next. A pedal hold plays the chord for
one beat, with a pedal-down cue at the start and a pedal-up cue `TRY_PEDAL_RING_MS` after the keys come up. A pedal change plays
each chord for two beats, with an up-then-down cue just after each new chord. `Demo.pedal` lists the cues
(`PedalCue(atMs, down)`). On a piano output the demo sends CC 64 (127 or 0) at each cue and lifts a pedal still down
if it stops; on the phone speaker the notes just sound. The See step draws the cue under the key strip with the same
pedal line as the staff and tells TalkBack "Pedal down" or "Pedal up". None of these uses the click.

## Pedal in lessons
`Curriculum.pedalIsMusic(skillId)` is true when the concept's Try is a pedal hold or a pedal change, or its piece
passage has pedal marks; the lesson then ignores pedal taps as "continue" (`docs/adr/0027-hands-free-lessons.md`).
Results do the same for a passage with pedal marks. Marks are drawn on the staff and never judged.

## Steady left hand

The guided Steady left Try identifies notes below middle C as the left hand. A left-hand timing or missed-note slip
prepares the affected bar with only its left-hand notes at the slower rung. A clean loop rejoins both hands on that bar
before returning to the whole phrase. Other slips use guided repair with both hands.

## Chord changes

Change on the beat starts at Wait and then prepares a timed take at 70%. A late, early, incomplete or paused chord
change loops the beat before the change and its arrival beat at the next slower rung. Two clean loops return to
the full phrase. A later-day check selects a seeded level 8 phrase with a chord change on a downbeat.

## Notes above the treble staff

The later-day check uses a four-bar right-hand phrase in C, from E5 or G5 to C6. It uses level 1's quarters and
halves. Each step or third keeps C6 reachable by the end. The last two notes are both on ledger lines.

## Chord symbols

The later-day check for `chord-symbols` picks the first level-18 lead sheet (up to `SKILL_CHECK_SEED_TRIES`) whose
progression contains both F and G chords, so the learner must read more than one change. Chord fit judges the free left
hand and chord symbols draw above the staff.

## C arpeggio

The later-day check for `c-arpeggio` picks one of three chord shapes (C, F or G) from the day's seed and writes a
two-octave right-hand arpeggio up and back (13 notes) in quarters, ending on a dotted half note padded to four 4/4 bars
with a rest, in C major at the check tempo.

## Key of D

The later-day check for `key-of-d` draws a four-bar right-hand walk in D across C#4 to B4, starting and ending on D4
with level 2's steps and thirds and level 1's rhythm cells, under a two-sharp key signature. It tries up to
`SKILL_CHECK_SEED_TRIES` seeds until both C#4 and F#4 appear in the phrase.
