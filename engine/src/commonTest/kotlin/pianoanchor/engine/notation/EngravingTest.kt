package pianoanchor.engine.notation

import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PedalSpan
import pianoanchor.core.model.ScoreNote
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.FOUR_FOUR
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.content.THREE_FOUR
import pianoanchor.engine.content.exerciseRights
import pianoanchor.engine.sight.SightLevels
import pianoanchor.engine.sight.SightReadingGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val Q = TICKS_PER_QUARTER

class EngravingTest {
    private fun engrave(
        text: String,
        time: TimeSignature = FOUR_FOUR,
        key: KeySignature = KeySignature.C,
    ) = Engraving.engrave(passage(NoteText.parse(text, time), time, key))

    private fun passage(
        steps: List<Step>,
        time: TimeSignature = FOUR_FOUR,
        key: KeySignature = KeySignature.C,
    ) = Passage("p", "P", steps, time, 80, exerciseRights("test"), keySignature = key)

    private fun accidentals(engraved: Engraved) = engraved.chords.map { it.notes.single().accidental }

    @Test
    fun thePickupBarIsShortAndFullBarNumbersStartAtOne() {
        val parsed = NoteText.parseWithPickup("G4q | C5w", FOUR_FOUR)
        val engraved = Engraving.engrave(passage(parsed.steps).copy(pickupTicks = parsed.pickupTicks))

        assertEquals(listOf(EngravedBar(0, 3 * Q, Q), EngravedBar(1, 4 * Q, 4 * Q)), engraved.bars)
        assertTrue(engraved.rests.isEmpty())
        assertEquals(listOf(EngravedBar(1, 0, 4 * Q)), engrave("C4w").bars)
    }

    @Test
    fun aWrittenRestAndPedalKeepTheirPositionInThePickup() {
        val parsed = NoteText.parseWithPickup("re G4e | C5w", FOUR_FOUR)
        val piece =
            passage(parsed.steps).copy(
                pickupTicks = parsed.pickupTicks,
                pedal = listOf(PedalSpan(3 * Q, 4 * Q), PedalSpan(4 * Q, 8 * Q)),
            )

        val engraved = Engraving.engrave(piece)

        assertEquals(3 * Q, engraved.rests.single().onsetTicks)
        assertEquals(NoteValue.EIGHTH, engraved.rests.single().value)
        assertEquals(listOf(EngravedPedalLine(3 * Q, 8 * Q, listOf(4 * Q))), engraved.pedal)
        assertTrue(engraved.pedalEachBar)
    }

    @Test
    fun quartersHaveUpStemsAndNoFlagsOrRests() {
        val engraved = engrave("C4q D4q E4q F4q")

        assertEquals(4, engraved.chords.size)
        assertTrue(engraved.chords.all { it.value == NoteValue.QUARTER && it.stem == StemDirection.UP })
        assertTrue(engraved.chords.none { it.flags > 0 || it.beamGroup != null })
        assertTrue(engraved.rests.isEmpty())
        assertEquals(KeySignature.C, engraved.key)
    }

    @Test
    fun twoEighthsInOneBeatShareABeam() {
        val chords = engrave("C4e D4e E4q F4h").chords

        assertEquals(chords[0].beamGroup, chords[1].beamGroup)
        assertNotEquals(null, chords[0].beamGroup)
        assertTrue(chords.none { it.flags > 0 })
        assertEquals(NoteValue.QUARTER, chords[2].value)
        assertEquals(NoteValue.HALF, chords[3].value)
        assertNull(chords[2].beamGroup)
    }

    @Test
    fun eighthsSplitAcrossBeatsAreFlaggedNotBeamed() {
        val chords = engrave("C4q D4e E4q F4q G4e").chords

        assertTrue(chords[1].flags > 0 && chords[4].flags > 0)
        assertTrue(chords.all { it.beamGroup == null })
    }

    @Test
    fun threeEighthsInABeatCannotExistSoRunsRestartAtTheNextBeat() {
        val chords = engrave("C4e D4e E4e F4e G4h").chords

        assertEquals(chords[0].beamGroup, chords[1].beamGroup)
        assertEquals(chords[2].beamGroup, chords[3].beamGroup)
        assertNotEquals(chords[0].beamGroup, chords[2].beamGroup)
    }

