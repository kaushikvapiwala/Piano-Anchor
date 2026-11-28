package pianoanchor.feature.today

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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePickerViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val profiles = FakeProfileRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel() = ProfilePickerViewModel(profiles).also { runCurrent() }

    @Test
    fun `lists last active first`() =
        runTest {
            val ann = profiles.create("Ann")
            val ben = profiles.create("Ben")
            profiles.setActive(ann.id)
            val vm = viewModel()
            assertEquals(
                listOf("Ann", "Ben"),
                vm.state.value.learners
                    .map { it.name },
            )

            profiles.setActive(ben.id)
            runCurrent()
            assertEquals(
                listOf("Ben", "Ann"),
                vm.state.value.learners
                    .map { it.name },
            )
        }

    @Test
    fun `tap sets active and opens Today`() =
        runTest {
            val ann = profiles.create("Ann")
            val ben = profiles.create("Ben")
            val vm = viewModel()
            assertFalse(vm.state.value.chosen)

            vm.choose(ben.id)
            runCurrent()

            assertEquals(ben, profiles.active.first())
            assertTrue(vm.state.value.chosen)
            assertEquals(
                ann.id,
                vm.state.value.learners
                    .last()
                    .id,
            )
        }

    @Test
    fun `a store that fails raises the error and does not open Today`() =
        runTest {
            val ann = profiles.create("Ann")
            profiles.create("Ben")
            val vm = viewModel()
            profiles.failing = true

            vm.choose(ann.id)
            runCurrent()

            assertTrue(vm.state.value.storageFailed)
            assertFalse(vm.state.value.chosen)
        }

    @Test
    fun `an unreadable store raises the error at once`() =
        runTest {
            val vm = ProfilePickerViewModel(FailingReads(profiles)).also { runCurrent() }
            assertTrue(vm.state.value.storageFailed)
            assertEquals(emptyList(), vm.state.value.learners)
        }
}

/** A profile store whose learner list can't be read. */
private class FailingReads(
    delegate: ProfileRepositoryPort,
) : ProfileRepositoryPort by delegate {
    override val byLastActive: Flow<List<LearnerProfile>> = flow { throw StorageUnavailableException("read failed") }
}
