package com.berlin2100.recallkit.feature.quiz

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.usecase.GetQuizHistoryUseCase
import com.berlin2100.recallkit.testing.FakeQuizRepository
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
class QuizHistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeQuizRepository()

    private fun createViewModel() = QuizHistoryViewModel(GetQuizHistoryUseCase(repository))

    private fun attempt(
        id: Long,
        completedAt: Long = 1_000L + id,
        deckTitle: String = "Deck $id",
    ) = QuizAttempt(
        id = id,
        deckId = 1L,
        deckTitle = deckTitle,
        startedAt = completedAt - 100L,
        completedAt = completedAt,
        totalQuestions = 4,
        correctCount = 3,
        incorrectCount = 1,
        percentage = 75.0,
    )

    @Test
    fun startsLoadingThenExposesHistoryWithDefaultLimit() = runTest(mainDispatcherRule.dispatcher) {
        val first = attempt(1L, completedAt = 2_000L)
        val second = attempt(2L, completedAt = 3_000L)
        repository.setHistory(listOf(second, first))
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isEmpty)
        assertEquals(listOf(second, first), state.attempts)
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
        assertTrue(state.attempts.isEmpty())
    }

    @Test
    fun historyFailureIsReportedAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeHistoryFailure = DataAccessException("history failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.loadFailed)
        assertFalse(state.isEmpty)
        assertTrue(state.attempts.isEmpty())

        repository.observeHistoryFailure = null
        val recovered = attempt(5L)
        repository.setHistory(listOf(recovered))
        viewModel.onRetry()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertFalse(state.isLoading)
        assertEquals(listOf(recovered), state.attempts)
        assertEquals(listOf(200, 200), repository.observedHistoryLimits)
    }

    @Test
    fun historyFlowUpdatesAreReflected() = runTest(mainDispatcherRule.dispatcher) {
        val first = attempt(1L, completedAt = 1_000L)
        repository.setHistory(listOf(first))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(first), viewModel.uiState.value.attempts)

        val newest = attempt(2L, completedAt = 2_000L)
        repository.setHistory(listOf(newest, first))
        advanceUntilIdle()

        assertEquals(listOf(newest, first), viewModel.uiState.value.attempts)
        assertFalse(viewModel.uiState.value.isEmpty)

        repository.setHistory(emptyList())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isEmpty)
    }
}
