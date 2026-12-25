package com.berlin2100.recallkit.feature.flashcards

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.model.CardReviewFilter
import com.berlin2100.recallkit.domain.model.CardSortOption
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.SortDirection
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckCardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateDeckUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
import com.berlin2100.recallkit.testing.FakeFlashcardRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeckDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val deckRepository = FakeDeckRepository()
    private val flashcardRepository = FakeFlashcardRepository()

    private var now = 1_000L

    private fun createViewModel(deckId: Long = 1L) = DeckDetailsViewModel(
        deckId = deckId,
        getDeckUseCase = GetDeckUseCase(deckRepository),
        getDeckCardsUseCase = GetDeckCardsUseCase(flashcardRepository),
        updateDeckUseCase = UpdateDeckUseCase(deckRepository),
        deleteDeckUseCase = DeleteDeckUseCase(deckRepository),
        deleteFlashcardUseCase = DeleteFlashcardUseCase(flashcardRepository),
        timeProvider = { now },
    )

    private fun seedDeck(id: Long = 1L, title: String = "Biology"): Deck {
        val deck = Deck(id, title, "Cells", createdAt = 1L, updatedAt = 2L)
        deckRepository.seed(DeckSummary(deck, cardCount = 0))
        return deck
    }

    private fun seedCard(id: Long, deckId: Long = 1L): Flashcard {
        val card = Flashcard(id, deckId, "Q$id", "A$id", createdAt = id, updatedAt = id)
        flashcardRepository.seed(card)
        return card
    }

    private fun seedScheduledCard(
        id: Long,
        question: String,
        createdAt: Long,
        dueAt: Long,
        hasReviewHistory: Boolean,
        deckId: Long = 1L,
    ): Flashcard {
        val card = Flashcard(id, deckId, question, "A$id", createdAt = createdAt, updatedAt = createdAt)
        flashcardRepository.seed(
            card = card,
            dueAt = dueAt,
            hasReviewHistory = hasReviewHistory,
        )
        return card
    }

    @Test
    fun loadsDeckAndItsCards() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(1L)
        seedCard(2L)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isDeckMissing)
        assertEquals("Biology", state.deck?.title)
        assertEquals(listOf(1L, 2L), state.cards.map { it.id })
    }

    @Test
    fun missingDeckIsReportedAsMissing() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(deckId = 55L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDeckMissing)
        assertTrue(viewModel.uiState.value.cards.isEmpty())
    }

    @Test
    fun invalidDeckIdIsReportedAsMissing() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(deckId = -1L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDeckMissing)
    }

    @Test
    fun editDeckTrimsAndUpdatesDeck() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onEditDeckClick()
        assertEquals(1L, viewModel.uiState.value.editor?.deckId)
        viewModel.onTitleChange("  Cell Biology ")
        viewModel.onDescriptionChange(" Organelles ")
        viewModel.onSaveDeck()
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(1L, "Cell Biology", "Organelles")),
            deckRepository.updatedDecks,
        )
        assertNull(viewModel.uiState.value.editor)
    }

    @Test
    fun editDeckBlankTitleShowsValidationError() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onEditDeckClick()
        viewModel.onTitleChange("  ")
        viewModel.onSaveDeck()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.editor)
        assertEquals(
            ValidationError.BLANK_DECK_TITLE,
            viewModel.uiState.value.editor?.titleError,
        )
        assertTrue(deckRepository.updatedDecks.isEmpty())
    }

    @Test
    fun deletingDeckSignalsNavigationAfterSuccess() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteDeckRequest()
        assertTrue(viewModel.uiState.value.deckPendingDeletion)
        viewModel.onConfirmDeleteDeck()
        advanceUntilIdle()

        assertEquals(listOf(1L), deckRepository.deletedDeckIds)
        assertTrue(viewModel.uiState.value.deckDeleted)
        viewModel.onDeckDeletedHandled()
        assertFalse(viewModel.uiState.value.deckDeleted)
    }

    @Test
    fun deleteDeckFailureShowsOperationErrorAndDoesNotNavigate() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        deckRepository.deleteFailure = DataAccessException("delete failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteDeckRequest()
        viewModel.onConfirmDeleteDeck()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.operationFailed)
        assertFalse(viewModel.uiState.value.deckDeleted)
    }

    @Test
    fun deleteCardRequiresConfirmationAndDeletesCard() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        val card = seedCard(7L)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteCardRequest(card)
        assertEquals(card, viewModel.uiState.value.cardPendingDeletion)

        viewModel.onConfirmDeleteCard()
        advanceUntilIdle()

        assertEquals(listOf(7L), flashcardRepository.deletedFlashcardIds)
        assertNull(viewModel.uiState.value.cardPendingDeletion)
        assertTrue(viewModel.uiState.value.cards.isEmpty())
    }

    @Test
    fun loadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        deckRepository.observeFailure = DataAccessException("load failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        deckRepository.observeFailure = null
        viewModel.onRetry()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals("Biology", viewModel.uiState.value.deck?.title)
    }

    @Test
    fun filtersCardsByReviewStatusWhilePreservingTotalCount() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        now = 1_000L
        seedScheduledCard(1L, "Due reviewed", 10L, dueAt = 900L, hasReviewHistory = true)
        seedScheduledCard(2L, "Due new", 20L, dueAt = 1_000L, hasReviewHistory = false)
        seedScheduledCard(3L, "Upcoming", 30L, dueAt = 1_500L, hasReviewHistory = true)

        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf(1L, 2L, 3L), viewModel.uiState.value.cards.map { it.id })
        assertEquals(3, viewModel.uiState.value.totalCardCount)
        assertFalse(viewModel.uiState.value.hasActiveFilter)

        viewModel.onFilterSelected(CardReviewFilter.DUE)
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), viewModel.uiState.value.cards.map { it.id })
        assertEquals(3, viewModel.uiState.value.totalCardCount)
        assertTrue(viewModel.uiState.value.hasActiveFilter)

        viewModel.onFilterSelected(CardReviewFilter.UPCOMING)
        advanceUntilIdle()
        assertEquals(listOf(3L), viewModel.uiState.value.cards.map { it.id })

        viewModel.onFilterSelected(CardReviewFilter.NO_REVIEW_HISTORY)
        advanceUntilIdle()
        assertEquals(listOf(2L), viewModel.uiState.value.cards.map { it.id })

        viewModel.onFilterSelected(CardReviewFilter.ALL)
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L, 3L), viewModel.uiState.value.cards.map { it.id })
    }

    @Test
    fun sortsCardsByQuestionAndNextReviewDateInBothDirections() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        now = 1_000L
        seedScheduledCard(1L, "Zebra", 10L, dueAt = 300L, hasReviewHistory = true)
        seedScheduledCard(2L, "apple", 30L, dueAt = 100L, hasReviewHistory = false)
        seedScheduledCard(3L, "Mango", 20L, dueAt = 200L, hasReviewHistory = true)

        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(CardSortOption.CREATION_ORDER, viewModel.uiState.value.sortOption)
        assertEquals(SortDirection.ASCENDING, viewModel.uiState.value.sortDirection)
        assertEquals(listOf(1L, 3L, 2L), viewModel.uiState.value.cards.map { it.id })

        viewModel.onSortOptionSelected(CardSortOption.QUESTION_ALPHABETICAL)
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L), viewModel.uiState.value.cards.map { it.id })

        viewModel.onToggleSortDirection()
        advanceUntilIdle()
        assertEquals(SortDirection.DESCENDING, viewModel.uiState.value.sortDirection)
        assertEquals(listOf(1L, 3L, 2L), viewModel.uiState.value.cards.map { it.id })

        viewModel.onSortOptionSelected(CardSortOption.NEXT_REVIEW_DATE)
        viewModel.onToggleSortDirection()
        advanceUntilIdle()
        assertEquals(SortDirection.ASCENDING, viewModel.uiState.value.sortDirection)
        assertEquals(listOf(2L, 3L, 1L), viewModel.uiState.value.cards.map { it.id })
    }

    @Test
    fun filterMatchingNoCardsShowsEmptyListWithActiveFilter() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        now = 1_000L
        seedScheduledCard(1L, "Reviewed future", 10L, dueAt = 5_000L, hasReviewHistory = true)

        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onFilterSelected(CardReviewFilter.NO_REVIEW_HISTORY)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.cards.isEmpty())
        assertEquals(1, viewModel.uiState.value.totalCardCount)
        assertTrue(viewModel.uiState.value.hasActiveFilter)
    }

    @Test
    fun cardLoadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck()
        seedCard(1L)
        flashcardRepository.observeFailure = DataAccessException("cards failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        flashcardRepository.observeFailure = null
        viewModel.onRetry()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals(listOf(1L), viewModel.uiState.value.cards.map { it.id })
    }
}
