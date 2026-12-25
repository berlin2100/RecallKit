package com.berlin2100.recallkit.feature.flashcards

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.usecase.CreateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateFlashcardUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
import com.berlin2100.recallkit.testing.FakeFlashcardRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlashcardEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val deckRepository = FakeDeckRepository()
    private val flashcardRepository = FakeFlashcardRepository()

    private fun createViewModel(
        deckId: Long = 1L,
        flashcardId: Long? = null,
    ) = FlashcardEditorViewModel(
        deckId = deckId,
        flashcardId = flashcardId,
        getDeckUseCase = GetDeckUseCase(deckRepository),
        getFlashcardUseCase = GetFlashcardUseCase(flashcardRepository),
        createFlashcardUseCase = CreateFlashcardUseCase(flashcardRepository),
        updateFlashcardUseCase = UpdateFlashcardUseCase(flashcardRepository),
    )

    private fun seedDeck(id: Long = 1L) {
        deckRepository.seed(
            DeckSummary(
                deck = Deck(id, "Biology", "Cells", 1L, 1L),
                cardCount = 0,
            ),
        )
    }

    private fun seedCard(id: Long, deckId: Long = 1L): Flashcard {
        val card = Flashcard(id, deckId, "Old question", "Old answer", 10L, 10L)
        flashcardRepository.seed(card)
        return card
    }

    @Test
    fun newCardLoadsDeckTitleAndSavesTrimmedValues() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("Biology", viewModel.uiState.value.deckTitle)

        viewModel.onQuestionChange("  What is a cell?  ")
        viewModel.onAnswerChange("  The basic unit of life  ")
        viewModel.onSave()
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(1L, "What is a cell?", "The basic unit of life")),
            flashcardRepository.createdFlashcards,
        )
        assertTrue(viewModel.uiState.value.saved)
        assertFalse(viewModel.uiState.value.isSaving)

        viewModel.onSavedHandled()
        assertFalse(viewModel.uiState.value.saved)
    }

    @Test
    fun blankQuestionShowsValidationError() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onQuestionChange("   ")
        viewModel.onAnswerChange("Answer")
        viewModel.onSave()
        advanceUntilIdle()

        assertEquals(ValidationError.BLANK_QUESTION, viewModel.uiState.value.questionError)
        assertNull(viewModel.uiState.value.answerError)
        assertTrue(flashcardRepository.createdFlashcards.isEmpty())
        assertFalse(viewModel.uiState.value.saved)
    }

    @Test
    fun blankAnswerShowsValidationError() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onQuestionChange("Question")
        viewModel.onAnswerChange("  ")
        viewModel.onSave()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.questionError)
        assertEquals(ValidationError.BLANK_ANSWER, viewModel.uiState.value.answerError)
        assertTrue(flashcardRepository.createdFlashcards.isEmpty())
    }

    @Test
    fun editingExistingCardPrefillsFieldsAndUpdatesCard() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(5L)
        val viewModel = createViewModel(flashcardId = 5L)
        advanceUntilIdle()

        assertEquals("Old question", viewModel.uiState.value.question)
        assertEquals("Old answer", viewModel.uiState.value.answer)
        assertFalse(viewModel.uiState.value.cardMissing)

        viewModel.onQuestionChange(" New question ")
        viewModel.onAnswerChange(" New answer ")
        viewModel.onSave()
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(5L, "New question", "New answer")),
            flashcardRepository.updatedFlashcards,
        )
        assertTrue(viewModel.uiState.value.saved)
    }

    @Test
    fun missingCardIsReportedAsCardMissing() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel(flashcardId = 404L)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.cardMissing)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("Biology", viewModel.uiState.value.deckTitle)
    }

    @Test
    fun cardBelongingToAnotherDeckIsReportedAsCardMissing() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(id = 1L)
        seedCard(id = 5L, deckId = 2L)
        val viewModel = createViewModel(deckId = 1L, flashcardId = 5L)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.cardMissing)
    }

    @Test
    fun missingDeckIsReportedAsDeckMissing() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(deckId = 99L)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.deckMissing)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun invalidIdsAreHandledSafely() = runTest(mainDispatcherRule.dispatcher) {
        val invalidDeck = createViewModel(deckId = -1L)
        advanceUntilIdle()
        assertTrue(invalidDeck.uiState.value.deckMissing)

        val invalidCard = createViewModel(deckId = 1L, flashcardId = 0L)
        advanceUntilIdle()
        assertTrue(invalidCard.uiState.value.cardMissing)
    }

    @Test
    fun saveFailureShowsInlineErrorWithoutNavigating() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        flashcardRepository.createFailure = DataAccessException("save failed")
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onQuestionChange("Question")
        viewModel.onAnswerChange("Answer")
        viewModel.onSave()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.saved)
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun loadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        deckRepository.observeFailure = DataAccessException("load failed")
        val viewModel = createViewModel(flashcardId = 5L)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        deckRepository.observeFailure = null
        seedCard(5L)
        viewModel.onRetry()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals("Old question", viewModel.uiState.value.question)
    }
}
