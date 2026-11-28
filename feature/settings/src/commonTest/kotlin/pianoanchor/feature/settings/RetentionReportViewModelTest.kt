package pianoanchor.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import pianoanchor.core.model.Rating
import pianoanchor.engine.learner.LearnerModel
import pianoanchor.testing.FakeLearnerRepository
import pianoanchor.testing.skillGraphOf
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RetentionReportViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeLearnerRepository()
    private val learner = LearnerModel(skillGraphOf("a" to emptySet()), repository)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel() = RetentionReportViewModel(learner).also { runCurrent() }

    private suspend fun review(days: Int) {
        val start = LocalDate(2026, 1, 1)
        repeat(days) { learner.recordQuiz("a", Rating.GOOD, start.plus(it, DateTimeUnit.DAY), "q$it") }
    }

    @Test
    fun `loading with too few reviews shows the count and not enough`() =
        runTest(dispatcher) {
            review(13)
            val state = viewModel().state.value
            val summary = assertNotNull(state.summary)
            assertEquals(12, summary.qualifyingReviews)
            assertFalse(summary.enough)
            assertFalse(state.storageFailed)
        }

    @Test
    fun `loading with enough reviews shows the sentence values and bins`() =
        runTest(dispatcher) {
            review(31)
            val summary = assertNotNull(viewModel().state.value.summary)
            assertTrue(summary.enough)
            assertEquals(30, summary.qualifyingReviews)
            assertEquals(1.0, summary.observed)
            assertEquals(5, summary.bins.size)
            assertEquals(30, summary.bins.sumOf { it.reviews })
        }

    @Test
    fun `a failing repository shows the error and retry reloads`() =
        runTest(dispatcher) {
            review(2)
            repository.failing = true
            val vm = viewModel()
            assertTrue(vm.state.value.storageFailed)
            assertNull(vm.state.value.summary)

            repository.failing = false
            vm.retry()
            runCurrent()
            assertFalse(vm.state.value.storageFailed)
            assertEquals(
                1,
                vm.state.value.summary
                    ?.qualifyingReviews,
            )
        }
}
