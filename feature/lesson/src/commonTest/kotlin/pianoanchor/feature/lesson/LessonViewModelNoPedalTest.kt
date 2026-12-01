package pianoanchor.feature.lesson

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pianoanchor.core.model.Attempt
import pianoanchor.core.model.Band
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.LessonStep
import pianoanchor.core.model.Skill
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.InstrumentRepositoryPort
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.content.Skills
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.engine.lesson.CourseProgress
import pianoanchor.engine.lesson.NoteLabelsUseCase
import pianoanchor.testing.FakeAttemptRepository
import pianoanchor.testing.FakeInstrumentRepository
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakeMetronome
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeTone
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private const val SUSTAIN = 64
private const val CC = 0xB0
private const val PEDAL_DOWN = 127

/** A piano without a sustain pedal: the pedal lesson's "No pedal on this piano", its detection and the recap. */
@OptIn(ExperimentalCoroutinesApi::class)
class LessonViewModelNoPedalTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val settings = FakeSettingsRepository()
    private val attempts = FakeAttemptRepository()
    private val instruments = FakeInstrumentRepository()
    private val wallClock = FakeWallClock(Instant.parse("2026-11-15T09:00:00Z"))
    private var writes = 0

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val seen = Instant.parse("2026-11-10T09:00:00Z")

    private suspend fun givenPiano(sustainPedal: Boolean) {
        instruments.upsert(Instrument(piano.device.id, "Fake Piano", null, seen, seen))
        instruments.setSustainPedal(piano.device.id, sustainPedal, seen)
    }

    /** [instruments], counting the writes of the pedal setting. */
    private val counting =
        object : InstrumentRepositoryPort by instruments {
            override suspend fun setSustainPedal(
                deviceId: String,
                sustainPedal: Boolean,
                at: Instant,
            ) {
                writes++
                instruments.setSustainPedal(deviceId, sustainPedal, at)
            }
        }

    private fun TestScope.viewModel(
        skill: Skill,
        repository: InstrumentRepositoryPort = counting,
        startAt: LessonStep? = null,
    ): LessonViewModel =
        LessonViewModel(
            piano.device,
            skill.id,
            piano,
            piano,
            FakeTone(),
            FakeMetronome(piano.clock),
            settings,
            attempts,
            repository,
            wallClock,
            LearnerModel(Curriculum.graph, FakeLearnerRepository()),
            NoteLabelsUseCase(
                settings,
                attempts,
                LearnerModel(Curriculum.graph, FakeLearnerRepository()),
                TimeZone.UTC,
            ),
            piano.clock,
            startAt,
        ).also { runCurrent() }

    private fun TestScope.press(
        value: Int,
        controller: Int = SUSTAIN,
    ) {
        piano.play(byteArrayOf(CC.toByte(), controller.toByte(), value.toByte()))
        runCurrent()
    }

    private suspend fun passBefore(skill: Skill) =
        CourseProgress.skills(Curriculum).takeWhile { it != skill }.forEach { done ->
            val passage = Curriculum.passages.first { done.id in it.skills }
            attempts.save(
                Attempt(
                    id = "a-${passage.id}",
                    passageId = passage.id,
                    deviceId = "usb-1",
                    startedAt = seen,
                    durationNanos = 1,
                    stepCount = 1,
                    wrongNotes = 0,
                    incompleteChords = 0,
                    accuracy = 1.0,
                    band = Band.CLEAN,
                    events = emptyList(),
                    tempoBpm = null,
                    playedNotes = emptyList(),
                    hintShown = false,
                ),
            )
        }

    @Test
    fun aPedalConceptOffersNoPedal() =
        runTest(dispatcher) {
            assertEquals(true, viewModel(Skills.SUSTAIN_PEDAL).state.value.offersNoPedal)
        }

    @Test
    fun otherConceptsDont() =
        runTest(dispatcher) {
            assertEquals(false, viewModel(Skills.LEGATO_TOUCH).state.value.offersNoPedal)
        }

    @Test
    fun noPedalStoresNoAndExitsDone() =
        runTest(dispatcher) {
            givenPiano(true)
            val vm = viewModel(Skills.SUSTAIN_PEDAL)

            vm.noPedal()
            runCurrent()

            assertEquals(false, instruments.get(piano.device.id)?.sustainPedal)
            assertEquals(LessonExit.DONE, vm.exits.first())
        }

    @Test
    fun noPedalOnAPianoNotStoredYetStoresItFirst() =
        runTest(dispatcher) {
            val vm = viewModel(Skills.SUSTAIN_PEDAL)

            vm.noPedal()
            runCurrent()

            assertEquals(false, instruments.get(piano.device.id)?.sustainPedal)
            assertEquals(piano.device.name, instruments.get(piano.device.id)?.name)
            assertEquals(LessonExit.DONE, vm.exits.first())
        }

    @Test
    fun aPedalLiftOnANoPianoWritesNothing() =
        runTest(dispatcher) {
            givenPiano(false)
            viewModel(Skills.SUSTAIN_PEDAL)

            press(0)

            assertEquals(0, writes)
            assertEquals(false, instruments.get(piano.device.id)?.sustainPedal)
        }

    @Test
    fun noPedalOnAStoreThatCantBeWrittenKeepsTheLessonOpen() =
        runTest(dispatcher) {
            givenPiano(true)
            val vm = viewModel(Skills.SUSTAIN_PEDAL)
            instruments.failing = true

            vm.noPedal()
            runCurrent()
            instruments.failing = false

            assertEquals(true, instruments.get(piano.device.id)?.sustainPedal)
            vm.next() // an exit already requested would have been made once: none was
            runCurrent()
            vm.noPedal()
            runCurrent()
            assertEquals(LessonExit.DONE, vm.exits.first())
        }

    @Test
    fun aPedalPressOnANoPianoStoresYes() =
        runTest(dispatcher) {
            givenPiano(false)
            viewModel(Skills.SUSTAIN_PEDAL)

            press(PEDAL_DOWN)

            assertEquals(true, instruments.get(piano.device.id)?.sustainPedal)
        }

    @Test
    fun aPedalPressOnAYesPianoWritesNothing() =
        runTest(dispatcher) {
            givenPiano(true)
            viewModel(Skills.SUSTAIN_PEDAL)

            press(PEDAL_DOWN)
            press(0)

            assertEquals(0, writes)
        }

    @Test
    fun aFailedWriteIsTriedAgainOnTheNextPress() =
        runTest(dispatcher) {
            givenPiano(false)
            viewModel(Skills.SUSTAIN_PEDAL)
            instruments.failing = true
            press(PEDAL_DOWN)
            instruments.failing = false

            press(0)
            press(PEDAL_DOWN)

            assertEquals(true, instruments.get(piano.device.id)?.sustainPedal)
        }

    @Test
    fun otherControllersAreNotAPedalPress() =
        runTest(dispatcher) {
            givenPiano(false)
            viewModel(Skills.SUSTAIN_PEDAL)

            press(PEDAL_DOWN, controller = 1)

            assertEquals(false, instruments.get(piano.device.id)?.sustainPedal)
        }

    @Test
    fun theRecapsNextSkipsThePedalOnANoPiano() =
        runTest(dispatcher) {
            val before = CourseProgress.skills(Curriculum).takeWhile { it != Skills.SUSTAIN_PEDAL }.last()
            passBefore(Skills.SUSTAIN_PEDAL)
            givenPiano(false)

            val vm = viewModel(before, startAt = LessonStep.RECAP)

            assertEquals(
                Skills.LEGATO_SONG.id,
                vm.state.value.recap
                    ?.nextSkillId,
            )
        }

    @Test
    fun theRecapsNextIsThePedalOnAPianoWithOne() =
        runTest(dispatcher) {
            val before = CourseProgress.skills(Curriculum).takeWhile { it != Skills.SUSTAIN_PEDAL }.last()
            passBefore(Skills.SUSTAIN_PEDAL)
            givenPiano(true)

            val vm = viewModel(before, startAt = LessonStep.RECAP)

            assertEquals(
                Skills.SUSTAIN_PEDAL.id,
                vm.state.value.recap
                    ?.nextSkillId,
            )
        }
}
