package com.berlin2100.recallkit.feature.flashcards

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSortOption
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.SortDirection
import com.berlin2100.recallkit.domain.usecase.CreateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateDeckUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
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
class DeckListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeckRepository()

    private fun createViewModel(openCreateOnStart: Boolean = false) = DeckListViewModel(
        getDecksUseCase = GetDecksUseCase(repository),
        createDeckUseCase = CreateDeckUseCase(repository),
        updateDeckUseCase = UpdateDeckUseCase(repository),
        deleteDeckUseCase = DeleteDeckUseCase(repository),
        openCreateOnStart = openCreateOnStart,
    )

    private fun deckSummary(
        id: Long,
        title: String,
        description: String = "Description",
        cardCount: Int = 0,
    ) = DeckSummary(
        deck = Deck(id, title, description, createdAt = id, updatedAt = id),
        cardCount = cardCount,
    )

    private fun scheduledDeckSummary(
        id: Long,
        title: String,
        createdAt: Long,
        updatedAt: Long,
        cardCount: Int,
    ) = DeckSummary(
        deck = Deck(id, title, "Description", createdAt = createdAt, updatedAt = updatedAt),
        cardCount = cardCount,
    )

    @Test
    fun loadsDecksFromRepository() = runTest(mainDispatcherRule.dispatcher) {
        repository.seed(deckSummary(1L, "Biology", cardCount = 2))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertEquals(1, state.decks.size)
        assertEquals("Biology", state.decks.first().deck.title)
        assertEquals(2, state.decks.first().cardCount)
    }

    @Test
    fun openCreateOnStartShowsEditorAndSavesValidDeck() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(openCreateOnStart = true)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.editor)
        viewModel.onTitleChange("  Biology  ")
        viewModel.onDescriptionChange("  Cells  ")
        viewModel.onSaveDeck()
        advanceUntilIdle()

        assertEquals(listOf("Biology" to "Cells"), repository.createdDecks)
        assertNull(viewModel.uiState.value.editor)
        assertEquals(listOf("Biology"), viewModel.uiState.value.decks.map { it.deck.title })
    }

    @Test
    fun blankDeckTitleShowsValidationErrorWithoutSaving() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(openCreateOnStart = true)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onTitleChange("   ")
        viewModel.onSaveDeck()
        advanceUntilIdle()

        val editor = viewModel.uiState.value.editor
        assertNotNull(editor)
        assertEquals(ValidationError.BLANK_DECK_TITLE, editor?.titleError)
        assertFalse(editor?.isSaving == true)
        assertTrue(repository.createdDecks.isEmpty())
    }

    @Test
    fun editingExistingDeckUpdatesRepository() = runTest(mainDispatcherRule.dispatcher) {
        val summary = deckSummary(1L, "Old title", "Old description")
        repository.seed(summary)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onEditDeckClick(summary)
        assertEquals("Old title", viewModel.uiState.value.editor?.title)
        viewModel.onTitleChange("New title")
        viewModel.onDescriptionChange("New description")
        viewModel.onSaveDeck()
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(1L, "New title", "New description")),
            repository.updatedDecks,
        )
        assertNull(viewModel.uiState.value.editor)
        assertEquals("New title", viewModel.uiState.value.decks.first().deck.title)
    }

    @Test
    fun deleteDeckRequiresConfirmationAndRemovesDeck() = runTest(mainDispatcherRule.dispatcher) {
        val summary = deckSummary(2L, "History", cardCount = 3)
        repository.seed(summary)
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteDeckRequest(summary)
        assertEquals(summary, viewModel.uiState.value.deckPendingDeletion)

        viewModel.onConfirmDelete()
        advanceUntilIdle()

        assertEquals(listOf(2L), repository.deletedDeckIds)
        assertNull(viewModel.uiState.value.deckPendingDeletion)
        assertTrue(viewModel.uiState.value.decks.isEmpty())
    }

    @Test
    fun deleteFailureExposesOperationErrorWhichCanBeDismissed() = runTest(mainDispatcherRule.dispatcher) {
        val summary = deckSummary(2L, "History")
        repository.seed(summary)
        repository.deleteFailure = DataAccessException("delete failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onDeleteDeckRequest(summary)
        viewModel.onConfirmDelete()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.operationFailed)

        viewModel.onOperationErrorShown()
        assertFalse(viewModel.uiState.value.operationFailed)
    }

    @Test
    fun saveFailureKeepsEditorOpenWithInlineError() = runTest(mainDispatcherRule.dispatcher) {
        repository.createFailure = DataAccessException("save failed")
        val viewModel = createViewModel(openCreateOnStart = true)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onTitleChange("Physics")
        viewModel.onSaveDeck()
        advanceUntilIdle()

        val editor = viewModel.uiState.value.editor
        assertNotNull(editor)
        assertTrue(editor?.saveFailed == true)
        assertFalse(editor?.isSaving == true)
        assertFalse(viewModel.uiState.value.operationFailed)
    }

    @Test
    fun loadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeFailure = DataAccessException("load failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.loadFailed)

        repository.observeFailure = null
        repository.seed(deckSummary(1L, "Recovered"))
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertFalse(state.isLoading)
        assertEquals("Recovered", state.decks.single().deck.title)
    }

    @Test
    fun defaultsToRecentlyUpdatedDescending() = runTest(mainDispatcherRule.dispatcher) {
        repository.setDecks(
            listOf(
                scheduledDeckSummary(1L, "Old", createdAt = 100L, updatedAt = 100L, cardCount = 1),
                scheduledDeckSummary(2L, "Newest", createdAt = 50L, updatedAt = 300L, cardCount = 1),
                scheduledDeckSummary(3L, "Middle", createdAt = 200L, updatedAt = 200L, cardCount = 1),
            ),
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(DeckSortOption.UPDATED_DATE, state.sortOption)
        assertEquals(SortDirection.DESCENDING, state.sortDirection)
        assertEquals(listOf(2L, 3L, 1L), state.decks.map { it.deck.id })
    }

    @Test
    fun sortsDecksByAlphabeticalCreationDateAndCardCount() = runTest(mainDispatcherRule.dispatcher) {
        repository.setDecks(
            listOf(
                scheduledDeckSummary(1L, "Zebra", createdAt = 30L, updatedAt = 10L, cardCount = 1),
                scheduledDeckSummary(2L, "apple", createdAt = 10L, updatedAt = 30L, cardCount = 3),
                scheduledDeckSummary(3L, "Mango", createdAt = 20L, updatedAt = 20L, cardCount = 2),
            ),
        )
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSortOptionSelected(DeckSortOption.ALPHABETICAL)
        advanceUntilIdle()
        assertEquals(
            listOf("Zebra", "Mango", "apple"),
            viewModel.uiState.value.decks.map { it.deck.title },
        )

        viewModel.onToggleSortDirection()
        advanceUntilIdle()
        assertEquals(SortDirection.ASCENDING, viewModel.uiState.value.sortDirection)
        assertEquals(
            listOf("apple", "Mango", "Zebra"),
            viewModel.uiState.value.decks.map { it.deck.title },
        )

        viewModel.onSortOptionSelected(DeckSortOption.CREATION_DATE)
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L), viewModel.uiState.value.decks.map { it.deck.id })
        viewModel.onToggleSortDirection()
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L, 2L), viewModel.uiState.value.decks.map { it.deck.id })

        viewModel.onSortOptionSelected(DeckSortOption.CARD_COUNT)
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L), viewModel.uiState.value.decks.map { it.deck.id })
    }

    @Test
    fun sortingDoesNotMutateStoredDecks() = runTest(mainDispatcherRule.dispatcher) {
        val first = scheduledDeckSummary(1L, "Zebra", 30L, 30L, 1)
        val second = scheduledDeckSummary(2L, "apple", 10L, 10L, 2)
        repository.setDecks(listOf(first, second))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onSortOptionSelected(DeckSortOption.ALPHABETICAL)
        advanceUntilIdle()

        assertEquals(listOf("Zebra", "apple"), viewModel.uiState.value.decks.map { it.deck.title })
        assertEquals(listOf(first, second), repository.decksFlow.value)
        assertTrue(repository.deletedDeckIds.isEmpty())
        assertTrue(repository.updatedDecks.isEmpty())
    }
}
