package com.berlin2100.recallkit.feature.flashcards

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardsUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
import com.berlin2100.recallkit.testing.FakeFlashcardRepository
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
class FlashcardStudyViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val deckRepository = FakeDeckRepository()
    private val flashcardRepository = FakeFlashcardRepository()

    private fun createViewModel(deckId: Long = 1L) = FlashcardStudyViewModel(
        deckId = deckId,
        getDeckUseCase = GetDeckUseCase(deckRepository),
        getFlashcardsUseCase = GetFlashcardsUseCase(flashcardRepository),
    )

    private fun seedDeck(id: Long = 1L) {
        deckRepository.seed(
            DeckSummary(
                deck = Deck(id, "Biology", "Cells", 1L, 1L),
                cardCount = 2,
            ),
        )
    }

    private fun seedCard(id: Long, deckId: Long = 1L, order: Long = id): Flashcard {
        val card = Flashcard(id, deckId, "Question $id", "Answer $id", order, order)
        flashcardRepository.seed(card)
        return card
    }

    @Test
    fun revealsAnswerAndNavigatesBetweenCards() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(1L, order = 10L)
        seedCard(2L, order = 20L)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals("Biology", state.deck?.title)
        assertEquals(2, state.cards.size)
        assertEquals(0, state.currentIndex)
        assertEquals("Question 1", state.currentCard?.question)
        assertFalse(state.isAnswerRevealed)
        assertFalse(state.hasPrevious)
        assertTrue(state.hasNext)

        viewModel.onToggleAnswer()
        state = viewModel.uiState.value
        assertTrue(state.isAnswerRevealed)

        viewModel.onNextCard()
        state = viewModel.uiState.value
        assertEquals(1, state.currentIndex)
        assertEquals("Question 2", state.currentCard?.question)
        assertFalse(state.isAnswerRevealed)
        assertTrue(state.hasPrevious)
        assertFalse(state.hasNext)

        viewModel.onToggleAnswer()
        assertTrue(viewModel.uiState.value.isAnswerRevealed)

        viewModel.onPreviousCard()
        state = viewModel.uiState.value
        assertEquals(0, state.currentIndex)
        assertFalse(state.isAnswerRevealed)
    }

    @Test
    fun emptyDeckIsNotMissingAndHasNoCurrentCard() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isDeckMissing)
        assertTrue(state.cards.isEmpty())
        assertNull(state.currentCard)
        assertEquals(0, state.currentIndex)
        assertFalse(state.isAnswerRevealed)
    }

    @Test
    fun missingOrInvalidDeckIsReportedAsMissing() = runTest(mainDispatcherRule.dispatcher) {
        val missing = createViewModel(deckId = 77L)
        backgroundScope.launch { missing.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(missing.uiState.value.isDeckMissing)

        val invalid = createViewModel(deckId = 0L)
        backgroundScope.launch { invalid.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(invalid.uiState.value.isDeckMissing)
    }

    @Test
    fun navigationAtBoundsIsSafe() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(1L)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onPreviousCard()
        viewModel.onNextCard()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.currentIndex)
    }

    @Test
    fun indexIsClampedWhenCardListShrinks() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(1L, order = 10L)
        seedCard(2L, order = 20L)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onNextCard()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.currentIndex)

        flashcardRepository.remove(2L)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.cards.size)
        assertEquals(0, state.currentIndex)
        assertEquals(1L, state.currentCard?.id)
    }

    @Test
    fun loadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(1L)
        deckRepository.observeFailure = DataAccessException("load failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        deckRepository.observeFailure = null
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(1, state.cards.size)
        assertEquals("Question 1", state.currentCard?.question)
    }
}
