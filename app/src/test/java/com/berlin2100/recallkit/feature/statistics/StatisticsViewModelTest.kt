package com.berlin2100.recallkit.feature.statistics

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.RecentLearningActivity
import com.berlin2100.recallkit.domain.usecase.GetStatisticsUseCase
import com.berlin2100.recallkit.testing.FakeStatisticsRepository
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
class StatisticsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeStatisticsRepository()

    private fun createViewModel() = StatisticsViewModel(GetStatisticsUseCase(repository))

    @Test
    fun startsLoadingThenExposesStatistics() = runTest(mainDispatcherRule.dispatcher) {
        val statistics = LearningStatistics(
            totalDecks = 3,
            totalFlashcards = 12,
            totalReviewEvents = 8,
            totalQuizAttempts = 2,
            totalQuizCorrect = 7,
            totalQuizIncorrect = 3,
            overallQuizAccuracy = 70.0,
            recentActivity = listOf(
                RecentLearningActivity.Review(
                    eventId = 1L,
                    timestamp = 500L,
                    deckTitle = "Biology",
                    cardQuestion = "What is a cell?",
                ),
                RecentLearningActivity.QuizCompleted(
                    attemptId = 4L,
                    timestamp = 600L,
                    deckTitle = "Biology",
                    correctCount = 3,
                    totalQuestions = 4,
                    percentage = 75.0,
                ),
            ),
        )
        repository.setStatistics(statistics)
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertEquals(statistics, state.statistics)
        assertEquals(1, repository.observeCalls)
    }

    @Test
    fun emptyStatisticsAreExposedAsZeroTotalsWithoutError() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertEquals(LearningStatistics(), state.statistics)
        assertFalse(state.statistics.hasQuizAnswers)
        assertTrue(state.statistics.recentActivity.isEmpty())
    }

    @Test
    fun failureIsReportedAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeFailure = DataAccessException("statistics failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.loadFailed)
        assertEquals(LearningStatistics(), state.statistics)

        repository.observeFailure = null
        val recovered = LearningStatistics(totalDecks = 2, totalQuizAttempts = 1)
        repository.setStatistics(recovered)
        viewModel.onRetry()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(recovered, state.statistics)
        assertEquals(2, repository.observeCalls)
    }

    @Test
    fun statisticsFlowUpdatesAreReflected() = runTest(mainDispatcherRule.dispatcher) {
        repository.setStatistics(LearningStatistics(totalDecks = 1))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.statistics.totalDecks)

        val updated = LearningStatistics(
            totalDecks = 2,
            totalFlashcards = 9,
            totalQuizAttempts = 1,
            totalQuizCorrect = 4,
            totalQuizIncorrect = 1,
            overallQuizAccuracy = 80.0,
        )
        repository.setStatistics(updated)
        advanceUntilIdle()

        assertEquals(updated, viewModel.uiState.value.statistics)
        assertEquals(80.0, viewModel.uiState.value.statistics.overallQuizAccuracy, 0.0)
    }
}
