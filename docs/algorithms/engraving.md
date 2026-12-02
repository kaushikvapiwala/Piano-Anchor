# Engraving

`Engraving.engrave(passage)` (`engine/src/commonMain/kotlin/pianoanchor/engine/notation/Engraving.kt`) turns a
passage's steps into the symbols a staff draws: chords with a note value, stem, flag, beam group and accidentals, plus
rests and the key. It is pure music-theory code; `StaffLayout` places the symbols in dp and `StaffView` draws them.
Glyphs are Bravura (SMuFL), see `docs/ui/living-studio.md`.

## Staves and values

- A note below middle C (C4) goes to the bass staff, any other to the treble staff. A step with notes on both staves
  gives one chord per staff. The view draws only the staves that carry notes, so a one-hand piece stays clean and
  gets no rests on the empty staff.
- A note's length picks its value exactly: whole, dotted half, half, dotted quarter, quarter, dotted eighth, eighth, sixteenth. A length with no
  value uses the longest value that fits (the sixteenth when shorter); no built-in passage needs this, and a content test
  checks every passage and one exercise per sight level. Notes of one chord on a staff share the shortest length's value.

## Rests

Per staff, from the end of its last sounding note (or the bar start) to its next onset, or to the passage end (the
last note's end rounded up to a bar). Gaps are cut at bar lines. A whole empty bar is a whole rest, whatever the metre.
In simple metres any other gap is filled left to right with the longest of half, quarter, eighth and sixteenth that starts on a
multiple of its own length inside the bar and still fits, so a quarter then a half fills three beats (never a dotted
half rest). In compound metres (below) a rest never crosses a beat: a dotted quarter where the gap starts on a beat and
fits, otherwise a quarter, eighth or sixteenth that starts on a multiple of its own length within the beat. The dotted rest is the
quarter rest glyph with an augmentation dot right of it in the space above the middle line.

## Stems, flags and beams

- No stem on whole notes. Otherwise the stem points up when the notehead farthest from the staff's middle line is
  below it, and down when it is on or above it (a chord's farthest note decides; B4 on the treble middle line points
  down). It is 3.5 staff spaces long from the outer notehead.
- Compound metre: `beatUnit == 8` with 6, 9 or 12 beats (6/8, 9/8, 12/8; 3/8 stays simple). Its beat is a dotted
  quarter, three eighths.
- Consecutive eighths on one staff with no rest between them and inside one beat (a quarter's span from the bar start,
  a dotted quarter's in compound metres, so 6/8 beams in threes) form a beam group: one horizontal beam at the stem ends, every stem pointing the way its farthest note says and
  ending at the same height. A lone eighth gets a flag.
- Sixteenths and dotted eighths beam with eighths under the same rules. In 2/8 and 3/8 a beam may
  span the whole bar (other eighth metres, such as 7/8, keep beat grouping), so Fur Elise's six sixteenths are one group. Every beamed sixteenth carries `beams == 2`; the
  second beam runs across each run of two or more adjacent sixteenths. A sixteenth with no sixteenth beside it gets a
  stub of that beam, one notehead wide, on the side of its neighbour (`stubLeft`): the last note of a group faces left, the first right, and a middle one
  left when its left neighbour is in the same beat. A dotted eighth carries one beam (`beams == 1`) and a dot, so a dotted eighth followed by a sixteenth in one beat beams as one group with the sixteenth's stub facing left (`stubLeft`).
  Stems of chords with a second beam are one staff space longer so the inner beam clears the heads. A lone sixteenth
  has two flags (`flags == 2`), a lone dotted eighth has one flag (`flags == 1`) and a dot, and a sixteenth rest is drawn like the eighth rest.

## Dots and accidentals

A dotted value draws one augmentation dot right of each notehead, in the space above when the head sits on a line.
A black key is spelled by the key's direction: a sharp in C and sharp keys, the flat of the letter above in flat keys
(61 is D-flat and sits on D's line or space, so stems and ledger lines follow the flat's place). A note matching what the
key does to its letter needs no sign (B-flat in F, F-sharp in G); the natural of such a letter gets a natural sign; a
black key on any other letter gets a sharp or a flat (E-flat in F). An accidental holds until the end of the bar for
that letter and octave on that staff; the next bar starts from the key again.

## Key signature

Drawn after the clef on each staff, before the time signature, in the standard positions: sharps at treble F5 C5 G5 D5
A4 E5 B4, flats at treble B4 E5 A4 D5 G4 C5 F4; the bass staff two octaves lower. The staff reserves 14 dp per sharp or
flat; C reserves none.

## Minor keys

`KeySignature.mode` says whether the signature means its major key or the relative minor (the tonic is 3 semitones
below the major tonic: D minor for one flat). In a minor key the raised 6th and 7th degrees (tonic plus 9 and plus 11
semitones) are spelled on the letters of their scale degrees: B natural and C-sharp in D minor, E natural and F-sharp
in G minor, F-sharp and G-sharp in A minor. A natural against the signature (B in D minor) draws a natural sign. Every
other pitch follows the beginner convention above, which is also the only rule in major keys: chromatic notes in a
major key stay sharp in C and sharp keys and flat in flat keys.

Known gap: from G-sharp minor (five sharps) upward the raised 7th would need a double sharp, which the renderer cannot
draw (its accidentals are sharp, flat and natural). That pitch falls back to the beginner convention. No passage uses
these keys, and every built-in passage is major.

The lesson cards' staff takes its positions from `Engraving.spelledStep(pitch, KeySignature.C)`, so a card shows black
keys as sharps with no spelling code of its own.

## Spacing and colour

Spacing is by ticks with the usual minimum gap; rests occupy tick positions like notes. Stems, flags and dots take their
notehead's colour; a beam takes the colour of its first unplayed note, or "done" once all are played; rests, key
signature and clefs use the staff line colour.

## Pedal marks

`Passage.pedal` lists spans of the sustain pedal. `Engraved.pedal` turns them into lines: spans that meet join into one
line with a notch at each joint (a pedal change); a gap starts a new line. Lines are not split: the app has no
systems of bars yet, so a line runs the whole width. The lines go under the bass staff, or under the treble
staff when the passage has no bass notes (`Engraved.pedalStaff`). Drawn in the staff line colour and stroke: a short
upward tick at the start, a horizontal line, an inverted-V notch at each change and an upward tick at the end.
TalkBack adds "Pedal changes each bar." when every bar starts a span (`Engraved.pedalEachBar`), else "With pedal."

## Pickup bars

When a passage has a pickup, engraving keeps the padded onsets for timing and returns bar 0 at its written start
and length. Its shorter tick span gives the staff layout the width to draw. Engraving emits rests from the pickup's
start through the written music. Bar 1 is the first full bar, and the chord line begins there.

## Chord symbols

A lead sheet (a passage with `freeLeftHand`) has no written left hand, so `Engraved.chordSymbols` names each chord mark
above the treble staff. A symbol is the root letter, then "m" for minor or "7" for a dominant seventh: "C", "Am", "G7".
The root is spelled by the key: flat keys use flats ("Bb" in F); in C major and A minor the flat third, sixth and seventh are flats ("Eb", "Ab", "Bb") and C# and F# stay sharps; sharp keys use sharps ("F#", "A#"). Each symbol
sits at the chord's onset, its left edge level with the notehead that starts there, or on the bar line when no note
starts at that tick. The text is music notation, not a translatable word, so the engine builds it
(`ChordMark.symbol(key)`). Play-along passages draw none. TalkBack adds "Bar 2: chord F." for each bar a chord starts in ("Pickup: chord C." for the pickup bar). The symbol row sits above the highest notehead and its timing tag, and above the heat tag, so none overlap; in a memory run symbols ahead of the play line are not drawn.
The left hand itself has no notes to draw: a key that misfits the chord goes red on the key strip like any wrong note.

## Count syllables

`CountSyllables.of(passage)` (`engine/src/commonMain/kotlin/pianoanchor/engine/notation/CountSyllables.kt`) returns `(tick, syllable)` pairs for every distinct note onset and written rest start in the passage, sorted by tick:

- **Simple metres** (such as 4/4, 3/4, 2/4): an onset or rest start on beat *n* gets `"n"`, and one on the eighth half-beat between beats gets `"&"`.
- **Compound metres** (`6/8`, `9/8`, `12/8`): each eighth position within the bar gets its number (`"1"`–`"6"` in `6/8`).
- **Other subdivisions** (such as sixteenths): no syllable is emitted.
- **Pickups:** a pickup note or rest keeps its offset inside bar 0, so a one-beat pickup in 4/4 is `"4"`.