    @Test
    fun anEighthAfterARestIsNotBeamedToThePreviousOne() {
        val chords = engrave("C4e re D4e re E4h").chords

        assertTrue(chords.take(2).all { it.flags > 0 })
    }

    @Test
    fun beatsRestartInEachBar() {
        val chords = engrave("C4h D4q E4e F4e | G4w").chords

        assertEquals(chords[2].beamGroup, chords[3].beamGroup)
        assertNotEquals(null, chords[2].beamGroup)
    }

    @Test
    fun dottedValuesAreNamedExactly() {
        val chords = engrave("E4q. D4e D4h").chords

        assertEquals(NoteValue.DOTTED_QUARTER, chords[0].value)
        assertTrue(chords[0].value.dotted)
        assertEquals(NoteValue.EIGHTH, chords[1].value)
        assertTrue(chords[1].flags > 0)
        assertEquals(NoteValue.HALF, chords[2].value)
        assertEquals(NoteValue.DOTTED_HALF, engrave("E4h. rq").chords.single().value)
    }

    @Test
    fun aWholeNoteHasNoStem() {
        assertEquals(StemDirection.NONE, engrave("C4w").chords.single().stem)
    }

    @Test
    fun aRestInTheMiddleIsDrawn() {
        val rests = engrave("C4q rq E4h").rests

        assertEquals(listOf(EngravedRest(Staff.TREBLE, Q, NoteValue.QUARTER)), rests)
    }

    @Test
    fun anEmptyBarIsAWholeRest() {
        assertEquals(listOf(EngravedRest(Staff.TREBLE, 0, NoteValue.WHOLE)), engrave("rw | C4w").rests)
    }

    @Test
    fun anEmptyBarIsAWholeRestInAnyMetre() {
        val rests = engrave("rq rq rq | C4h.", THREE_FOUR).rests

        assertEquals(listOf(EngravedRest(Staff.TREBLE, 0, NoteValue.WHOLE)), rests)
    }

    @Test
    fun aGapIsFilledWithAlignedRestsNotDottedOnes() {
        val rests = engrave("C4q rh.").rests

        assertEquals(
            listOf(
                EngravedRest(Staff.TREBLE, Q, NoteValue.QUARTER),
                EngravedRest(Staff.TREBLE, 2 * Q, NoteValue.HALF),
            ),
            rests,
        )
    }

    @Test
    fun aGapIsCutAtTheBarLine() {
        val rests = engrave("C4h. rq | rh C4h").rests

        assertEquals(
            listOf(
                EngravedRest(Staff.TREBLE, 3 * Q, NoteValue.QUARTER),
                EngravedRest(Staff.TREBLE, 4 * Q, NoteValue.HALF),
            ),
            rests,
        )
    }

    @Test
    fun anEighthGapGetsAnEighthRest() {
        val rests = engrave("C4e re D4q E4h").rests

        assertEquals(listOf(EngravedRest(Staff.TREBLE, Q / 2, NoteValue.EIGHTH)), rests)
    }

    @Test
    fun aGapShorterThanASixteenthGetsNoRest() {
        val thirtySecond = Q / 8
        val steps =
            listOf(
                Step(0, setOf(ScoreNote(MidiNote(60), thirtySecond))),
                Step(2 * thirtySecond, setOf(ScoreNote(MidiNote(62), 4 * Q - 2 * thirtySecond))),
            )

        val engraved = Engraving.engrave(passage(steps))

        assertTrue(engraved.rests.isEmpty())
        assertEquals(NoteValue.SIXTEENTH, engraved.chords[0].value)
    }

    @Test
    fun aNoteLengthWithoutAValueUsesTheLongestThatFits() {
        val steps = listOf(Step(0, setOf(ScoreNote(MidiNote(60), 2 * Q + 100))))

        assertEquals(
            NoteValue.HALF,
            Engraving
                .engrave(passage(steps))
                .chords
                .single()
                .value,
        )
        assertEquals(NoteValue.SIXTEENTH, NoteValue.fitting(1))
        assertNull(NoteValue.exact(2 * Q + 100))
        assertEquals(NoteValue.QUARTER, NoteValue.exact(Q))
    }

