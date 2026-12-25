package com.berlin2100.recallkit.feature.review

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.ReviewEvent
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.usecase.GetReviewHistoryUseCase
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
class ReviewHistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeReviewRepository()

    private fun createViewModel() = ReviewHistoryViewModel(GetReviewHistoryUseCase(repository))

    private fun historyItem(id: Long, reviewedAt: Long = 1_000L) = ReviewHistoryItem(
        event = ReviewEvent(
            id = id,
            flashcardId = id,
            quality = 4,
            previousIntervalDays = 0,
            newIntervalDays = 1,
            previousEaseFactor = 2.5,
            newEaseFactor = 2.5,
            reviewedAt = reviewedAt,
            nextDueAt = reviewedAt + 86_400_000L,
        ),
        flashcardQuestion = "Question $id",
        deckTitle = "Deck",
    )

    @Test
    fun startsLoadingThenExposesHistoryWithDefaultLimit() = runTest(mainDispatcherRule.dispatcher) {
        val item = historyItem(1L)
        repository.historyFlow.value = listOf(item)
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isEmpty)
        assertEquals(listOf(item), state.items)
        assertEquals(listOf(200), repository.observedHistoryLimits)
    }

    @Test
    fun emptyHistoryIsReportedAsEmptyState() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertTrue(state.isEmpty)
        assertTrue(state.items.isEmpty())
    }

    @Test
    fun historyFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeHistoryFailure = DataAccessException("history failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        repository.observeHistoryFailure = null
        val item = historyItem(2L)
        repository.historyFlow.value = listOf(item)
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(listOf(item), state.items)
    }

    @Test
    fun historyFlowUpdatesAreReflected() = runTest(mainDispatcherRule.dispatcher) {
        val first = historyItem(1L, reviewedAt = 100L)
        repository.historyFlow.value = listOf(first)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(first), viewModel.uiState.value.items)

        val second = historyItem(2L, reviewedAt = 200L)
        repository.historyFlow.value = listOf(second, first)
        advanceUntilIdle()

        assertEquals(listOf(second, first), viewModel.uiState.value.items)
    }
}
