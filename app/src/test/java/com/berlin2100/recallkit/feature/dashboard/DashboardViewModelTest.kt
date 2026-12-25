package com.berlin2100.recallkit.feature.dashboard

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
import com.berlin2100.recallkit.domain.usecase.GetStatisticsUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
import com.berlin2100.recallkit.testing.FakeReviewRepository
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
class DashboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeckRepository()
    private val reviewRepository = FakeReviewRepository()
    private val statisticsRepository = FakeStatisticsRepository()

    private fun createViewModel() = DashboardViewModel(
        getDecksUseCase = GetDecksUseCase(repository),
        getReviewSummaryUseCase = GetReviewSummaryUseCase(reviewRepository),
        getStatisticsUseCase = GetStatisticsUseCase(statisticsRepository),
    )

    private fun seedDeck(id: Long, cards: Int) {
        repository.seed(
            DeckSummary(
                deck = Deck(id, "Deck $id", "", id, id),
                cardCount = cards,
            ),
        )
    }

    @Test
    fun exposesDeckCountTotalCardCountAndRecentDecks() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(1L, 1)
        seedDeck(2L, 2)
        seedDeck(3L, 3)
        seedDeck(4L, 4)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertEquals(4, state.deckCount)
        assertEquals(10, state.cardCount)
        assertEquals(3, state.recentDecks.size)
        assertEquals(listOf(1L, 2L, 3L), state.recentDecks.map { it.deck.id })
    }

    @Test
    fun exposesDueAndUpcomingReviewCounts() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(1L, 2)
        reviewRepository.summaryFlow.value = ReviewSummary(dueCount = 3, upcomingCount = 5)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(3, state.dueReviewCount)
        assertEquals(5, state.upcomingReviewCount)
        assertTrue(state.hasDueReviews)

        reviewRepository.summaryFlow.value = ReviewSummary(dueCount = 0, upcomingCount = 8)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(0, state.dueReviewCount)
        assertEquals(8, state.upcomingReviewCount)
        assertFalse(state.hasDueReviews)
    }

    @Test
    fun reviewSummaryFailureIsReportedAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(1L, 1)
        reviewRepository.observeSummaryFailure = DataAccessException("summary failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        reviewRepository.observeSummaryFailure = null
        reviewRepository.summaryFlow.value = ReviewSummary(dueCount = 2, upcomingCount = 1)
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(2, state.dueReviewCount)
        assertEquals(1, state.upcomingReviewCount)
        assertEquals(1, state.deckCount)
    }

    @Test
    fun progressDerivesUpToDateCardCountAndHandlesEmptyState() = runTest(mainDispatcherRule.dispatcher) {
        val emptyState = DashboardUiState(
            isLoading = false,
            decks = emptyList(),
            dueReviewCount = 4,
        )
        assertEquals(0, emptyState.upToDateCount)
        assertEquals(0f, emptyState.learningProgress, 0f)

        seedDeck(1L, 6)
        reviewRepository.summaryFlow.value = ReviewSummary(dueCount = 2, upcomingCount = 1)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(4, state.upToDateCount)
        assertEquals(4f / 6f, state.learningProgress, 0.0001f)

        reviewRepository.summaryFlow.value = ReviewSummary(dueCount = 9, upcomingCount = 0)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(0, state.upToDateCount)
        assertEquals(0f, state.learningProgress, 0f)
    }

    @Test
    fun exposesQuizStatisticsAndUpdatesReactively() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(1L, 2)
        statisticsRepository.setStatistics(
            LearningStatistics(
                totalDecks = 1,
                totalFlashcards = 2,
                totalReviewEvents = 4,
                totalQuizAttempts = 2,
                totalQuizCorrect = 7,
                totalQuizIncorrect = 3,
                overallQuizAccuracy = 70.0,
            ),
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(2, state.statistics.totalQuizAttempts)
        assertEquals(70.0, state.statistics.overallQuizAccuracy, 0.0)
        assertEquals(7, state.statistics.totalQuizCorrect)
        assertEquals(3, state.statistics.totalQuizIncorrect)

        statisticsRepository.setStatistics(
            LearningStatistics(
                totalQuizAttempts = 3,
                totalQuizCorrect = 10,
                totalQuizIncorrect = 5,
                overallQuizAccuracy = 66.6666666667,
            ),
        )
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(3, state.statistics.totalQuizAttempts)
        assertEquals(10, state.statistics.totalQuizCorrect)
        assertEquals(5, state.statistics.totalQuizIncorrect)
        assertEquals(66.6666666667, state.statistics.overallQuizAccuracy, 0.0001)
    }

    @Test
    fun statisticsFailureIsReportedAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(1L, 1)
        statisticsRepository.observeFailure = DataAccessException("stats failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        statisticsRepository.observeFailure = null
        statisticsRepository.setStatistics(LearningStatistics(totalQuizAttempts = 1))
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(1, state.statistics.totalQuizAttempts)
        assertEquals(1, state.deckCount)
    }

    @Test
    fun loadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeFailure = DataAccessException("load failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        repository.observeFailure = null
        seedDeck(1L, 3)
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(1, state.deckCount)
        assertEquals(3, state.cardCount)
    }
}