    @Test
    fun aNoteOverlappingTheNextOnsetLeavesNoRest() {
        val steps =
            listOf(
                Step(0, setOf(ScoreNote(MidiNote(60), 4 * Q))),
                Step(2 * Q, setOf(ScoreNote(MidiNote(62), 2 * Q))),
            )

        assertTrue(Engraving.engrave(passage(steps)).rests.isEmpty())
    }

    @Test
    fun aNoteHighOnTheStaffGetsADownStem() {
        assertEquals(StemDirection.DOWN, engrave("B4q rq rh").chords.single().stem)
    }

    @Test
    fun aNoteLowOnTheStaffGetsAnUpStem() {
        assertEquals(StemDirection.UP, engrave("A4q rq rh").chords.single().stem)
    }

    @Test
    fun aChordIsOneChordWithOneStemFromItsFarthestNote() {
        val chords = engrave("[C4 E4 G4]q rq rh").chords

        assertEquals(1, chords.size)
        assertEquals(listOf(60, 64, 67), chords.single().notes.map { it.pitch.number })
        assertEquals(StemDirection.UP, chords.single().stem)
    }

    @Test
    fun aChordWithEqualDistancesAboveAndBelowGetsADownStem() {
        assertEquals(StemDirection.DOWN, engrave("[A4 C5]q rq rh").chords.single().stem)
    }

    @Test
    fun aBeamGroupTakesItsStemDirectionFromItsFarthestNote() {
        val chords = engrave("G4e B5e rq rh").chords

        assertTrue(chords.all { it.stem == StemDirection.DOWN })
        assertEquals(chords[0].beamGroup, chords[1].beamGroup)
    }

    @Test
    fun aKeyOfGNeedsNoSignOnFSharpAndAnaturalOnF() {
        val engraved = engrave("F#4q F4q F4q rq | F4q rq rh", key = KeySignature.G)

        assertEquals(listOf(null, Accidental.NATURAL, null, Accidental.NATURAL), accidentals(engraved))
    }

    @Test
    fun aSharpOutsideTheKeyNeedsASignOnceAndAnotherOctaveNeedsItsOwn() {
        val engraved = engrave("F#4q F#4q F#5q F4q")

        assertEquals(listOf(Accidental.SHARP, null, Accidental.SHARP, Accidental.NATURAL), accidentals(engraved))
    }

    @Test
    fun aFlatKeyLowersItsLettersSoANaturalNeedsASign() {
        val engraved = engrave("B3q B3q A3q A#3q", key = KeySignature(-1))

        assertEquals(listOf(Accidental.NATURAL, null, null, Accidental.FLAT), accidentals(engraved))
    }

    @Test
    fun aGrandStaffPassageWithAnEmptyBassHasNoBassRests() {
        val engraved = engrave("C4q rq E4h | rw")

        assertTrue(engraved.chords.all { it.staff == Staff.TREBLE })
        assertTrue(engraved.rests.none { it.staff == Staff.BASS })
    }

    @Test
    fun aStepOnBothStavesYieldsOneChordPerStaff() {
        val engraved = engrave("[C3 E4]w")

        assertEquals(listOf(Staff.TREBLE, Staff.BASS), engraved.chords.map { it.staff })
        assertEquals(listOf(64), engraved.chords[0].notes.map { it.pitch.number })
        assertEquals(listOf(48), engraved.chords[1].notes.map { it.pitch.number })
        assertTrue(engraved.rests.isEmpty())
    }

    @Test
    fun bassNotesUseTheBassMiddleLine() {
        val chords = engrave("[F3 C4]q rq rh").chords

        assertEquals(StemDirection.DOWN, chords.single { it.staff == Staff.BASS }.stem)
        assertEquals(StemDirection.UP, chords.single { it.staff == Staff.TREBLE }.stem)
    }

