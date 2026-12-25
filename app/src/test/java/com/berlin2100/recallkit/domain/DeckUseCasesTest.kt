package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.usecase.CreateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateDeckUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckUseCasesTest {

    private val repository = FakeDeckRepository()

    private suspend fun validationError(block: suspend () -> Unit): ValidationError {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        return (error as ValidationException).error
    }

    @Test
    fun createDeckTrimsInputAndDelegatesToRepository() = runTest {
        val id = CreateDeckUseCase(repository)("  Biology  ", "  Cells and genes  ")

        assertEquals(1L, id)
        assertEquals(listOf("Biology" to "Cells and genes"), repository.createdDecks)
    }

    @Test
    fun createDeckRejectsBlankTitle() = runTest {
        val error = validationError {
            CreateDeckUseCase(repository)("   ", "Description")
        }

        assertEquals(ValidationError.BLANK_DECK_TITLE, error)
        assertTrue(repository.createdDecks.isEmpty())
    }

    @Test
    fun updateDeckTrimsInputAndDelegates() = runTest {
        UpdateDeckUseCase(repository)(7L, "  Updated title ", "  Updated description ")

        assertEquals(
            listOf(Triple(7L, "Updated title", "Updated description")),
            repository.updatedDecks,
        )
    }

    @Test
    fun updateDeckRejectsBlankTitleAndInvalidId() = runTest {
        val blankError = validationError {
            UpdateDeckUseCase(repository)(7L, " ", "Description")
        }
        val idError = validationError {
            UpdateDeckUseCase(repository)(0L, "Title", "Description")
        }

        assertEquals(ValidationError.BLANK_DECK_TITLE, blankError)
        assertEquals(ValidationError.INVALID_DECK_ID, idError)
        assertTrue(repository.updatedDecks.isEmpty())
    }

    @Test
    fun deleteDeckDelegatesAndRejectsInvalidId() = runTest {
        DeleteDeckUseCase(repository)(3L)
        val error = validationError { DeleteDeckUseCase(repository)(-1L) }

        assertEquals(listOf(3L), repository.deletedDeckIds)
        assertEquals(ValidationError.INVALID_DECK_ID, error)
    }

    @Test
    fun getDecksReturnsRepositoryFlow() = runTest {
        val summary = DeckSummary(
            deck = Deck(1L, "Math", "Algebra", 10L, 10L),
            cardCount = 4,
        )
        repository.seed(summary)

        val result = GetDecksUseCase(repository)().first()

        assertEquals(listOf(summary), result)
    }

    @Test
    fun getDeckReturnsNullForInvalidIdWithoutQueryingRepository() = runTest {
        assertNull(GetDeckUseCase(repository)(0L).first())
        assertNull(GetDeckUseCase(repository)(-5L).first())
        assertTrue(repository.observedDeckIds.isEmpty())
    }

    @Test
    fun getDeckDelegatesForValidId() = runTest {
        val deck = Deck(4L, "History", "Dates", 10L, 20L)
        repository.seed(DeckSummary(deck, cardCount = 0))

        assertEquals(deck, GetDeckUseCase(repository)(4L).first())
        assertEquals(listOf(4L), repository.observedDeckIds)
    }
}
