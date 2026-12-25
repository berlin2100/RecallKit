package com.berlin2100.recallkit.feature.review

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
import com.berlin2100.recallkit.testing.FakeReviewRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewQueueViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeReviewRepository()

    private fun createViewModel() = ReviewQueueViewModel(
        getDueFlashcardsUseCase = GetDueFlashcardsUseCase(repository),
        getReviewSummaryUseCase = GetReviewSummaryUseCase(repository),
    )

    private fun item(id: Long, dueAt: Long = 1_000L) = ReviewQueueItem(
        flashcard = Flashcard(id, 1L, "Question $id", "Answer $id", 10L, 10L),
        deckTitle = "Deck",
        schedule = ReviewSchedule(id, 0, 0, 2.5, dueAt, null, 10L),
    )

    @Test
    fun startsLoadingThenExposesQueueItemsAndCounts() = runTest(mainDispatcherRule.dispatcher) {
        val first = item(1L, 100L)
        val second = item(2L, 200L)
        repository.seedQueue(first, second)
        repository.summaryFlow.value = ReviewSummary(dueCount = 2, upcomingCount = 5)
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isEmpty)
        assertEquals(listOf(first, second), state.items)
        assertEquals(2, state.dueCount)
        assertEquals(5, state.upcomingCount)
    }

    @Test
    fun emptyQueueIsReportedAsEmptyState() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertTrue(state.isEmpty)
        assertTrue(state.items.isEmpty())
        assertEquals(0, state.dueCount)
        assertEquals(0, state.upcomingCount)
    }

    @Test
    fun queueFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeQueueFailure = DataAccessException("queue failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isLoading)

        repository.observeQueueFailure = null
        val first = item(1L)
        repository.seedQueue(first)
        repository.summaryFlow.value = ReviewSummary(dueCount = 1, upcomingCount = 3)
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(listOf(first), state.items)
        assertEquals(1, state.dueCount)
        assertEquals(3, state.upcomingCount)
    }

    @Test
    fun summaryFailureShowsErrorState() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeSummaryFailure = DataAccessException("summary failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.loadFailed)
        assertTrue(state.items.isEmpty())
    }

    @Test
    fun queueReflectsRepositoryUpdatesAfterReview() = runTest(mainDispatcherRule.dispatcher) {
        val first = item(1L)
        val second = item(2L)
        repository.seedQueue(first, second)
        repository.summaryFlow.value = ReviewSummary(dueCount = 2, upcomingCount = 0)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.items.size)

        repository.removeFromQueue(1L)
        repository.summaryFlow.value = ReviewSummary(dueCount = 1, upcomingCount = 1)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(second), state.items)
        assertEquals(1, state.dueCount)
        assertEquals(1, state.upcomingCount)
    }
}