    @Test
    fun theHandsTakeTurnsWithRestsInTheOtherStaff() {
        val engraved = engrave("C4h rh | rh C3h")

        assertEquals(
            listOf(
                EngravedRest(Staff.BASS, 0, NoteValue.WHOLE),
                EngravedRest(Staff.TREBLE, 2 * Q, NoteValue.HALF),
                EngravedRest(Staff.TREBLE, 4 * Q, NoteValue.WHOLE),
                EngravedRest(Staff.BASS, 4 * Q, NoteValue.HALF),
            ),
            engraved.rests,
        )
    }

    @Test
    fun chordsFromBothStavesShareBeamNumbersWithoutClashing() {
        val engraved = engrave("[C3 C4]e [D3 D4]e rq rh")

        assertEquals(
            2,
            engraved.chords
                .mapNotNull { it.beamGroup }
                .toSet()
                .size,
        )
    }

    @Test
    fun everyBuiltInPassageAndOneExercisePerSightLevelEngravesWithExactNoteValues() {
        val sight = SightLevels.all.map { SightReadingGenerator.passage(it.number, seed = 1) }

        (Curriculum.passages + sight).forEach { passage ->
            val lengths = passage.steps.flatMap { step -> step.notes.map { it.lengthTicks } }
            val inexact = lengths.filter { NoteValue.exact(it) == null }
            assertTrue(inexact.isEmpty(), "${passage.id} has lengths without a note value: $inexact")
            assertTrue(Engraving.engrave(passage).chords.isNotEmpty(), passage.id)
        }
    }

    private val bar = 4 * Q

    private fun pedalled(
        text: String,
        spans: List<PedalSpan>,
    ) = Engraving.engrave(passage(NoteText.parse(text, FOUR_FOUR)).copy(pedal = spans))

    @Test
    fun aPassageWithoutPedalMarksHasNoPedalLines() {
        val engraved = engrave("C4w")
        assertTrue(engraved.pedal.isEmpty())
        assertFalse(engraved.pedalEachBar)
    }

    @Test
    fun twoAdjacentBarSpansAreOneLineWithOneNotch() {
        val engraved = pedalled("C3w | D3w", listOf(PedalSpan(0, bar), PedalSpan(bar, 2 * bar)))
        assertEquals(listOf(EngravedPedalLine(0, 2 * bar, listOf(bar))), engraved.pedal)
        assertTrue(engraved.pedalEachBar)
        assertEquals(Staff.BASS, engraved.pedalStaff)
    }

    @Test
    fun spansWithAGapAreSeparateLinesAndNotEachBar() {
        val engraved = pedalled("C4w | D4w | E4w", listOf(PedalSpan(0, bar), PedalSpan(2 * bar, 3 * bar)))
        assertEquals(
            listOf(EngravedPedalLine(0, bar, emptyList()), EngravedPedalLine(2 * bar, 3 * bar, emptyList())),
            engraved.pedal,
        )
        assertFalse(engraved.pedalEachBar)
        assertEquals(Staff.TREBLE, engraved.pedalStaff)
    }

    private val sixEight = TimeSignature(6, 8)
    private val f = KeySignature.F

    @Test
    fun flatKeySpellsBlackKeysAsFlatsOfTheLetterAbove() {
        val engraved = engrave("A4q Bb4q B4q Eb4q", key = f)
        val d =
            engrave("C#4q rq rh", key = f)
                .chords
                .single()
                .notes
                .single()

        assertEquals(listOf(null, null, Accidental.NATURAL, Accidental.FLAT), accidentals(engraved))
        assertEquals(Accidental.FLAT, d.accidental)
        assertEquals(KeySignature(-1), f)
    }

    @Test
    fun flatKeyStemsFollowTheFlatSpelling() {
        // B-flat4 sits on the middle line (stem down); sharp spelling (A#4) sits below it (stem up).
        assertEquals(StemDirection.DOWN, engrave("Bb4q rq rh", key = f).chords.single().stem)
        assertEquals(StemDirection.UP, engrave("A#4q rq rh").chords.single().stem)
    }

    @Test
    fun sharpKeysAndCStaySharp() {
        assertEquals(
            Accidental.SHARP,
            engrave("C#4q rq rh")
                .chords
                .single()
                .notes
                .single()
                .accidental,
        )
        assertNull(
            engrave("F#4q rq rh", key = KeySignature.G)
                .chords
                .single()
                .notes
                .single()
                .accidental,
        )
    }

