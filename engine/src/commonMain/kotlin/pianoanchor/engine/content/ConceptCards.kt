package pianoanchor.engine.content

import pianoanchor.core.model.ConceptCard

/**
 * The concept cards of the 32 course skills, in map order (`docs/course/beginner-course.md`). Each field is one plain
 * sentence for a total beginner and uses no term the course hasn't introduced by that concept. Text lives here, like
 * passage titles, and is translated with all content later. More songs and ear skills have no card.
 */
internal object ConceptCards {
    val all: List<ConceptCard> =
        listOf(
            ConceptCard(
                Skills.HAND_SHAPE.id,
                what =
                    "Sit tall, curve your hand like holding a ball, and number " +
                        "your fingers 1 (thumb) to 5 (little finger).",
                why = "Every later step tells you which finger to use, so you need the numbers first.",
                how = "A curved hand keeps each finger over its own key and ready to move.",
                whenMet = "Now, before any sound; the numbers come back in every lesson.",
            ),
            ConceptCard(
                Skills.MIDDLE_C.id,
                what = "Middle C is the C key nearest the middle of the piano.",
                why = "It is your home base, and every other key is found by how far it is from it.",
                how = "You will start almost every tune by finding it, and come back to it whenever you feel lost.",
                whenMet = "Now, as your very first sound; it glows so you can find it.",
            ),
            ConceptCard(
                Skills.BLACK_KEY_GROUPS.id,
                what = "The black keys come in groups of 2 and 3, alternating along the piano.",
                why =
                    "The groups let you find any key by touch without labels, " +
                        "so you can find middle C without a light.",
                how = "C sits just left of a group of 2 black keys, and F just left of a group of 3.",
                whenMet = "Now, as landmarks for finding keys; later they also play sharps and flats.",
            ),
            ConceptCard(
                Skills.HIGH_AND_LOW.id,
                what =
                    "Keys to the right sound higher and keys to the left sound lower, " +
                        "and the same pattern repeats along the piano.",
                why = "The pattern repeats every 7 white keys with the same names, so one landmark finds all of them.",
                how = "Use the group of 2 black keys to find every C, high or low, without looking at labels.",
                whenMet = "Now, right after the black keys, before any tune.",
            ),
            ConceptCard(
                Skills.STEADY_BEAT.id,
                what = "The beat is the steady pulse of music, like a ticking clock or your footsteps.",
                why = "Music needs a pulse, and later the app judges your timing against it.",
                how = "Play one note on each click; listen to the click and let it lead your hand.",
                whenMet = "Now, from the first beat lesson; timing is not judged yet.",
            ),
            ConceptCard(
                Skills.QUARTER_AND_HALF.id,
                what = "A note has a length: a quarter note lasts one click and a half note lasts two.",
                why = "Notes that are too short are the most common beginner slip, so length comes before tunes.",
                how = "Press on the click and keep the key down for the whole count before you let go.",
                whenMet = "Now, once you can keep a beat; whole notes come later.",
            ),
            ConceptCard(
                Skills.WHITE_KEY_NAMES.id,
                what = "The white keys are named C D E F G A B, then the names start again.",
                why = "The names hang on the black-key groups, so you can find any of them by feel.",
                how = "C D E are around the group of 2 and F G A B are around the group of 3.",
                whenMet = "Now, once you can find C; you will need the names to play tunes.",
            ),
            ConceptCard(
                Skills.RH_C_POSITION.id,
                what = "In the right-hand C position, thumb rests on middle C and fingers 1 to 5 sit on C D E F G.",
                why = "One finger per key means you can play without looking down or moving your hand.",
                how = "Keep the hand still and press each note with its own finger, up from C to G and back.",
                whenMet = "Now, as soon as you know the key names; all of Unit 1 uses it.",
            ),
            ConceptCard(
                Skills.STEPS_AND_SKIPS.id,
                what = "A step goes to the next key; a skip jumps over one key.",
                why = "Tunes move by steps and skips, and later you will read music by how far notes move.",
                how = "From C, a step up is D and a skip up is E.",
                whenMet = "Now, with your hand in position; it also helps you read music later.",
            ),
            ConceptCard(
                Skills.FINGER_NUMBER_TUNES.id,
                what = "A first tune is a real song you play from finger numbers alone.",
                why = "It is a whole song made only of what you already know, so real music starts on day one.",
                how = "Read the finger numbers, press the key each one points to, and keep to the beat.",
                whenMet = "Now, after steps and skips; no music reading needed yet.",
            ),
            ConceptCard(
                Skills.BARS_AND_COUNTING.id,
                what = "Bar lines cut music into groups of beats, and here each bar has four beats, counted 1 2 3 4.",
                why = "Counting to 4 tells you where you are in a bar, and beat 1 is the one you lean on a little.",
                how = "Count out loud 1 2 3 4, press a little harder on 1, and treat each bar line as a fresh start.",
                whenMet = "Now, after your first tunes; it also prepares you for reading music.",
            ),
            ConceptCard(
                Skills.STAFF_STEPS.id,
                what = "The staff is five lines on which notes sit, and higher on the page means higher on the piano.",
                why = "It is how music is written, and middle C is where you start reading it.",
                how = "A step moves from a line to the next space, or from a space to the next line.",
                whenMet = "Now, after counting; you start with just a few notes.",
            ),
            ConceptCard(
                Skills.TREBLE_CLEF.id,
                what =
                    "The treble clef is the curly sign at the start of the top " +
                        "staff; its curl circles the line for G.",
                why =
                    "A second landmark means you can find a note from a nearby " +
                        "one instead of counting from the bottom.",
                how = "A skip goes from a line to the next line, or from a space to the next space.",
                whenMet = "Now, once steps on the staff feel easy; it shows where the right hand plays.",
            ),
            ConceptCard(
                Skills.SOFT_AND_LOUD.id,
                what = "Soft is marked p and loud is marked f, and it is how hard you press the key.",
                why =
                    "Playing softer or louder is what makes a tune sound alive, " +
                        "and the piano can feel how hard you play.",
                how = "Press gently for p and a bit more firmly for f, with a relaxed arm.",
                whenMet = "Now, with tunes you can already play; the app does not grade loudness yet.",
            ),
            ConceptCard(
                Skills.LH_C_POSITION.id,
                what = "In the left-hand C position, fingers 5 to 1 sit on the C below middle C up to G.",
                why = "The left hand mirrors the right, but its finger numbers run the other way.",
                how = "Put your little finger, number 5, on the C below middle C and your thumb on G.",
                whenMet = "Now, after the right hand is steady; you will use it for bass notes and chords.",
            ),
            ConceptCard(
                Skills.BASS_CLEF_WHOLE_NOTE.id,
                what =
                    "The bass clef is the sign at the start of the lower staff, " +
                        "and its two dots surround the line for F.",
                why = "The left hand reads from the lower staff, and F is its landmark.",
                how =
                    "Find F between the two dots, and hold each whole note, an open oval with no stem, " +
                        "for four clicks.",
                whenMet = "Now, with the left hand ready; the left hand mostly holds long notes.",
            ),
            ConceptCard(
                Skills.GRAND_STAFF_TURNS_RESTS.id,
                what = "A rest is a beat of silence that you still count: the beat goes on while your hands wait.",
                why =
                    "Music breathes in its rests, and the next note only lands right " +
                        "if you kept counting through them.",
                how = "Lift your hand on the rest, keep counting, and come in exactly on the next beat.",
                whenMet = "Now, with both clefs known; hands take turns before they play together.",
            ),
            ConceptCard(
                Skills.THREE_FOUR_TIME.id,
                what = "In 3/4 time each bar has three beats, counted 1 2 3, like the lilt of a waltz.",
                why = "Music can count in 3 as well as in 4, and dances like the waltz feel this way.",
                how = "Count 1 2 3, and hold a dotted half note, which lasts the whole three beats.",
                whenMet = "Now, once counting in 4 is easy; it is the course's second time signature.",
            ),
            ConceptCard(
                Skills.HANDS_TOGETHER_HELD.id,
                what =
                    "Your left hand keeps a steady beat on low notes while " +
                        "your right hand plays a different rhythm on top.",
                why = "Most piano music has a steady part and a moving part; the steady hand holds the music together.",
                how = "Start the left-hand beat first, keep it even, and let the right hand fit its notes around it.",
                whenMet = "Now, after hands have taken turns; chords come next.",
            ),
            ConceptCard(
                Skills.C_CHORD.id,
                what = "A chord is notes played together; the C chord is C, E and G.",
                why = "A chord backs a tune with a fuller sound, and it is how the left hand will accompany you.",
                how = "Play fingers 1, 3 and 5 on C, E and G at the same moment, as one sound.",
                whenMet = "Now, once your left hand can hold notes; G and F chords come next.",
            ),
            ConceptCard(
                Skills.G_AND_F_CHORDS.id,
                what = "A chord change moves your hand from one chord shape to the next, landing exactly on the beat.",
                why =
                    "Songs change chords on the beat; a late change makes the whole band, " +
                        "or the whole song, stumble.",
                how =
                    "Look at the next chord before the change, move on the last beat, " +
                        "and land all three notes together.",
                whenMet = "Now, with the C chord known; most simple songs need only these three.",
            ),
            ConceptCard(
                Skills.MELODY_AND_CHORDS.id,
                what = "Melody plus chords is the tune in your right hand over chords in your left.",
                why = "It is the goal of the course: a real song that sounds like a full piece.",
                how = "Play the left chord on the first beat of each bar and keep the tune going on top.",
                whenMet = "Now, when the three chords are comfortable; the course's biggest songs use it.",
            ),
            ConceptCard(
                Skills.SHARPS_AND_FLATS.id,
                what = "A sharp is the black key just above a white key, and a flat is the black key just below it.",
                why =
                    "The black keys' second job: they fill in the steps between " +
                        "white keys and give songs other sounds.",
                how = "A sharp (♯) means play the black key to the right, and a flat (♭) the black key to the left.",
                whenMet = "Now, to finish the course and close the loop on the black keys; later songs use them.",
            ),
            ConceptCard(
                Skills.EIGHTH_NOTES.id,
                what = "Eighth notes are two even notes in one click, counted \"1 and\".",
                why = "Music moves faster than the beat; splitting the click in two keeps those notes even.",
                how = "Count \"1 & 2 & 3 & 4 &\" and play on every word.",
                whenMet = "Now, and in most songs from here on.",
            ),
            ConceptCard(
                Skills.EIGHTH_PAIRS.id,
                what = "Eighths are joined by a beam in pairs, one pair per click.",
                why = "The beam shows at a glance which notes share a click.",
                how = "Read a beamed pair as one click split in two, and quarters as one click each.",
                whenMet = "Now, mixing quarters and eighths in tunes.",
            ),
            ConceptCard(
                Skills.DOTTED_QUARTER.id,
                what = "A dot adds half a note's length, so a dotted quarter lasts one and a half clicks.",
                why = "It makes the long-short swing in many songs.",
                how = "Count \"1 (2) &\": hold through 2, play the eighth on \"and\".",
                whenMet = "Now; Jingle Bells and Ode to Joy use it.",
            ),
            ConceptCard(
                Skills.RHYTHM_SONG.id,
                what = "The Jingle Bells chorus with left-hand chords.",
                why = "It puts eighths and the dotted quarter together in music you know.",
                how = "Play the tune with the right hand while the left hand holds C, F and G chords.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.RH_G_POSITION.id,
                what = "Right-hand G position puts the thumb on the G above middle C, one finger per key up to D.",
                why = "A new home lets you play tunes that sit higher without moving your hand.",
                how = "Fingers 1 to 5 on G A B C D.",
                whenMet = "Now; many songs in G sit here.",
            ),
            ConceptCard(
                Skills.LH_G_POSITION.id,
                what = "Left-hand G position puts the little finger on the low G, one finger per key up to D.",
                why = "The left hand moves to G with the right, so both hands can play in G.",
                how = "Fingers 5 to 1 on G A B C D, low on the bass staff.",
                whenMet = "Now, for chords and bass notes in G.",
            ),
            ConceptCard(
                Skills.KEY_OF_G.id,
                what = "A key is the set of notes a song uses; the key of G uses F\u266F instead of F.",
                why = "A scale starting on G needs F\u266F to keep the same pattern of steps as C.",
                how = "The sharp on the F line at the start of each staff means play every F as F\u266F.",
                whenMet = "Now; songs in G show one sharp.",
            ),
            ConceptCard(
                Skills.G_AND_D7_CHORDS.id,
                what = "The two main chords in G are G (G B D) and D7, played as F\u266F C D by the left hand.",
                why = "D7 pulls back home to G, and this short form moves only two fingers.",
                how = "From G B D, the little finger slides down to F\u266F and finger 2 takes C.",
                whenMet = "Now; most songs in G use these two chords.",
            ),
            ConceptCard(
                Skills.MELODY_CHORDS_IN_G.id,
                what = "Go Tell Aunt Rhody with G and D7 chords.",
                why = "It puts the new key, both hand positions and the chords together.",
                how = "Right hand in G position, left hand changes chord on beat 1.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.LEGATO_TOUCH.id,
                what = "Legato means joined: each key goes down as the one before comes up.",
                why = "Joined notes sing like a voice instead of sounding one at a time.",
                how = "Keep each finger down until the next one presses, then lift it.",
                whenMet = "Now, for slow tunes and wherever there is no other mark.",
            ),
            ConceptCard(
                Skills.SUSTAIN_PEDAL.id,
                what = "The right-hand pedal under the piano keeps notes sounding after you lift your hands.",
                why = "It joins sounds your hands can't reach and makes the piano ring.",
                how = "Heel on the floor, press with the ball of the foot before you play; lift to stop the sound.",
                whenMet = "Now, wherever the music shows a pedal line under the staff.",
            ),
            ConceptCard(
                Skills.PEDAL_CHANGES.id,
                what = "Lift the pedal and press it again right after each new chord.",
                why = "Held through a chord change, the old chord blurs into the new one.",
                how = "Play the new chord, then lift and press the pedal quickly while your fingers hold the keys.",
                whenMet = "Now; the notch in the pedal line shows each change.",
            ),
            ConceptCard(
                Skills.PEDAL_SONG.id,
                what = "Amazing Grace in 3/4, with a pedal change every bar.",
                why = "It puts legato, the pedal and pedal changes together in a slow song.",
                how = "Change the pedal just after each left-hand chord; the right hand moves on long notes.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.LEGATO_SONG.id,
                what = "Evening song in 3/4: a slow legato melody over held chords.",
                why = "It joins the notes with the fingers alone, so a song sings without the pedal.",
                how = "Hold each left-hand chord for the whole bar; join every right-hand note to the next.",
                whenMet = "Now, to finish the unit on a piano without a sustain pedal.",
            ),
            ConceptCard(
                Skills.THUMB_UNDER.id,
                what = "After finger 3 plays, the thumb passes under the hand to the next key.",
                why = "Five fingers reach more than five keys, so tunes can climb past the hand position.",
                how = "Play C D E with 1 2 3, tuck the thumb under to F while finger 3 holds E; keep the wrist level.",
                whenMet = "Now, whenever a line runs past finger 5.",
            ),
            ConceptCard(
                Skills.C_MAJOR_SCALE.id,
                what = "The eight white keys from C to C, up and down.",
                why = "Most music is built from scales, so playing them smoothly makes tunes easy.",
                how = "Up 1 2 3, thumb under, 1 2 3 4 5; down 5 4 3 2 1, then finger 3 crosses over the thumb to E.",
                whenMet = "Now, slowly and evenly with the click.",
            ),
            ConceptCard(
                Skills.G_MAJOR_SCALE.id,
                what = "G to G with one sharp, F\u266F.",
                why = "It has the same steps as C, starting on G, which is why the key of G needs F\u266F.",
                how = "The same fingering as C: 1 2 3, thumb under, 1 2 3 4 5; finger 4 plays F\u266F.",
                whenMet = "Now, for songs in G.",
            ),
            ConceptCard(
                Skills.LH_C_SCALE.id,
                what = "The C major scale an octave below middle C with the left hand.",
                why = "Both hands need to run along the keys; the left hand crosses the other way.",
                how =
                    "Up 5 4 3 2 1, finger 3 crosses over the thumb to A, 2 1; down 1 2 3, thumb under to G, 2 3 4 5.",
                whenMet = "Now, slowly and evenly with the click.",
            ),
            ConceptCard(
                Skills.SCALE_SONG.id,
                what = "The opening of Joy to the World, which runs down the C major scale.",
                why = "It puts the scale and the finger crossing into music you know.",
                how =
                    "Start on C with finger 5 and cross 3 over the thumb after F; the left hand holds one chord a bar.",
                whenMet = "Now, to finish the unit and course 2.",
            ),
            ConceptCard(
                Skills.MIDDLE_C_POSITION.id,
                what = "Both thumbs share middle C: the left hand covers F to C, the right hand C to G.",
                why = "Tunes that cross middle C pass from one hand to the other without moving either.",
                how = "Left finger 5 on the F below middle C, both thumbs on middle C, right finger 5 on G.",
                whenMet = "Now, and in any tune that sits around middle C.",
            ),
            ConceptCard(
                Skills.HAND_SHIFT.id,
                what = "On a rest or a long note, the hand lifts and lands in a new five-finger position.",
                why = "Five fingers cover five keys; moving the hand reaches the rest of the keyboard.",
                how = "Look ahead to the new first note, lift during the rest, land with the finger that plays it.",
                whenMet = "Now, whenever a tune leaves its hand position.",
            ),
            ConceptCard(
                Skills.HIGH_LEDGER_NOTES.id,
                what = "Short ledger lines above the staff carry A, B and C above the top line.",
                why = "High tunes run past the staff, and ledger lines extend it one line at a time.",
                how = "Count up by step from the top line F: G above it, A on the first ledger line, then B and C.",
                whenMet = "Now, in high melodies.",
            ),
            ConceptCard(
                Skills.LOW_LEDGER_NOTES.id,
                what = "Ledger lines below the bass staff carry E, D and C below the bottom line.",
                why = "Bass lines dig below the staff, and ledger lines extend it downwards.",
                how =
                    "Count down by step from the bottom line G: F below it, E on the first ledger line, then D and C.",
                whenMet = "Now, in low left-hand parts.",
            ),
            ConceptCard(
                Skills.SHIFT_SONG.id,
                what = "Twinkle, Twinkle with left-hand chords: the tune climbs to A, one key past the C position.",
                why = "It puts moving the hand into a song everyone knows.",
                how = "Start with the thumb on C; stretch finger 5 to A, then settle back into C position on F.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.INVERSIONS.id,
                what = "The same three notes stacked three ways: C E G, E G C and G C E are all the C chord.",
                why = "Choosing the stack that is closest lets the hand change chords without jumping.",
                how = "Keep the shape of three keys apart; move the bottom note to the top to get the next stack.",
                whenMet = "Now, whenever chords change under a tune.",
            ),
            ConceptCard(
                Skills.BROKEN_CHORDS.id,
                what = "A chord played one note at a time: low, high, middle, high.",
                why = "A broken chord keeps the sound moving where a held chord would stand still.",
                how = "Keep the hand over the whole chord and let each finger drop in turn, evenly on the click.",
                whenMet = "Now, under slow tunes and in accompaniments.",
            ),
            ConceptCard(
                Skills.WALTZ_BASS.id,
                what = "In 3/4, the root alone on beat 1, then the rest of the chord on beats 2 and 3.",
                why = "It gives three-beat music its swing: a deep ONE and two light answers.",
                how = "Play the root a little louder with finger 5, then the two upper notes lightly together twice.",
                whenMet = "Now, in waltzes and other music in 3/4.",
            ),
            ConceptCard(
                Skills.WALTZ_SONG.id,
                what = "Daisy Bell in 3/4, with a waltz bass on G, C and D7.",
                why = "It puts the waltz bass under a tune you may know.",
                how = "Let the melody's long notes ring over the left hand's root and two light chords in each bar.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.PICKUP.id,
                what = "A tune can start before beat 1: the short bar at the start is the pickup.",
                why = "Many songs begin on an upbeat, like a breath before the first strong word.",
                how = "Count the missing beats in the count-in; play the pickup lightly and lean into beat 1.",
                whenMet = "Now, whenever the first bar is short.",
            ),
            ConceptCard(
                Skills.SIX_EIGHT.id,
                what = "6/8 has six eighths a bar, felt as two big beats of three.",
                why = "Music in 6/8 rocks or rolls in twos instead of marching in fours.",
                how = "Count \"1 2 3 4 5 6\" with weight on 1 and 4, and feel the two big beats.",
                whenMet = "Now, in lullabies, jigs and rocking songs.",
            ),
            ConceptCard(
                Skills.SIX_EIGHT_SWING.id,
                what = "In 6/8, a quarter then an eighth fills one big beat: long, short.",
                why = "This lilt is the sound of most 6/8 tunes.",
                how = "Say \"long-short, long-short\" on the two big beats; keep the eighth light.",
                whenMet = "Now, in any 6/8 tune.",
            ),
            ConceptCard(
                Skills.SIX_EIGHT_SONG.id,
                what = "Silent Night in 6/8, with a held chord a bar.",
                why = "It puts 6/8's long-short lilt into a slow song.",
                how = "Feel two slow beats a bar; the right hand shifts up for the high phrase and back down to close.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.CHORD_SYMBOLS.id,
                what = "A letter above the staff names the chord: G means the G chord, Am means A minor.",
                why = "Songbooks write only the tune and the chord names; the left hand fills in.",
                how = "Read the letter, find its root, and build the chord up in thirds from it.",
                whenMet = "Now, in lead sheets and songbooks.",
            ),
            ConceptCard(
                Skills.ALTERNATING_BASS.id,
                what = "The left hand plays the chord's root, then its fifth, and back again.",
                why = "It gives a song a walking, steady bass with only two notes.",
                how = "Finger 5 on the root, thumb on the fifth; rock between them on the beat.",
                whenMet = "Now, under lively tunes.",
            ),
            ConceptCard(
                Skills.KEY_OF_F.id,
                what = "The key of F has one flat: every B is B flat.",
                why = "F major needs B flat to keep the same pattern of steps as C.",
                how = "Check the key signature; play the black key left of every B.",
                whenMet = "Now, in any music in F.",
            ),
            ConceptCard(
                Skills.A_MINOR.id,
                what = "A minor uses C's white keys from A, and its E chord borrows a G sharp.",
                why = "Minor keys sound darker; the G sharp leads strongly back home to A.",
                how = "Build A C E for A minor; for E, play E G# B.",
                whenMet = "Now, in music in A minor.",
            ),
            ConceptCard(
                Skills.LEAD_SHEET_SONG.id,
                what = "Greensleeves from a lead sheet: the tune is written, the left hand follows the chord names.",
                why = "It puts reading chord symbols into a song from four hundred years ago.",
                how =
                    "Start on the pickup; under each chord letter play its notes: " +
                        "a held chord, root and fifth, or a waltz bass.",
                whenMet = "Now, to finish the unit and course 3.",
            ),
            ConceptCard(
                Skills.CONTRARY_MOTION.id,
                what = "Both hands play the C scale at once, moving away from each other and back.",
                why =
                    "Mirrored hands use the same fingers at the same time, the easiest way to start " +
                        "scales hands together.",
                how =
                    "Start an octave apart, thumbs on C; both thumbs pass under together, and both " +
                        "third fingers cross over together.",
                whenMet = "Now, before parallel motion.",
            ),
            ConceptCard(
                Skills.PARALLEL_MOTION.id,
                what = "Both hands play the C scale moving the same way, two octaves apart.",
                why =
                    "Most music moves the hands the same way; the thumbs no longer match, so each " +
                        "hand keeps its own fingering.",
                how =
                    "Go slowly; say the finger numbers of the right hand, and watch where the left " +
                        "hand's thumb passes.",
                whenMet = "Now, in scales and runs.",
            ),
            ConceptCard(
                Skills.G_SCALE_HANDS_TOGETHER.id,
                what = "The G scale with both hands, two octaves apart, F sharp in both.",
                why = "It moves hands-together scales into a key with a sharp.",
                how = "Find both F sharps before you start; the fingering is the same as C.",
                whenMet = "Now, in G-major pieces.",
            ),
            ConceptCard(
                Skills.BOTH_HANDS_SONG.id,
                what = "Joy to the World with the left hand doubling the falling scale.",
                why = "The tune's first line is a C scale, so both hands play it as a song.",
                how = "Play the first four bars hands separately, then together; then hold the chords.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.TWO_OCTAVE_SCALE.id,
                what = "The C scale up two octaves and back: the thumb passes under three times on the way up.",
                why = "Longer runs need the thumb to pass under more than once.",
                how =
                    "1 2 3, thumb under to F, 1 2 3 4, thumb under to C; repeat, 5 on the top C. " +
                        "Coming down, 3 and 4 cross over.",
                whenMet = "Now, in scales and runs.",
            ),
            ConceptCard(
                Skills.C_ARPEGGIO.id,
                what = "C, E, G, C over two octaves: the chord's notes one at a time, climbing.",
                why = "Arpeggios spread a chord across the keyboard, in accompaniments and pieces.",
                how = "Fingers 1-2-3, thumb under to the next C, 1-2-3, then 5 on the top C; come down the same way.",
                whenMet = "Now, before G and F.",
            ),
            ConceptCard(
                Skills.G_AND_F_ARPEGGIOS.id,
                what = "The same shape from G (G B D) and from F (F A C).",
                why = "One shape, moved, gives the three main chords of C.",
                how = "Keep the C arpeggio's fingering; only the starting key changes.",
                whenMet = "Now, with G and F chords.",
            ),
            ConceptCard(
                Skills.ARPEGGIO_PIECE.id,
                what = "Rising Chords: each bar a chord rolled up and back over a held bass.",
                why = "It turns the arpeggio into music.",
                how = "Let each bar ring smoothly; change the left hand exactly on beat 1.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.KEY_OF_D.id,
                what = "Two sharps in the key signature: every F and every C is played sharp.",
                why = "The key of D sits well for many folk songs and fiddle tunes.",
                how = "Before playing, find the F sharps and C sharps you will need.",
                whenMet = "Now, in D-major music.",
            ),
            ConceptCard(
                Skills.D_SCALE_AND_CHORDS.id,
                what = "The D scale, and its three main chords: D, G and A7.",
                why = "A key's scale and chords are the notes and harmony its songs use.",
                how = "Thumb on D, thumb under to G; the chords sit below middle C.",
                whenMet = "Now, in songs in D.",
            ),
            ConceptCard(
                Skills.KEY_OF_B_FLAT.id,
                what = "Two flats in the key signature: every B and every E is played flat.",
                why = "B-flat is a common key for songs and wind instruments.",
                how = "Find the B flats and E flats before you start.",
                whenMet = "Now, in B-flat music.",
            ),
            ConceptCard(
                Skills.B_FLAT_SCALE_AND_CHORDS.id,
                what = "The B-flat scale, and its chords: B-flat, E-flat and F.",
                why = "It puts the two flats under the fingers.",
                how = "Start with finger 2 on B flat; the thumb goes on C and on F.",
                whenMet = "Now, in songs in B-flat.",
            ),
            ConceptCard(
                Skills.D_SONG.id,
                what = "Oh! Susanna in D, over held D and A7 chords.",
                why = "A lively tune that puts the key of D to use.",
                how = "Count the pickup in; change to A7 exactly on beat 1.",
                whenMet = "Now, to finish the unit.",
            ),
            ConceptCard(
                Skills.NATURAL_MINOR.id,
                what = "E minor uses the notes of G major, starting and ending on E.",
                why = "Minor keys give music a darker, sadder colour.",
                how = "Play G major's notes from E to E; F sharp is the only black key.",
                whenMet = "Now, in minor-key music.",
            ),
            ConceptCard(
                Skills.HARMONIC_MINOR.id,
                what = "Raise the seventh note: D sharp in E minor.",
                why = "The raised seventh leans strongly back to the home note.",
                how = "Play E minor, but sharpen every D; listen to the pull up to E.",
                whenMet = "Now, in minor melodies and cadences.",
            ),
            ConceptCard(
                Skills.D_MINOR.id,
                what = "D minor: F major's notes from D, with C sharp raised.",
                why = "It brings minor to a key with a flat.",
                how = "One flat, B flat; raise C to C sharp near the end of phrases.",
                whenMet = "Now, in D-minor pieces.",
            ),
            ConceptCard(
                Skills.MINOR_SONG.id,
                what = "Lantern Song, an original melody in D minor over held chords.",
                why = "It puts the minor scale and its raised seventh into a song.",
                how = "Lean on the C sharp in bar 7 and let it rise to D.",
                whenMet = "Now, to finish the unit.",
            ),
        ) + UNIT_16_CARDS
}
