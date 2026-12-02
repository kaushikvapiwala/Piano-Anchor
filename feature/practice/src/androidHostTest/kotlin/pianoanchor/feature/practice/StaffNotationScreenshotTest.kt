package pianoanchor.feature.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pianoanchor.core.model.ChordMark
import pianoanchor.core.model.ChordQuality
import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.Passage
import pianoanchor.core.model.PedalSpan
import pianoanchor.core.model.Step
import pianoanchor.core.model.TICKS_PER_QUARTER
import pianoanchor.core.model.TimeSignature
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.NoteText
import pianoanchor.engine.notation.Engraving
import pianoanchor.testing.TEST_RIGHTS
import pianoanchor.ui.shell.PianoAnchorTheme

private const val FONT_SCALE_LARGE = 2f
private const val BAR_TICKS = 4 * TICKS_PER_QUARTER

/**
 * Golden screenshots of the staff's notation (stems, flags, beams, dots, rests, key signature, accidentals), in light
 * and dark and at font scale 2.0 (the staff stays the same size). `./gradlew
 * :feature:practice:recordRoborazziAndroidHostTest` rewrites them under `feature/practice/screenshots/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SDK], qualifiers = "w915dp-h412dp-land-xxhdpi")
class StaffNotationScreenshotTest {
    private val odeWithChords = Curriculum.passage("builtin:ode-to-joy-held-bass")!!
    private val auntRhody = Curriculum.passage("builtin:go-tell-aunt-rhody")!!
    private val amazingGrace = Curriculum.passage("builtin:amazing-grace")!!
    private val pickup =
        Passage(
            id = "test:pickup",
            title = "Quarter-note pickup",
            steps = NoteText.parseWithPickup("G4q | C5h E5h | C5w", TimeSignature(4, 4)).steps,
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
            pickupTicks = TICKS_PER_QUARTER,
        )
    private val joyToTheWorld = Curriculum.passage("builtin:joy-to-the-world")!!
    private val turnTaking = Curriculum.passages.first { it.title == "Turn-taking" }
    private val gMajor =
        Passage(
            id = "test:g-major",
            title = "G major",
            steps =
                NoteText.parse(
                    "G4q F#4q G4q A4q | B4q F4q G4e A4e B4q | C5q B4q A4q G4q | G4w",
                    TimeSignature(4, 4),
                ),
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
            keySignature = KeySignature.G,
        )

    /** F major with a B-flat (no sign), a B natural and an E-flat, over a left-hand line with the same signs. */
    private val fMajor =
        Passage(
            id = "test:f-major",
            title = "F major",
            steps =
                (
                    NoteText.parse("F4q A4q Bb4q B4q | Bb4q A4q Eb4q F4q", TimeSignature(4, 4)) +
                        NoteText.parse("F3h Bb2h | Bb2q B2q Eb3h", TimeSignature(4, 4))
                ).groupBy { it.onsetTicks }
                    .toSortedMap()
                    .map { (onset, same) -> Step(onset, same.flatMapTo(LinkedHashSet()) { it.notes }) },
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
            keySignature = KeySignature.F,
        )

    /** Two bars of 6/8: two beamed threes, then a dotted-quarter rest and a beamed three. */
    private val sixEight =
        Passage(
            id = "test:six-eight",
            title = "Six eight",
            steps = NoteText.parse("C4e D4e E4e G4e F4e E4e | rq. G4e F4e E4e", TimeSignature(6, 8)),
            timeSignature = TimeSignature(6, 8),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
        )

    private fun oneBar(
        id: String,
        text: String,
    ) = Passage(
        id = "test:$id",
        title = "Sixteenths",
        steps = NoteText.parse(text, TimeSignature(4, 4)),
        timeSignature = TimeSignature(4, 4),
        tempoBpm = 80,
        rights = TEST_RIGHTS,
    )

    /** A bar of beamed sixteenths, a bar mixing eighths and sixteenths (with stubs), a lone sixteenth and a rest. */
    private val beamedSixteenths = oneBar("sixteenths", "C4s D4s E4s F4s G4s A4s B4s C5s rh")
    private val mixedSixteenths = oneBar("sixteenths-mixed", "C4e D4s E4s F4s G4e A4s B4h")
    private val loneSixteenth = oneBar("sixteenth-lone", "E4s rs re rq D4q rq")
    private val dottedEighths =
        Passage(
            id = "test:dotted-eighths",
            title = "Dotted eighths",
            steps = NoteText.parse("C4e. D4s E4e. F4s | G4h", TimeSignature(2, 4)),
            timeSignature = TimeSignature(2, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
        )

    /** Four bars over left-hand triads with the pedal changed in every bar. */
    private val pedalChanges =
        Passage(
            id = "test:pedal-changes",
            title = "Pedal changes",
            steps =
                (
                    NoteText.parse("C4q E4q G4q E4q | F4q A4q C5q A4q | G4q B4q D5q B4q | C5w", TimeSignature(4, 4)) +
                        NoteText.parse(
                            "[C3 E3 G3]w | [F2 A2 C3]w | [G2 B2 D3]w | [C3 E3 G3]w",
                            TimeSignature(4, 4),
                        )
                ).groupBy { it.onsetTicks }
                    .toSortedMap()
                    .map { (onset, same) -> Step(onset, same.flatMapTo(LinkedHashSet()) { it.notes }) },
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
            pedal = (0 until 4).map { PedalSpan(it * BAR_TICKS, (it + 1) * BAR_TICKS) },
        )

    /** A four-bar lead sheet in A minor: a melody over the chord symbols Am, F, G and E. */
    private val leadSheet =
        Passage(
            id = "test:lead-sheet",
            title = "Lead sheet",
            steps = NoteText.parse("A4q C5q E5q C5q | A4h C5h | B4q D5q G5q D5q | E5w", TimeSignature(4, 4)),
            timeSignature = TimeSignature(4, 4),
            tempoBpm = 80,
            rights = TEST_RIGHTS,
            keySignature = KeySignature(0, KeyMode.MINOR),
            chords =
                listOf(
                    ChordMark(0, 9, ChordQuality.MINOR),
                    ChordMark(BAR_TICKS, 5, ChordQuality.MAJOR),
                    ChordMark(2 * BAR_TICKS, 7, ChordQuality.MAJOR),
                    ChordMark(3 * BAR_TICKS, 4, ChordQuality.MAJOR),
                ),
            freeLeftHand = true,
        )

    /** A bar of slurred eighths (stems down, arc above), then two staccato quarters and a slurred pair stems up. */
    private val articulations =
        NoteText
            .parseWithPickup(
                "(B4e C5e D5e E5e) D5q' D5q' | (C4q D4q) E4h",
                TimeSignature(4, 4),
            ).let { parsed ->
                Passage(
                    id = "test:articulations",
                    title = "Articulations",
                    steps = parsed.steps,
                    timeSignature = TimeSignature(4, 4),
                    tempoBpm = 80,
                    rights = TEST_RIGHTS,
                    slurs = parsed.slurs,
                )
            }

    private fun capture(
        name: String,
        passage: Passage,
        fontScale: Float = 1f,
    ) {
        val state = PracticeState.start(passage)
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/StaffNotation_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                        PracticeScreen(state, {}, {}, {}, {}, {})
                    }
                }
            }
        }
    }

    private fun captureScore(
        name: String,
        passage: Passage,
    ) {
        val steps = passage.steps.map { StepView(it.pitches, StepStatus.UPCOMING) }
        val height = staffHeightDp(Engraving.engrave(passage)).dp
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/StaffNotation_${name}_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) {
                    StaffView(
                        passage,
                        steps,
                        Modifier.fillMaxWidth().height(height).background(MaterialTheme.colorScheme.background),
                        legend = false,
                    )
                }
            }
        }
    }

    @Test
    fun dottedQuartersEighthsAndBeamsOverAHeldBass() = capture("ode_with_chords", odeWithChords)

    @Test
    fun theHandsTakeTurnsWithRests() = capture("turn_taking", turnTaking)

    @Test
    fun aKeySignatureAndANaturalSign() = capture("g_major", gMajor)

    @Test
    fun aFlatKeySignatureAndFlatNotesOnBothStaves() = capture("f_major", fMajor)

    @Test
    fun sixEightBeamsInThreesAndRestsADottedQuarter() = capture("six_eight", sixEight)

    @Test
    fun goTellAuntRhodyShowsTheKeySignatureOnBothStaves() = capture("aunt_rhody", auntRhody)

    @Test
    fun amazingGraceShowsThreeFourWithAPedalLineAndNotches() = capture("amazing_grace", amazingGrace)

    @Test
    fun aQuarterNotePickupIsShorterThanTheFullBars() = captureScore("pickup", pickup)

    @Test
    fun amazingGraceStartsWithAPickupAndThenThePedal() =
        captureScore(
            "amazing_grace_first_line",
            amazingGrace.copy(
                steps = amazingGrace.steps.takeWhile { it.onsetTicks < 4 * amazingGrace.timeSignature.barTicks },
                pedal = amazingGrace.pedal.take(3),
            ),
        )

    @Test
    fun joyToTheWorldShowsTheScaleRunningDownOverChords() = capture("joy_to_the_world", joyToTheWorld)

    @Test
    fun odeWithChordsAtFontScale2() = capture("ode_with_chords_font2", odeWithChords, FONT_SCALE_LARGE)

    @Test
    fun turnTakingAtFontScale2() = capture("turn_taking_font2", turnTaking, FONT_SCALE_LARGE)

    @Test
    fun gMajorAtFontScale2() = capture("g_major_font2", gMajor, FONT_SCALE_LARGE)

    @Test
    fun aPedalChangeInEveryBarDrawsOneLineWithNotches() = capture("pedal_changes", pedalChanges)

    @Test
    fun pedalChangesAtFontScale2() = capture("pedal_changes_font2", pedalChanges, FONT_SCALE_LARGE)

    @Test
    fun slurredEighthsAndStaccatoQuartersDrawTheirMarks() = capture("articulations", articulations)

    @Test
    fun theScrollingStaffDrawsSlursAndStaccatoDots() = captureScrolling("articulations", articulations)

    @Test
    fun sixteenthsDrawSecondBeamsStubsDoubleFlagsAndRests() {
        capture("sixteenths", beamedSixteenths)
        capture("sixteenths_mixed", mixedSixteenths)
        capture("sixteenth_lone", loneSixteenth)
    }

    @Test
    fun theScrollingStaffDrawsSixteenths() {
        captureScrolling("sixteenths", beamedSixteenths)
        captureScrolling("sixteenths_mixed", mixedSixteenths)
        captureScrolling("sixteenth_lone", loneSixteenth)
    }

    private fun captureScrolling(
        name: String,
        passage: Passage,
    ) {
        val steps = passage.steps.map { StepView(it.pitches, StepStatus.UPCOMING) }
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            captureRoboImage("screenshots/StaffNotation_${name}_scrolling_$theme.png") {
                PianoAnchorTheme(darkTheme = dark) {
                    ScrollingStaff(
                        passage,
                        steps,
                        ScrollRun.Wait(0),
                        bpm = 80,
                        Modifier.fillMaxWidth().height(staffHeightDp(Engraving.engrave(passage)).dp),
                        legend = false,
                        reduceMotion = true,
                    )
                }
            }
        }
    }

    @Test
    fun aLeadSheetDrawsChordSymbolsAboveTheStaff() = capture("lead_sheet", leadSheet)

    @Test
    fun dottedEighthsDrawDotsBeamsAndLeftStubs() = capture("dotted_eighths", dottedEighths)

    @Test
    fun theScrollingStaffDrawsDottedEighths() = captureScrolling("dotted_eighths", dottedEighths)
}