    @Test
    fun aFlatSignHoldsWithinTheBarAndResetsInTheNext() {
        val chords = engrave("Eb4q Eb4q E4q Eb4q | Eb4w", key = f).chords

        assertEquals(
            listOf(Accidental.FLAT, null, Accidental.NATURAL, Accidental.FLAT, Accidental.FLAT),
            chords.map { it.notes.single().accidental },
        )
    }

    @Test
    fun sixEightBeamsEighthsInThrees() {
        val chords = engrave("C4e D4e E4e F4e G4e A4e | C4q. C4q.", sixEight).chords

        assertEquals(
            1,
            chords
                .take(3)
                .map { it.beamGroup }
                .distinct()
                .size,
        )
        assertEquals(
            1,
            chords
                .subList(3, 6)
                .map { it.beamGroup }
                .distinct()
                .size,
        )
        assertNotEquals(chords[0].beamGroup, chords[3].beamGroup)
        assertNotEquals(null, chords[0].beamGroup)
        assertTrue(chords.none { it.flags > 0 })
    }

    @Test
    fun sixEightEighthQuarterEighthFormNoBeams() {
        val chords = engrave("C4e D4q E4e rq", sixEight).chords

        assertTrue(chords.take(3).all { it.beamGroup == null })
        assertTrue(chords[0].flags > 0 && chords[2].flags > 0)
    }

    @Test
    fun sixEightRestsFollowTheDottedQuarterBeat() {
        assertEquals(
            listOf(EngravedRest(Staff.TREBLE, 0, NoteValue.DOTTED_QUARTER)),
            engrave("rq. C4e C4e C4e", sixEight).rests,
        )
        assertEquals(
            listOf(EngravedRest(Staff.TREBLE, 3 * Q / 2, NoteValue.DOTTED_QUARTER)),
            engrave("C4q. rq.", sixEight).rests,
        )
        assertEquals(
            listOf(EngravedRest(Staff.TREBLE, 0, NoteValue.WHOLE)),
            engrave("rq. rq. | C4q. C4q.", sixEight).rests,
        )
    }

    @Test
    fun sixEightRestsNeverCrossABeat() {
        // After an eighth a quarter cannot start mid-beat (not a multiple of its length): two eighths, then a dotted.
        assertEquals(
            listOf(
                EngravedRest(Staff.TREBLE, Q / 2, NoteValue.EIGHTH),
                EngravedRest(Staff.TREBLE, Q, NoteValue.EIGHTH),
                EngravedRest(Staff.TREBLE, 3 * Q / 2, NoteValue.DOTTED_QUARTER),
            ),
            engrave("C4e re re rq.", sixEight).rests,
        )
        assertEquals(
            listOf(EngravedRest(Staff.TREBLE, 0, NoteValue.QUARTER)),
            engrave("rq C4e C4e C4q", sixEight).rests,
        )
    }

    @Test
    fun threeEightBeamsNeverSpanTheBarLine() {
        val chords = engrave("C4e D4e E4e | F4e G4e A4e", TimeSignature(3, 8)).chords

        assertEquals(chords[0].beamGroup, chords[2].beamGroup)
        assertEquals(chords[3].beamGroup, chords[5].beamGroup)
        assertNotEquals(chords[0].beamGroup, chords[3].beamGroup)
    }

    private fun engravePitches(
        pitches: List<Int>,
        key: KeySignature,
    ) = Engraving.engrave(
        passage(pitches.mapIndexed { i, p -> Step(i * Q, setOf(ScoreNote(MidiNote(p), Q))) }, FOUR_FOUR, key),
    )

    private fun spellAt(
        pitch: Int,
        key: KeySignature,
    ) = Engraving.spelledStep(MidiNote(pitch), key) % 7 to accidentals(engravePitches(listOf(pitch), key)).single()

    @Test
    fun dMinorSpellsTheLeadingToneAsCSharp() {
        assertEquals(0 to Accidental.SHARP, spellAt(61, KeySignature(-1, KeyMode.MINOR)))
    }

