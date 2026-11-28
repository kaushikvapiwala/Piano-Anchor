package pianoanchor.feature.onboarding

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
import pianoanchor.core.model.MidiDevice
import pianoanchor.core.model.MidiNote
import pianoanchor.core.model.PROFILE_NAME_MAX_LENGTH
import pianoanchor.engine.content.Curriculum
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.FakePiano
import pianoanchor.testing.FakeProfileRepository
import pianoanchor.testing.FakeSettingsRepository
import pianoanchor.testing.FakeWallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The onboarding's name step, and which learners and pianos skip parts of it. */
@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelNameTest {
    private val dispatcher = StandardTestDispatcher()
    private val piano = FakePiano()
    private val settings = FakeSettingsRepository()
    private val profiles = FakeProfileRepository()
    private val clock = FakeWallClock(Instant.parse("2026-11-18T10:00:00Z"))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): OnboardingViewModel =
        OnboardingViewModel(
            piano,
            piano,
            piano,
            LearnerModel(Curriculum.graph, FakeLearnerRepository()),
            settings,
            profiles,
            clock,
            TimeZone.UTC,
        ).also { runCurrent() }

    @Test
    fun `starts on the name step and reads nothing from the piano`() =
        runTest(dispatcher) {
            val vm = viewModel()
            piano.press(MidiNote(60))
            runCurrent()

            assertEquals(OnboardingStep.NAME, vm.state.value.step)
            assertNull(vm.state.value.device)
            assertEquals(emptyList(), profiles.profiles.first())
        }

    @Test
    fun `blank name disables Next`() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertFalse(vm.state.value.canContinueName)

            vm.setName("   ")
            assertFalse(vm.state.value.canContinueName)
            vm.confirmName()
            runCurrent()
            assertEquals(OnboardingStep.NAME, vm.state.value.step)
            assertEquals(emptyList(), profiles.profiles.first())

            vm.setName("Ann")
            assertTrue(vm.state.value.canContinueName)
        }

    @Test
    fun `the name is capped`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.setName("x".repeat(PROFILE_NAME_MAX_LENGTH + 5))
            assertEquals(PROFILE_NAME_MAX_LENGTH, vm.state.value.name.length)
        }

    @Test
    fun `Next creates the learner, makes them active and waits for the piano`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.setName("  Ann ")
            vm.confirmName()
            runCurrent()

            assertEquals(listOf("Ann"), profiles.profiles.first().map { it.name })
            assertEquals("Ann", profiles.active.first()?.name)
            assertEquals(OnboardingStep.CONNECT, vm.state.value.step)

            vm.confirmName()
            runCurrent()
            assertEquals(1, profiles.profiles.first().size)
            piano.press(MidiNote(60))
            runCurrent()
            assertEquals(piano.device, vm.state.value.device)
        }

    @Test
    fun `a new learner becomes the active one`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            settings.update { it.copy(onboarded = true) }
            val vm = viewModel()
            assertEquals(OnboardingStep.NAME, vm.state.value.step)

            vm.nameAndStart("Ben")
            runCurrent()

            assertEquals("Ben", profiles.active.first()?.name)
            assertEquals(2, profiles.profiles.first().size)
        }

    @Test
    fun `a learner who never finished resumes without the name step`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            val vm = viewModel()

            assertEquals(OnboardingStep.CONNECT, vm.state.value.step)
            assertEquals(1, profiles.profiles.first().size)
        }

    @Test
    fun `an unreadable store asks the name`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            settings.failing = true
            assertEquals(OnboardingStep.NAME, viewModel().state.value.step)
        }

    @Test
    fun `a learner the store can't write raises the error and stays on the step`() =
        runTest(dispatcher) {
            val vm = viewModel()
            profiles.failing = true
            vm.nameAndStart()
            runCurrent()

            assertTrue(vm.state.value.storageFailed)
            assertEquals(OnboardingStep.NAME, vm.state.value.step)
        }

    @Test
    fun `a known connected piano skips pairing`() =
        runTest(dispatcher) {
            settings.update { it.copy(lastPiano = piano.device) }
            val vm = viewModel()
            vm.nameAndStart()
            runCurrent()

            assertEquals(OnboardingStep.START_POINT, vm.state.value.step)
            assertEquals(piano.device, vm.state.value.device)
        }

    @Test
    fun `a known piano that is not connected is paired as usual`() =
        runTest(dispatcher) {
            settings.update { it.copy(lastPiano = MidiDevice("ble:other", "Other")) }
            val vm = viewModel()
            vm.nameAndStart()
            runCurrent()

            assertEquals(OnboardingStep.CONNECT, vm.state.value.step)
            assertNull(vm.state.value.device)
        }

    @Test
    fun `a settings store that fails while looking for the known piano pairs as usual`() =
        runTest(dispatcher) {
            val vm = viewModel()
            settings.failing = true
            vm.nameAndStart()
            runCurrent()

            assertEquals(OnboardingStep.CONNECT, vm.state.value.step)
        }
}
