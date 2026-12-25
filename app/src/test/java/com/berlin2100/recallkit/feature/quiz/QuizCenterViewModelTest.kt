package com.berlin2100.recallkit.feature.quiz

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.quiz.QuizRules
import com.berlin2100.recallkit.domain.usecase.GetQuizDecksUseCase
import com.berlin2100.recallkit.testing.FakeQuizRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuizCenterViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeQuizRepository()

    private fun createViewModel() = QuizCenterViewModel(GetQuizDecksUseCase(repository))

    private fun deckOption(
        id: Long,
        eligible: Int = 4,
        distinct: Int = 4,
        canGenerate: Boolean = eligible > 0 && distinct >= QuizRules.MIN_DISTINCT_ANSWERS,
        title: String = "Deck $id",
    ) = QuizDeckOption(
        deckId = id,
        deckTitle = title,
        description = "Description $id",
        totalCardCount = eligible,
        eligibleQuestionCount = eligible,
        distinctAnswerCount = distinct,
        canGenerate = canGenerate,
    )

    @Test
    fun startsLoadingThenExposesDecksWithNoInitialSelection() = runTest(mainDispatcherRule.dispatcher) {
        val decks = listOf(deckOption(1L, eligible = 6, distinct = 6), deckOption(2L))
        repository.setDecks(decks)
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isEmpty)

        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isEmpty)
        assertEquals(decks, state.decks)
        assertNull(state.selectedDeckId)
        assertNull(state.selectedDeck)
        assertEquals(QuizRules.DEFAULT_QUESTION_COUNT, state.questionCount)
        assertEquals(0, state.maxQuestions)
        assertFalse(state.canStart)
        assertEquals(1, repository.startObservingDecksCalls)
    }

    @Test
    fun emptyDeckListIsReportedAsEmptyState() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertTrue(state.isEmpty)
        assertTrue(state.decks.isEmpty())
        assertFalse(state.canStart)
    }

    @Test
    fun selectingDecksClampsQuestionCountAndStartsOnlyForEligibleSelection() = runTest(mainDispatcherRule.dispatcher) {
        repository.setDecks(
            listOf(
                deckOption(1L, eligible = 3, distinct = 4),
                deckOption(2L, eligible = 8, distinct = 8),
                deckOption(3L, eligible = 4, distinct = 2, canGenerate = false),
                deckOption(4L, eligible = 1, distinct = 4),
                deckOption(5L, eligible = 5, distinct = 1, canGenerate = false),
            ),
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Count controls are ignored without an eligible selection.
        viewModel.onIncrementQuestionCount()
        viewModel.onDecrementQuestionCount()
        assertEquals(QuizRules.DEFAULT_QUESTION_COUNT, viewModel.uiState.value.questionCount)

        viewModel.onSelectDeck(1L)
        var state = viewModel.uiState.value
        assertEquals(1L, state.selectedDeckId)
        assertEquals(3, state.questionCount)
        assertEquals(3, state.maxQuestions)
        assertTrue(state.canStart)
        assertEquals("Deck 1", state.selectedDeck?.deckTitle)

        // Selecting a larger deck keeps the current count and allows increasing up to its max.
        viewModel.onSelectDeck(2L)
        state = viewModel.uiState.value
        assertEquals(2L, state.selectedDeckId)
        assertEquals(3, state.questionCount)
        assertEquals(8, state.maxQuestions)
        assertTrue(state.canStart)

        repeat(10) { viewModel.onIncrementQuestionCount() }
        state = viewModel.uiState.value
        assertEquals(8, state.questionCount)
        assertTrue(state.canStart)

        repeat(20) { viewModel.onDecrementQuestionCount() }
        state = viewModel.uiState.value
        assertEquals(1, state.questionCount)
        assertTrue(state.canStart)

        // Ineligible deck is selectable for information but cannot start; controls are ignored.
        viewModel.onSelectDeck(3L)
        state = viewModel.uiState.value
        assertEquals(3L, state.selectedDeckId)
        assertEquals(4, state.selectedDeck?.eligibleQuestionCount)
        assertEquals(2, state.selectedDeck?.distinctAnswerCount)
        assertEquals(0, state.maxQuestions)
        assertEquals(1, state.questionCount)
        assertFalse(state.canStart)
        viewModel.onIncrementQuestionCount()
        viewModel.onDecrementQuestionCount()
        state = viewModel.uiState.value
        assertEquals(1, state.questionCount)
        assertFalse(state.canStart)

        // A deck with a single eligible question clamps to one and can start.
        viewModel.onSelectDeck(4L)
        state = viewModel.uiState.value
        assertEquals(4L, state.selectedDeckId)
        assertEquals(1, state.questionCount)
        assertEquals(1, state.maxQuestions)
        assertTrue(state.canStart)

        // Unknown deck ids are treated as no selection while preserving the raw count.
        viewModel.onSelectDeck(999L)
        state = viewModel.uiState.value
        assertNull(state.selectedDeckId)
        assertNull(state.selectedDeck)
        assertEquals(0, state.maxQuestions)
        assertFalse(state.canStart)
    }

    @Test
    fun selectingIneligibleDeckAtDefaultCountDoesNotClampOrStart() = runTest(mainDispatcherRule.dispatcher) {
        repository.setDecks(
            listOf(deckOption(5L, eligible = 5, distinct = 2, canGenerate = false)),
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSelectDeck(5L)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(5L, state.selectedDeckId)
        assertEquals(QuizRules.DEFAULT_QUESTION_COUNT, state.questionCount)
        assertEquals(0, state.maxQuestions)
        assertFalse(state.canStart)
    }

    @Test
    fun loadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeDecksFailure = DataAccessException("deck load failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.loadFailed)
        assertFalse(state.isEmpty)
        assertTrue(state.decks.isEmpty())
        assertFalse(state.canStart)

        repository.observeDecksFailure = null
        repository.setDecks(listOf(deckOption(1L)))
        viewModel.onRetry()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertFalse(state.isLoading)
        assertEquals(1, state.decks.size)
        assertFalse(state.isEmpty)
        assertNull(state.selectedDeckId)
        assertEquals(2, repository.startObservingDecksCalls)
    }

    @Test
    fun deckUpdatesRemoveStaleSelectionAndClampQuestionCount() = runTest(mainDispatcherRule.dispatcher) {
        repository.setDecks(
            listOf(
                deckOption(1L, eligible = 8, distinct = 8),
                deckOption(2L, eligible = 4, distinct = 4),
            ),
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSelectDeck(1L)
        viewModel.onIncrementQuestionCount()
        viewModel.onIncrementQuestionCount()
        advanceUntilIdle()
        assertEquals(7, viewModel.uiState.value.questionCount)

        // Deck remains available but now has fewer eligible questions; count is clamped.
        repository.setDecks(
            listOf(
                deckOption(1L, eligible = 3, distinct = 4),
                deckOption(2L, eligible = 4, distinct = 4),
            ),
        )
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertEquals(1L, state.selectedDeckId)
        assertEquals(3, state.questionCount)
        assertEquals(3, state.maxQuestions)
        assertTrue(state.canStart)

        // Selected deck disappears: selection clears and start is disabled.
        repository.setDecks(listOf(deckOption(2L)))
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertNull(state.selectedDeckId)
        assertNull(state.selectedDeck)
        assertEquals(0, state.maxQuestions)
        assertFalse(state.canStart)
    }
}