    @Test
    fun dMinorSpellsTheRaisedSixthAsBNatural() {
        assertEquals(6 to Accidental.NATURAL, spellAt(71, KeySignature(-1, KeyMode.MINOR)))
    }

    @Test
    fun dMinorSpellsOtherBlackKeysBySignature() {
        assertEquals(2 to Accidental.FLAT, spellAt(63, KeySignature(-1, KeyMode.MINOR)))
    }

    @Test
    fun fMajorStillSpells61AsDFlat() {
        assertEquals(1 to Accidental.FLAT, spellAt(61, KeySignature(-1)))
    }

    @Test
    fun aMinorSpellsGSharp() {
        assertEquals(4 to Accidental.SHARP, spellAt(68, KeySignature(0, KeyMode.MINOR)))
    }

    @Test
    fun gMinorSpellsFSharpAndENatural() {
        val g = KeySignature(-2, KeyMode.MINOR)
        assertEquals(3 to Accidental.SHARP, spellAt(66, g))
        assertEquals(2 to Accidental.NATURAL, spellAt(64, g))
    }

    @Test
    fun gSharpMinorRaisedSeventhFallsBackToTheSignatureRule() {
        assertEquals(4 to Accidental.NATURAL, spellAt(67, KeySignature(5, KeyMode.MINOR)))
    }

    @Test
    fun dSharpMinorSpellsTheRaisedSixthAsBSharpOnTheOctaveBelow() {
        val key = KeySignature(6, KeyMode.MINOR)
        assertEquals(6 to Accidental.SHARP, spellAt(72, key))
        assertEquals(Engraving.spelledStep(MidiNote(71), key) + 7, Engraving.spelledStep(MidiNote(83), key))
        assertEquals(5 * 7 + 6, Engraving.spelledStep(MidiNote(72), key))
    }

    @Test
    fun keyModeDefaultsToMajor() {
        assertEquals(KeyMode.MAJOR, KeySignature(-1).mode)
        assertNotEquals(KeySignature(-1), KeySignature(-1, KeyMode.MINOR))
    }

    @Test
    fun dMinorBarMemory() {
        val key = KeySignature(-1, KeyMode.MINOR)
        assertEquals(listOf(Accidental.SHARP, Accidental.NATURAL), accidentals(engravePitches(listOf(61, 60), key)))
    }

    @Test
    fun theSpelledStepFollowsTheKey() {
        assertEquals(Engraving.spelledStep(MidiNote(62), f), Engraving.spelledStep(MidiNote(61), f))
        assertEquals(Engraving.spelledStep(MidiNote(60), f), Engraving.spelledStep(MidiNote(61), KeySignature.C))
    }

    @Test
    fun nineEightAndTwelveEightAreCompoundButThreeEightIsNot() {
        val nine = engrave("C4e C4e C4e C4e C4e C4e C4e C4e C4e", TimeSignature(9, 8)).chords
        assertEquals(3, nine.map { it.beamGroup }.distinct().size)
        val twelve = engrave("rq. rq. rq. C4q.", TimeSignature(12, 8)).rests
        assertEquals(3, twelve.size)
        val threeEight = engrave("C4e C4e C4e", TimeSignature(3, 8)).chords
        assertEquals(1, threeEight.map { it.beamGroup }.distinct().size)
        assertNotEquals(null, threeEight[0].beamGroup)
    }

    @Test
    fun aStaccatoQuarterEngravesWithTheMark() {
        val engraved = engrave("C4q' D4q E4q' F4q")
        assertEquals(listOf(true, false, true, false), engraved.chords.map { it.staccato })
    }

    @Test
    fun aChordIsStaccatoOnlyWhenAllItsNotesAre() {
        val steps = listOf(Step(0, setOf(ScoreNote(MidiNote(60), 4 * Q, true), ScoreNote(MidiNote(64), 4 * Q))))
        assertFalse(
            Engraving
                .engrave(passage(steps))
                .chords
                .single()
                .staccato,
        )
    }

