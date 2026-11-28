package pianoanchor.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pianoanchor.core.model.LearnerProfile
import pianoanchor.core.model.StorageUnavailableException
import pianoanchor.core.ports.ProfileRepositoryPort
import pianoanchor.testing.FakeProfileRepository
import pianoanchor.testing.FakeSettingsRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Learners group of the settings: the active learner, rename, delete with a confirm. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsLearnersTest {
    private val dispatcher = StandardTestDispatcher()
    private val profiles = FakeProfileRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(store: ProfileRepositoryPort = profiles) =
        SettingsViewModel(FakeSettingsRepository(), store).also { runCurrent() }

    @Test
    fun `shows the active learner and how many there are`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            val ben = profiles.create("Ben")
            profiles.setActive(ben.id)
            val vm = viewModel()

            assertEquals(
                "Ben",
                vm.state.value.learner
                    ?.name,
            )
            assertEquals(2, vm.state.value.learners)
        }

    @Test
    fun `rename stores the trimmed name`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            val vm = viewModel()

            vm.renameLearner("  Anna ")
            runCurrent()

            assertEquals(
                "Anna",
                vm.state.value.learner
                    ?.name,
            )
            assertEquals("Anna", profiles.active.first()?.name)
        }

    @Test
    fun `a blank or too long name is not stored`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            val vm = viewModel()

            vm.renameLearner("   ")
            vm.renameLearner("x".repeat(31))
            runCurrent()

            assertEquals(
                "Ann",
                vm.state.value.learner
                    ?.name,
            )
            assertFalse(vm.state.value.storageFailed)
        }

    @Test
    fun `rename with no learner does nothing`() =
        runTest(dispatcher) {
            val vm = viewModel()
            vm.renameLearner("Ann")
            runCurrent()
            assertNull(vm.state.value.learner)
        }

    @Test
    fun `a rename the store refuses raises the error`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            val vm = viewModel()
            profiles.failing = true

            vm.renameLearner("Anna")
            runCurrent()

            assertTrue(vm.state.value.storageFailed)
        }

    @Test
    fun `delete asks first and removes the learner on confirm`() =
        runTest(dispatcher) {
            val ann = profiles.create("Ann")
            profiles.create("Ben")
            val vm = viewModel()
            assertTrue(vm.state.value.canDeleteLearner)

            vm.requestDeleteLearner()
            assertTrue(vm.state.value.confirmingDelete)
            assertEquals(2, profiles.profiles.first().size)

            vm.confirmDeleteLearner()
            runCurrent()

            assertEquals(listOf("Ben"), profiles.profiles.first().map { it.name })
            assertFalse(profiles.profiles.first().any { it.id == ann.id })
            assertFalse(vm.state.value.confirmingDelete)
            assertTrue(vm.state.value.learnerDeleted)
            assertEquals(1, vm.state.value.learners)
        }

    @Test
    fun `cancelling the confirm keeps the learner`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            profiles.create("Ben")
            val vm = viewModel()

            vm.requestDeleteLearner()
            vm.cancelDeleteLearner()
            vm.confirmDeleteLearner()
            runCurrent()

            assertFalse(vm.state.value.confirmingDelete)
            assertFalse(vm.state.value.learnerDeleted)
            assertEquals(2, profiles.profiles.first().size)
        }

    @Test
    fun `the last learner cannot be deleted`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            val vm = viewModel()
            assertFalse(vm.state.value.canDeleteLearner)

            vm.requestDeleteLearner()
            vm.confirmDeleteLearner()
            runCurrent()

            assertFalse(vm.state.value.confirmingDelete)
            assertFalse(vm.state.value.learnerDeleted)
            assertEquals(1, profiles.profiles.first().size)
        }

    @Test
    fun `a delete the store refuses raises the error and keeps the learner`() =
        runTest(dispatcher) {
            profiles.create("Ann")
            profiles.create("Ben")
            val vm = viewModel()
            vm.requestDeleteLearner()
            profiles.failing = true

            vm.confirmDeleteLearner()
            runCurrent()

            assertTrue(vm.state.value.storageFailed)
            assertFalse(vm.state.value.confirmingDelete)
            assertFalse(vm.state.value.learnerDeleted)
        }

    @Test
    fun `learners that can't be read raise the error`() =
        runTest(dispatcher) {
            val vm = viewModel(UnreadableProfiles(profiles))
            assertTrue(vm.state.value.storageFailed)
        }
}

private class UnreadableProfiles(
    delegate: ProfileRepositoryPort,
) : ProfileRepositoryPort by delegate {
    override val active: Flow<LearnerProfile?> = flow { throw StorageUnavailableException("read failed") }
}
