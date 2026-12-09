# Beginner course

The design of Piano Anchor's first course, agreed with the owner in a `/grilling` session on 2026-11-15. The decision
is recorded in ADR 0026 (`docs/adr/0026-concept-cards-and-five-step-lessons.md`). The work is in `docs/ROADMAP.md`
under "Next up".

Why a redesign: the owner's hardware check showed that the units test the learner but never explain anything. For
example, the black-keys unit doesn't say what black keys are. On the first timed run the owner played through the
count-in, held every key for 0.3 s and couldn't tell what they had played. Results showed "±1345 ms" and "0%" with
no explanation.

## Who and where to
- **Learner:** an adult who has never played and can't read music. The course assumes nothing, not even what a note
  or a beat is.
- **Goal, after about 3 months:** play simple songs with both hands from music, melody in the right hand and a few
  chords in the left. The last piece is Ode to Joy with left-hand chords.
- **Day:** 10–15 minutes. Review quizzes, then one new concept, then a song.

## How the order was chosen
The order follows two adult method books (Alfred's Adult All-in-One Level 1 and Faber's Adult Piano Adventures
Book 1). They were read for their ideas and order only; no exercises, wording or songs were taken. Both books:
- spend their first stage on the keys only, with no staff, and play by finger numbers and hand positions;
- clap and count before playing, adding note values one at a time;
- read music from landmark notes (middle C, treble G, bass F) and by distance (step, skip), not letter by letter;
- hold sharps and flats until after reading has started.

Reading practice starts with the treble clef (concept 13): from then on Today's warm-up adds a short *note round* of
three staff-note cards (`docs/algorithms/quizzes.md`, "Note rounds").

Neither book says why black keys exist. Piano Anchor does: every concept explains why it exists and why it comes
now.

The owner chose middle C as the first sound, ahead of free play on the black keys. That gives the course its first
hook: middle C glows, the learner plays it, and the app asks how to find it without the light. The black keys are
the answer.

## Concept card
Every concept has a card with four required one-line fields. A content test fails if any field is empty. The 32 cards are
in `ConceptCards.kt` (type `ConceptCard`); showing and animating them comes later.

| Field | Answers | Black keys, for example |
|---|---|---|
| What | What it is | The raised keys, in groups of 2 and 3. |
| Why | Why it exists | The groups let you find any note without labels, and the black keys fill the steps between white keys. |
| How | How it's used | Sharps and flats; songs in other keys. |
| When | When you meet it | Now, as landmarks for finding notes. Later, as sharps and flats. |

Each card has a 3–5 s looping animation drawn in Compose, such as a hand curving or finger numbers lighting up. No
video files: drawn animations add nothing to the APK's size, work offline, follow the theme and text direction, can
be translated and describe themselves to TalkBack.

## Lesson shape
Every lesson has five steps:
1. **Why:** the card, about 10 s.
2. **See:** the app plays the idea while the keys light up and the cursor moves. The learner can skip it.
3. **Try:** one small action, checked by the piano.
4. **Use:** a tiny piece that uses the idea.
5. **Recap:** one line: "You’ve learned ___. Next: ___."

Rules:
- **Hear it first:** every passage plays once before the learner tries it, and they can skip that.
- **Beat from day 1:** the click is there from the beat lesson on, but timing isn't judged until the course says so.
  A timed run shows a visible count-in ("3, 2, 1, play") and a clear start cue. Timing is judged only where it is the
  concept itself: how long a note is held, the accent on beat 1 and, from Unit 4, the spacing of taps in a rhythm. The
  Try of such a concept says what was off ("That one came early") and the check goes on.
- **Wrong key:** the key pressed flashes grey and the right key glows. One plain line explains, for example "That was
  D. C is just left of the two black keys." No red, no sound, and the app waits.
- **Nothing locked:** every lesson is open. Today shows one suggested "Next" card that moves only past passed
  concepts. Opening a later lesson is fine; its card says what it builds on. Timing and note length improve through
  review and never block a lesson. A learner who took the onboarding's placement test starts at the first unit they
  did not pass: the skills of the earlier units count as passed and learned, so "Next" is that unit's first concept and
  not Unit 0's lessons (`docs/algorithms/learner-model.md`).