    @Test
    fun aSlurredPassageEngravesOneTrebleSlur() {
        val notes = NoteText.parseWithPickup("(C4q D4q E4q) F4q", FOUR_FOUR)
        val engraved = Engraving.engrave(passage(notes.steps).copy(slurs = notes.slurs))
        assertEquals(listOf(EngravedSlur(0, 2 * Q, Staff.TREBLE)), engraved.slurs)
        assertTrue(engrave("C4w").slurs.isEmpty())
    }

    private val twoFour = TimeSignature(2, 4)
    private val threeEight = TimeSignature(3, 8)

    @Test
    fun fourSixteenthsInABeatAreOneGroupWithTwoBeamsEach() {
        val chords = engrave("C4s D4s E4s F4s rq", twoFour).chords

        assertEquals(1, chords.mapNotNull { it.beamGroup }.distinct().size)
        assertTrue(chords.take(4).all { it.beams == 2 && it.flags == 0 })
        assertTrue(chords.take(4).none { it.stubLeft })
    }

    @Test
    fun anEighthBeforeSixteenthsHasOneBeamAndTheSixteenthsTwo() {
        val chords = engrave("C4e D4s E4s rq", twoFour).chords

        assertEquals(listOf(1, 2, 2), chords.map { it.beams })
        assertEquals(1, chords.mapNotNull { it.beamGroup }.distinct().size)
    }

    @Test
    fun aSixteenthBetweenEighthsGetsAStubTowardsItsNeighbourInTheBeat() {
        val chords = engrave("C4s D4e E4s F4q", twoFour).chords

        assertEquals(listOf(2, 1, 2), chords.take(3).map { it.beams })
        assertTrue(chords[2].stubLeft)
        assertFalse(chords[0].stubLeft)
    }

    @Test
    fun aSixteenthStubFacesRightAtTheStartOfABeat() {
        val chords = engrave("C4q D4s E4e F4s", twoFour).chords

        assertFalse(chords[1].stubLeft)
        assertEquals(listOf(2, 1, 2), chords.drop(1).map { it.beams })
        assertTrue(chords[3].stubLeft)
    }

    @Test
    fun aLoneSixteenthHasTwoFlagsAndASixteenthRestIsEngraved() {
        val chords = engrave("C4s rs re rq", twoFour).chords
        assertEquals(2, chords.single().flags)
        assertEquals(0, chords.single().beams)

        val rests = engrave("rs C4s re rq", twoFour).rests
        assertEquals(NoteValue.SIXTEENTH, rests.first().value)
    }

    @Test
    fun aThreeEightBarBeamsAllSixSixteenthsAsOneGroup() {
        val chords = engrave("E5s D#5s E5s B4s D5s C5s", threeEight).chords

        assertEquals(6, chords.size)
        assertEquals(1, chords.mapNotNull { it.beamGroup }.distinct().size)
        assertTrue(chords.all { it.beams == 2 })
    }

    @Test
    fun sixteenthsDoNotBeamAcrossABeatOfAQuarterMetre() {
        val chords = engrave("C4s D4s E4s F4s G4s A4s B4s C5s rh", FOUR_FOUR).chords

        assertEquals(2, chords.mapNotNull { it.beamGroup }.distinct().size)
    }

    @Test
    fun theLastSixteenthOfAWholeBarBeamFacesItsStubLeft() {
        val chords = engrave("C4e C4e D4s rs", threeEight).chords

        assertEquals(1, chords.mapNotNull { it.beamGroup }.distinct().size)
        assertTrue(chords[2].stubLeft)
    }

    @Test
    fun sevenEighthsBeamByBeatNotAsOneBar() {
        val chords = engrave("C4e C4e C4e C4e C4e C4e C4e", TimeSignature(7, 8)).chords

        assertTrue(chords.mapNotNull { it.beamGroup }.distinct().size > 1)
    }

    @Test
    fun aSixteenthGapGetsASixteenthRest() {
        val steps =
            listOf(
                Step(0, setOf(ScoreNote(MidiNote(60), Q / 4))),
                Step(Q / 2, setOf(ScoreNote(MidiNote(62), 4 * Q - Q / 2))),
            )

        assertEquals(
            listOf(EngravedRest(Staff.TREBLE, Q / 4, NoteValue.SIXTEENTH)),
            Engraving.engrave(passage(steps)).rests,
        )
    }
}