- **Mastery:** passing a lesson takes two steps and being **Learned** a third. The Try is clean several times in a row
  (`LESSON_TRY_REPS`; `LESSON_TRY_REPS_LONG` for a check of `LESSON_TRY_LONG_NOTES` or more notes; one for a check the
  app can't verify, like "finger 3"); a wrong key sets the count back to 0. The Use piece, opened from the lesson with
  hints off (no amber band, no Unit 0 glow, no Hint button), is played clean once in wait mode: that **passes** the
  concept. The pass enters review, so the concept comes back as a quiz on a later day; passing that quiz unaided makes
  it **Learned** (a star beside its tick). A failed quiz keeps it passed. Skip still moves on without passing. Tempo
  is not part of passing.
- **Transferred:** a separate course mark for demonstrating a passed skill in unfamiliar music on a later learner day.
  The learner earns it with a clean, timed full check without hints, on the first learner day they play that phrase.
  The rest check becomes due the day after the concept passes. It offers up to two takes of a fresh phrase per
  learner day until the skill is transferred. Feedback names the first early, late, or missed entry after a rest
  and the bar where it happened.
  Today offers the check as an optional first warm-up card, "New music: keep the beat through a rest" (about a
  minute); skipping it changes nothing. The run is unaided: a still score, no key band or note letters, and the click
  sounds in the lead-in only (one bar, two at slow tempos) whatever the click setting says. The Hint button stays, but a take with a hint is aided and counts for nothing.
  After a slip Results name the bar and offer "Practise the rest" (the lesson at Try) and "Try again" while takes
  remain, else "Tomorrow, a new phrase."; a clean take says "Shown in new music."
- **Memorised:** Songs adds this badge when a clean run without hints in Memory mode comes on a later learner day than
  the first clean run with the notes. This badge belongs to the piece.
- **Review:** learned concepts come back as 10–20 s quizzes checked by the piano ("play all the Fs", "a skip up from
  E", "hold C for 2 clicks"), scheduled by the existing review planner into the warm-up.
- **Results in words:** say what happened and give one tip, for example "You started a beat late. Notes were short:
  hold each for one full click." The numbers move behind a "Details" tap.

## Screen
Landscape. The card and its animation sit on the left, the task or staff on the right, and a keyboard strip runs
along the bottom and lights keys. Only the right side changes between steps. A dot row shows the five steps.

```
┌──────────────┬───────────────────────┐
│ BLACK KEYS   │ TRY                   │
│ [animation]  │ Play every C you can  │
│ What …       │ find: 3 of 8 ✓        │
│ Why  …       │                       │
│ ●●●○○        │                       │
├──────────────┴───────────────────────┤
│ keyboard strip, lit keys             │
└──────────────────────────────────────┘
```

## The map

Today shows the map as a compact strip under its session hero and a full path behind "Full path" (units 0 to 7 in
the order below; nothing is locked, and a finished course reads "Course complete"). Each concept carries one of the
words Learned, Practised, In progress, Next or Not started, and "Review due" beside it when a recall check is due
(`docs/ui/living-studio.md`, Today screen).

"Why here" is the reason for the position. The Try is what the piano checks.

### Unit 0: Meet the piano (no staff, every key lit)
| # | Concept | Why here | Try |
|---|---|---|---|
| 1 | Sit, hand shape, fingers 1–5 | Every later step names a finger. | "Any key with finger 3". The app can't see fingers, so it trusts the learner. |
| 2 | Middle C | The first sound and home base; everything is placed relative to it. | Play the glowing key. |
| 3 | Black keys, groups of 2 and 3 | They answer "how do I find C without the light?" | No light: find C, just left of a 2-group. |
| 4 | High and low, all the Cs | The pattern repeats every 7 white keys, with the same names. | Play every C on the keyboard, from 0 of 8 to 8 of 8 (88 keys). |
| 5 | Steady beat | Music has a pulse; later, timing is judged against it. | Play C eight times with the click. |
| 6 | Quarter and half notes | Notes have lengths; this fixes letting go too soon. | Hold C for 2 clicks. |
| 7 | C D E, then F G A B | The names hang on the 2-groups and 3-groups. | "Play every F". |

### Unit 1: Five-finger tunes (right hand, then the first staff)
| # | Concept | Why here | Try |
|---|---|---|---|
| 8 | Right-hand C position | One finger per key: play without looking or moving. | Play C to G and back. |
| 9 | Steps and skips | Tunes move by the next key or by jumping one key; reading by distance builds on this. | "A skip up from E". |
| 10 | First tunes by finger number | Real music with what is known. Public domain only. | Hot Cross Buns, Mary Had a Little Lamb. |
| 11 | Bar lines, counting to 4 | They group the beats so the learner knows where they are. | Stress beat 1. |
| 12 | The staff, middle C, steps | Higher on the page is higher on the piano; steps go line to space. | Read 3 notes and play them. |
| 13 | Treble clef = G, skips | A second landmark; skips go line to line. | Find G from the clef. |
| 14 | Soft and loud (p, f) | Expression; the piano measures how hard keys are struck. | Play soft, then loud. |

### Unit 2: Left hand, then both hands
| # | Concept | Why here | Try |
|---|---|---|---|
| 15 | Left-hand C position | A mirror of the right: finger numbers run the other way. | Finger 5 on the C below middle C. |
| 16 | Bass clef = F, whole note | The left hand's landmark. | Hold for 4 clicks. |
| 17 | Grand staff, hands taking turns, rests | Both staves at once; a rest is silence that is still counted. | Tap and play Rest steps, then play Quiet turns. |
| 18 | 3/4 time, dotted half note | A second metre: the waltz. | A waltz. |
| 19 | Hands together, left hand holding | The left keeps a steady pulse while the right hand changes rhythm. | Play Steady left and Steady Left, then check the pulse on a later day. |

### Unit 3: Chords and songs (the goal)
| # | Concept | Why here | Try |
|---|---|---|---|
| 20 | C chord, fingers 1-3-5 | A chord is notes played together; it backs a tune. | All three notes land together. |
| 21 | G and F chords, chord symbols | Move to the next chord on the beat. | Practise the transition, play Change and Sing, then check a new progression. |
| 22 | Melody plus chords | The goal. | Ode to Joy with chords. |
| 23 | Sharps and flats | The black keys' second job, closing the loop from step 3. | Play C♯. |

Left for the next course (Course 2, below): the G position, the pedal and scales.

## Course 2
Course 2 builds on the finished first course (Units 0 to 3) and continues the numbering: Units 4 to 7
(eighth notes, G position, pedal, scales; ADR 0026) are all built, which completes course 2. Its concepts are on the CORE track
like the first 23 and continue the map order. Prerequisites only steer "Next"; every lesson stays open.

### Unit 4: Eighth notes and the dotted quarter (right-hand C position, Unit 3's left-hand chords)
| # | Concept | Why here | Try |
|---|---|---|---|
| 24 | Eighth notes, "1 and" | Music moves faster than the beat; two even notes in one click. | Eight even taps at 60 BPM, each half a click apart. |
| 25 | Eighth pairs in tunes | A beam shows which notes share a click. | One click of quarters, a beamed pair, then a quarter: 1 2 3 & 4. |
| 26 | Dotted quarter and eighth | A dot adds half a length: the long-short swing of Jingle Bells and Ode to Joy. | Count 1 (2) &, then the next click. |
| 27 | A song with eighths | Puts eighths and the dotted quarter into music the learner knows. | The Jingle Bells chorus with left-hand chords, played in Use (no separate Try). |

The prerequisites are bars-and-counting and melody-and-chords for eighth notes, then each concept needs the one before
it; the song also needs melody-and-chords. A Rhythm Try plays with the click after a one-bar count-in and judges each
gap between taps (`docs/algorithms/try-checks.md`). The three length concepts (`quarter-and-half`,
`bass-clef-whole-note`, and `dotted-quarter`) set `holdFirst` (`RhythmPrep.HOLD`) so their Use step starts with tap
and hold before the pitched run.

Passages: Running steps (eighth notes), Skipping eighths (eighth pairs, both hands), Long, short (dotted quarter) and
Jingle Bells (chorus only, public domain, 1857; the left-hand chords are our own arrangement). The sight-reading
staircase gains levels 9 and 10 with these note values (`docs/algorithms/sight-reading.md`), and the placement test
gains a fifth piece, Jingle Bells (`docs/algorithms/learner-model.md`).

### Unit 5: G position and the key of G (both hands on G A B C D, one sharp)
| # | Concept | Why here | Try |
|---|---|---|---|
| 28 | Right-hand G position | A new home lets tunes that sit higher be played without moving the hand. | G A B C D and back, thumb on the G above middle C. |
| 29 | Left-hand G position | The left hand moves to G with the right, so both hands can play in G. | D3 down to G2, thumb to little finger. |
| 30 | The key of G | A scale on G needs F sharp; the sharp at the start of each staff means every F is F sharp. | Find every F sharp on the keyboard (7 keys). |
| 31 | G and D7 chords | The two main chords in G; D7 in its short form (F sharp, C, D) moves only two fingers. | F sharp, C and D together. |
| 32 | Melody plus chords in G | Puts the key, both positions and the chords together. | Go Tell Aunt Rhody with chords, played in Use (no separate Try). |

Prerequisites: right-hand G position needs the C position and the song of Unit 4; the left-hand position needs the
left-hand C position and the right-hand G position; the key needs sharps and flats and the right-hand G position; the
chords need the left-hand position and the key; the song needs the chords. The left hand sits on G2 to D3, which stays
on the bass staff without ledger lines, and the D7 shortcut's F sharp is the key just below it.

Passages (all in the key of G, so both staves show one sharp): G position walk, Left hand in G, F sharp in G (the hand
moves one key lower, F sharp on finger 1), G and D7 (both hands) and Go Tell Aunt Rhody (public domain: an American folk song
of the 19th century whose tune goes back to a melody in Rousseau's 1752 opera Le Devin du village; this simplified
melody and the left-hand chords are our own arrangement). The sight-reading staircase gains levels 11 and 12
(`docs/algorithms/sight-reading.md`) and the placement test a sixth piece, Go Tell Aunt Rhody
(`docs/algorithms/learner-model.md`).

### Unit 6: Legato and the pedal (joined notes, the sustain pedal, 3/4)
| # | Concept | Why here | Try |
|---|---|---|---|
| 33 | Legato touch | Joined notes sing like a voice instead of sounding one at a time. | C D E F G F E D C, each key down as the one before comes up. |
| 34 | The sustain pedal | It keeps the sound ringing after the hands lift and joins what the hands cannot reach. | Pedal down, the C chord, lift the hand, let it ring. |
| 35 | Changing the pedal | Held through a chord change the old chord blurs, so the pedal changes after each chord. | C, F, G, C chords, the pedal changing after each. |
| 36 | A song with pedal | Puts legato, the pedal and pedal changes together in a slow song. | Amazing Grace in 3/4, played in Use (no separate Try). |
| 37 | A legato song | Joins a song with the fingers alone, the way into Unit 7 on a piano without a pedal. | Evening song in 3/4, played in Use (no separate Try). |

Prerequisites: legato needs the right-hand C position and the song of Unit 5; the pedal needs legato and the C chord;
pedal changes need the pedal and the G and F chords; the song needs pedal changes and 3/4 time; the legato song needs legato, the G and F chords and 3/4 time. Pedal marks show as a
line under the staff with a notch at each change; they are drawn and never affect the band, but they gate passing a pedal
concept: it passes only on a clean, hint-free Wait run with at least as many pedal presses as the passage has pedal marks.
When such a run of an unpassed pedal concept pressed the pedal fewer times than there are marks, Results adds one line
under the headline: "Clean notes. Use the pedal at each mark to pass the pedal lesson." It is not shown on a piano set
to No pedal. A concept that
uses the pedal as music (the pedal, pedal changes, the song) turns off the pedal tap's "continue" in its lesson.

Passages: Joined steps (4/4), Ringing chords (the pedal rings through the rest bars), Pedal changes (one pedal span per
bar), Evening song (3/4, 66 BPM, an original piece: a slow legato melody over held C, F and G chords, no pedal marks) and Amazing Grace (3/4, 72 BPM, public domain: the hymn tune "New Britain", printed 1829, words by John Newton,
1779; this simplified melody and the left-hand chords are our own arrangement). Amazing Grace starts with a pickup quarter.
The left hand and pedal enter at the first full bar, and the pedal changes once in each of the 14 full bars. Where the right hand's G3 would repeat the C chord's G, the chord is
played in second inversion (G2 C3 E3). The sight-reading staircase gains level 13 (`docs/algorithms/sight-reading.md`)
and the placement test a seventh piece, Amazing Grace (`docs/algorithms/learner-model.md`). Scales and thumb-under are
Unit 7.

No pedal: on a piano set to No pedal, concepts 34-36 are skipped (they stay unpassed, and a pedal-free take never
passes them) and 37 opens Unit 7. Amazing Grace passes 37 too, so a learner with a pedal never sees it as a separate
lesson. When the piano has a pedal again, 34-36 come back as the next lessons in course order; all other progress is kept. The setting of the piano in use decides (the Ready piano); with none Ready it is the piano
seen last, and with none stored the pedal is assumed.
To set it, turn the "Sustain pedal" switch on the Pianos screen off, or tap "No pedal on this piano" in a pedal lesson (it
sets No and leaves the lesson). The first pedal press the lesson sees from a piano set to No sets it back to Yes; silence
never sets No. Only lessons detect the pedal. The lesson's recap names the same next concept as Today.

### Unit 7: Scales with thumb-under (the thumb passes under the hand; closes course 2)
| # | Concept | Why here | Try |
|---|---|---|---|
| 38 | Thumb under | Five fingers reach more than five keys, so tunes can climb past the hand position. | C D E F G A G F E D C evenly on the click: C D E, thumb under to F, up to A and back. |
| 39 | The C major scale | Most music is built from scales, so playing them smoothly makes tunes easy. | C4 to C5 and back, 15 notes evenly at 60 BPM. |
| 40 | The G major scale | The same steps as C starting on G, which is why the key of G needs F♯. | G4 to G5 and back, evenly at 60 BPM. |
| 41 | Left-hand C scale | Both hands need to run along the keys; the left hand crosses the other way. | C3 to C4 and back, evenly at 60 BPM. |
| 42 | A song with a scale | Puts the scale and the finger crossing into music the learner knows. | Joy to the World, played in Use (no separate Try). |

Prerequisites: thumb-under needs the right-hand C position and the legato song; the C scale needs thumb-under; the G
scale needs the C scale and the key of G; the left-hand scale needs the C scale and the left-hand C position; the song
needs the C scale and the dotted quarter. Every scale Try is one octave up and down at 60 BPM in quarters; a wrong key
keeps the count but a timing slip restarts the scale (`EvenSequence`, `docs/algorithms/try-checks.md`). Evenness stands
in for a smooth thumb-under, since the app can't see fingers; the card's How text gives the fingering.

Passages: Thumb under walk, C major scale, G major scale (key of G) and Left-hand C scale (all 4/4, 66 BPM, original
exercises) and Joy to the World (4/4, 80 BPM, public domain: the tune "Antioch", arranged by Lowell Mason, 1839, words
by Isaac Watts, 1719; the first two lines only, and this simplified melody and the left-hand chords are our own
arrangement). The sight-reading staircase gains level 14 (`docs/algorithms/sight-reading.md`) and the placement test an
eighth piece, Joy to the World (`docs/algorithms/learner-model.md`). Out of scope: scales hands together, two-octave
scales, minor scales and scales in other keys.

## Course 3

The goal after about three months is a mix of reading and harmony: the learner reads beyond the fixed C and G homes
(shifts, ledger lines, pickups, 6/8) and plays a melody from a lead sheet with a left-hand pattern of their own. The
units alternate reading and harmony: 8 reading, 9 harmony, 10 reading, 11 harmony, which closes course 3. The
repertoire is as in courses 1 and 2: public-domain tunes in our own simplified arrangements, each with a rights record,
plus original exercises, and one familiar piece per unit, played in Use. The numbering continues after concept 42.
Units 8 to 11 are all built, which completes course 3.

### Unit 8: Moving the hand (reading; opens course 3)
| # | Concept | Why here | Try |
|---|---|---|---|
| 43 | Middle C position | Tunes that cross middle C pass from one hand to the other without moving either. | F3 up to G4 by step: the left hand from F to middle C, then the right hand from middle C. |
| 44 | Shifting the hand | Five fingers cover five keys; moving the hand reaches the rest of the keyboard. | C E G in C position, then the hand moves up: G B D in G position. |
| 45 | Notes above the treble staff | High tunes run past the staff, and ledger lines extend it one line at a time. | Play C6, not lit. |
| 46 | Notes below the bass staff | Bass lines dig below the staff, and ledger lines extend it downwards. | Play C2, not lit. |
| 47 | A song with a shift | It puts moving the hand into a song everyone knows. | Twinkle, Twinkle, Little Star, played in Use (no separate Try). |

Prerequisites: middle C position needs the left-hand C position and the scale song; shifting the hand needs the
right-hand G position and middle C position; the high ledger notes need the treble clef and shifting; the low ledger
notes need the whole note in the bass clef and the high ledger notes; the song needs shifting and melody and chords.

Passages: Thumbs on middle C (4/4, 72 BPM), Step up a position (4/4, 72 BPM), Above the staff and Below the staff (4/4,
66 BPM), all original exercises, and Twinkle, Twinkle, Little Star (4/4, 84 BPM, public domain: sung to the French
melody "Ah ! vous dirai-je, maman", printed in 1761, with Jane Taylor's words of 1806; this simplified melody and the
left-hand chords are our own arrangement: the middle phrases are played an octave higher, so the hand moves up a
position and back). Twinkle also carries the shifting skill, so playing it can pass that concept
as Amazing Grace does for legato. Sight-reading level 15 and Twinkle as the placement test's ninth piece are done.

### Unit 9: Broken chords and inversions (harmony)
| # | Concept | Why here | Try |
|---|---|---|---|
| 48 | Inversions | Choosing the stack that is closest lets the hand change chords without jumping. | The C chord in first inversion (E3 G3 C4) together. |
| 49 | Broken chords | A broken chord keeps the sound moving where a held chord would stand still. | C3 G3 E3 G3 evenly at 60 BPM. |
| 50 | Waltz bass | It gives three-beat music its swing: a deep ONE and two light answers. | Waltz in the bass, played in Use (no separate Try). |
| 51 | A song with a waltz bass | It puts the waltz bass under a tune the learner may know. | Daisy Bell, played in Use (no separate Try). |

Prerequisites: inversions need the G and F chords and the song with a shift; broken chords need inversions; the waltz
bass needs broken chords and 3/4; the song needs the waltz bass and the G and D7 chords.

Passages: Three ways to stack C, Broken C, F and G (4/4, 60 BPM) and Waltz in the bass (3/4, 72 BPM), all original
exercises, and Daisy Bell (3/4, 88 BPM, key of G, public domain: words and music by Harry Dacre, published 1892, and
Dacre died in 1922; the first two phrases plus a closing phrase of our own, and the waltz bass on G, C and D7, are our
own arrangement). Sight-reading level 16 and Daisy Bell as the placement test's tenth piece are done.

### Unit 10: Pickups and 6/8 (reading)
| # | Concept | Why here | Try |
|---|---|---|---|
| 52 | The pickup | Many songs begin on an upbeat, like a breath before the first strong word. | Up-beat start, played in Use (no separate Try). |
| 53 | 6/8: two big beats | Music in 6/8 rocks or rolls in twos instead of marching in fours. | C4 on four dotted quarters. |
| 54 | Long-short in 6/8 | This lilt is the sound of most 6/8 tunes. | C4 as quarter, eighth, quarter, eighth, then a dotted quarter. |
| 55 | A song in 6/8 | It puts 6/8's long-short lilt into a slow song. | Silent Night, played in Use (no separate Try). |

Prerequisites: the pickup needs bars and counting, eighth notes and the song with a waltz bass; 6/8 needs the dotted
quarter and the pickup; long-short needs 6/8; the song needs long-short and the shifting skill.

Passages: Up-beat start (4/4 with a one-beat pickup, 72 BPM), Two big beats and Long, short in six (6/8, 72 BPM), all
original exercises, and Silent Night (6/8, 72 BPM, public domain: music by Franz Xaver Gruber, 1818, words by Joseph
Mohr, 1816; Gruber died in 1863; the simplified melody and the held left-hand chords on C, F and G are our own
arrangement). The 6/8 Try checks use 90 quarter-note BPM, a dotted-quarter pulse of 60. Practice's count-in already
counts in the pulses of the metre (two in 6/8, issue 344). Sight-reading level 17, Silent Night as the placement
test's eleventh piece, and the card scenes for Unit 10 are done.

### Unit 11: Lead sheets (harmony; closes course 3)
| # | Concept | Why here | Try |
|---|---|---|---|
| 56 | Chord symbols | Songbooks write only the tune and the chord names; the left hand fills in. | The G chord (G2 B2 D3) together (`Chord`), then check a level-18 phrase later. |
| 57 | Alternating bass | It gives a song a walking, steady bass with only two notes. | C3 G3 C3 G3 evenly at 60 BPM (`EvenSequence`). |
| 58 | The key of F | F major needs B flat to keep the same pattern of steps as C. | Find every B flat on the keyboard (`FindAll`). |
| 59 | A minor | Minor keys sound darker; the E chord's G sharp leads strongly back home to A. | The E chord (E2 G#2 B2) together (`Chord`). |
| 60 | A lead-sheet song | It puts reading chord symbols into a song from four hundred years ago. | Greensleeves, played in Use (no separate Try). |

Prerequisites: chord symbols need the G and F chords and the 6/8 song; alternating bass needs chord symbols and middle
C position; the key of F needs sharps and flats, the key of G and alternating bass; A minor needs the key of F and chord
symbols; the song needs A minor, alternating bass and the pickup.

Passages: Chords by name (4/4, 66 BPM, lead sheet with `freeLeftHand` and C, F, G, C chord line), Root and fifth (4/4,
72 BPM), F and its B flat (4/4, 72 BPM, key of F) and A minor walk (4/4, 66 BPM), all original exercises, and
Greensleeves (3/4 with a one-beat pickup, 76 BPM, public domain: an English ballad tune of the late 16th century; the
simplified melody and the chord line Am, G, F and E with `freeLeftHand` are our own arrangement). Chord fit judges the
free left hand and chord symbols draw above the staff. Sight-reading level 18, Greensleeves as the placement test's
twelfth piece, the later-day check for chord symbols, and the card scenes for Unit 11 are done, completing course 3.

## Course 4

The goal after about three months is technique and keys: scales with both hands together, two octaves, arpeggios, and
keys up to two sharps and two flats with their relative minors. The course ends with short public-domain classical
pieces. The repertoire is public-domain tunes in our own simplified arrangements, each with a rights record, plus
original exercises. The numbering continues after course 3 (concept 60), so Unit 12 opens with concept 61. Units 12 to
16 are built.

### Unit 12: Scales hands together (technique)
| # | Concept | Why here | Try |
|---|---|---|---|
| 61 | Contrary motion | Mirrored hands use the same fingers at the same time, the easiest way to start scales hands together. | Mirror scale, played in Use (no separate Try). |
| 62 | Parallel motion | Most music moves the hands the same way; the thumbs no longer match, so each hand keeps its own fingering. | Side by side, played in Use (no separate Try). |
| 63 | The G scale hands together | It moves hands-together scales into a key with a sharp. | G scale together, played in Use (no separate Try). |
| 64 | A song in both hands | The tune's first line is a C scale, so both hands play it as a song. | Joy to the World, both hands, played in Use (no separate Try). |

Prerequisites: contrary motion needs the C scale, the left-hand C scale, middle C position and the lead-sheet song;
parallel motion needs contrary motion; the G scale needs parallel motion and the G scale; the song needs parallel motion
and the G scale together.

Passages (every Try is the concept's two-hand passage, judged in Wait mode like the waltz bass): Mirror scale (4/4,
60 BPM; the right hand climbs C4 to C5 while the left descends from C3 to C2, then both return), Side by side (the same
right hand over a left hand two octaves lower, C2 to C3), G scale together (in G, the same two octaves apart) and Joy
to the World, both hands (66 BPM; public domain: Lowell Mason's 1839 arrangement of the tune "Antioch", words by Isaac
Watts, 1719; the right hand as in Unit 7, the left hand doubling the falling scale two octaves below for four bars and
then holding chords, which is our own). The first three are original exercises. The left hand stays below middle C (the
staff split), and the lowest note is C2, the bottom key of a 61-key piano. Out of scope here: a sight-reading level, a
placement piece, a later-day check and card scenes (follow-ups).

### Unit 13: Two octaves and arpeggios (technique)
| # | Concept | Why here | Try |
|---|---|---|---|
| 65 | The two-octave C scale | Longer runs need the thumb to pass under more than once. | C4 to C6 and back evenly at 60 BPM (`EvenSequence`). |
| 66 | The C arpeggio | Arpeggios spread a chord across the keyboard, in accompaniments and pieces. | C E G C E G C and back evenly at 60 BPM (`EvenSequence`). |
| 67 | G and F arpeggios | One shape, moved, gives the three main chords of C. | The G arpeggio, G4 to G6 and back evenly at 60 BPM (`EvenSequence`); the F shape is practised in Use. |
| 68 | A piece of arpeggios | It turns the arpeggio into music. | Rising Chords, played in Use (no separate Try). |

Prerequisites: the two-octave scale needs the song in both hands; the arpeggio needs the two-octave scale and broken
chords; the G and F arpeggios need the C arpeggio; the piece needs the G and F arpeggios.

Passages: Two octaves up (right hand only, 60 BPM), Arpeggio steps and G and F shapes (60 BPM, a held open fifth in the
left hand), all original exercises, and Rising Chords (4/4, 66 BPM, eight bars). Rising Chords replaces the drafted
Bach Prelude: it is an original piece, each bar a right-hand broken chord in eighths, up and back down, over a held
left-hand chord (C, A minor, F, G, C, F, G, C). The highest note of any check is G6 (MIDI 91), within a 61-key piano.
The key strip shows whole octaves around a check's notes, so the G arpeggio shows three octaves. Out of scope here: a
sight-reading level, a placement piece, a later-day check and card scenes (follow-ups).

### Unit 14: Keys of D and B-flat (keys)
| # | Concept | Why here | Try |
|---|---|---|---|
| 69 | The key of D | The key of D sits well for many folk songs and fiddle tunes. | Find every C sharp (`FindAll`). |
| 70 | The D scale and its chords | A key's scale and chords are the notes and harmony its songs use. | D4 to D5 and back evenly at 60 BPM (`EvenSequence`); the chords (D, G, A7) are practised in Use. |
| 71 | The key of B-flat | B-flat is a common key for songs and wind instruments. | Find every E flat (`FindAll`). |
| 72 | The B-flat scale and its chords | It puts the two flats under the fingers. | B-flat4 to B-flat5 and back evenly at 60 BPM (`EvenSequence`); the chords (B-flat, E-flat, F) are practised in Use. |
| 73 | A song in D | A lively tune that puts the key of D to use. | Oh! Susanna, played in Use (no separate Try). |

Prerequisites: the key of D needs the key of G and the arpeggio piece; the D scale needs the key of D and the G scale;
the key of B-flat needs the key of F and the D scale; the B-flat scale needs the key of B-flat; the song needs both
scales and the pickup.

Passages: Two sharps and Two flats (right hand only, 66 BPM), D scale with chords and B-flat scale with chords (60 BPM,
held chords below middle C), all original exercises, and Oh! Susanna (4/4, 72 BPM, a two-eighth pickup; public domain:
Stephen Foster, 1848, the verse tune only, over held D and A7 chords, our own arrangement). Oh! Susanna replaces the
drafted Simple Gifts, whose exact notes could not be given reliably. Out of scope here: a sight-reading level, a
placement piece, a later-day check and card scenes (follow-ups).

### Unit 15: Minor keys (keys)
| # | Concept | Why here | Try |
|---|---|---|---|
| 74 | Natural minor | Minor keys give music a darker, sadder colour. | E natural minor, E4 to E5 and back evenly at 60 BPM (`EvenSequence`). |
| 75 | Harmonic minor | The raised seventh leans strongly back to the home note. | E harmonic minor (D sharp), E4 to E5 and back evenly at 60 BPM (`EvenSequence`). |
| 76 | D minor | It brings minor to a key with a flat. | D harmonic minor (B flat, C sharp), D4 to D5 and back evenly at 60 BPM (`EvenSequence`). |
| 77 | A minor-key song | It puts the minor scale and its raised seventh into a song. | Lantern Song, played in Use (no separate Try). |

Prerequisites: natural minor needs A minor, the key of G and the song in D; harmonic minor needs natural minor; D minor
needs harmonic minor and the key of F; the song needs D minor.

Passages: E minor walk and Raised seventh (66 BPM, E minor), D minor steps (60 BPM, D minor), all original exercises
over held chords below middle C, and Lantern Song (4/4, 72 BPM, eight bars in D minor over Dm, Gm and A chords), an
original piece. Lantern Song replaces the drafted Joshua Fit the Battle of Jericho, whose exact notes could not be
given reliably. Out of scope here: a sight-reading level, a placement piece, a later-day check and card scenes
(follow-ups).

### Unit 16: Classical pieces (closes course 4)
| # | Concept | Why here | Try |
|---|---|---|---|
| 78 | Phrasing | Slurs shape music into phrases, like breaths in speech. | The slurred phrase G4 A4 B4 C5 D5, joined (`Legato`). |
| 79 | Staccato | Staccato makes music bounce and sparkle. | G4 G4 A4 A4 B4, short and detached at 72 BPM (`Staccato`). |
| 80 | Minuet in G | One of the best-known early classical pieces. | The first passage, Minuet in G, in Use. |
| 81 | Für Elise | Beethoven's famous theme, ending course 4. | The first passage, Für Elise, in Use. |

Prerequisites: phrasing needs legato and the minor-key song; staccato needs phrasing; the minuet needs phrasing,
staccato and the G scale hands together; Für Elise needs the minuet.

Passages: Slur and lift (4/4, 66 BPM, G) and Short and light (4/4, 72 BPM, G), original exercises; Minuet in G (3/4, 84
BPM, 16 bars with five slurs in each half and staccato on the repeated Gs; Minuet in G major from the Notebook for Anna
Magdalena Bach, 1725, attributed to Christian Petzold, public domain; the simplified left hand, slurs and staccato are
our own arrangement); Für Elise (3/8, 60 BPM, A minor, with a two-sixteenth pickup; Beethoven, about 1810, public
domain; simplified opening with held left-hand notes, our own arrangement). Für Elise replaces the drafted Ecossaise,
whose exact notes could not be given reliably. It uses sixteenth notes (the engraving supports them since issue 505).
Out of scope here: a sight-reading level, a placement piece, a later-day check and card scenes (follow-ups).

Follow-ups: sight-reading levels 19 to 23; placement pieces for units 12 to 16; later-day checks for one technique
skill and one key skill.

## Existing content
The new map came first, then each existing passage was kept under the concept it exercises. Done in issue 181. Ids
and notes are unchanged; only the skills they list changed. Pieces stay pieces.

| Concept | Passages |
|---|---|
| Middle C | Middle C march |
| Black keys, groups of 2 and 3 | Twos and threes, Twos and threes coming down, Which C is middle? |
| High and low, all the Cs | All the Cs, Cs up and down |
| Steady beat | Steady quarters |
| Quarter and half notes | Half and quarter |
| Right-hand C position | C-D-E, Five-finger walk |
| Steps and skips | Step up, step down; Skipping stones |
| First tunes by finger number | Hot Cross Buns, Mary Had a Little Lamb, Au clair de la lune |
| Bar lines, counting to 4 | Steady skipping, Lightly Row |
| Treble clef = G, skips | Ode to Joy |
| Left-hand C position | Left hand walk, Left hand steps |
| Bass clef = F, whole note | Long notes, Low whole notes |
| Grand staff, hands taking turns, rests | Rest steps, Quiet turns, Turn-taking, Echo |
| 3/4 time, dotted half note | Waltz in C, Three-beat steps |
| Hands together, left hand holding | Steady left, Steady Left, Hold and play, Ode to Joy with a held bass |
| G and F chords, chord symbols | Three chords, Change on the beat, Change and Sing |
| Melody plus chords | Hold and sing, Lightly Row with chords, Ode to Joy with chords |

Every piece of Unit 1 and of the "More songs" unit has a chord line for the play-along backing
(`docs/algorithms/play-along.md`), as do Lightly Row with chords, Ode to Joy with chords, Jingle Bells and Go Tell Aunt
Rhody. The chord lines are our own harmony, like the notes: the tunes' rights records cover the melody, and the chords
are written for Piano Anchor.

The optional "More songs" unit after Unit 3 keeps Close moves, Minor colour, When the Saints Go Marching In and
Four-chord walk (skills: first inversions, A minor, the four-chord progression).

New original passages, one per concept that had none: Five fingers (hand shape), Every F, every B (white key names),
Steps on the staff, Soft, then loud, C chord held then on the beat, and Sharp phrase (sharps and flats).
