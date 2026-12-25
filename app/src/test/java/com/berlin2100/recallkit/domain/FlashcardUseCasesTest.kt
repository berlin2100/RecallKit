package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.usecase.CreateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateFlashcardUseCase
import com.berlin2100.recallkit.testing.FakeFlashcardRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardUseCasesTest {

    private val repository = FakeFlashcardRepository()

    private suspend fun validationError(block: suspend () -> Unit): ValidationError {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        return (error as ValidationException).error
    }

    @Test
    fun createFlashcardTrimsInputAndDelegates() = runTest {
        val id = CreateFlashcardUseCase(repository)(5L, "  What is DNA?  ", "  Genetic material  ")

        assertEquals(1L, id)
        assertEquals(
            listOf(Triple(5L, "What is DNA?", "Genetic material")),
            repository.createdFlashcards,
        )
    }

    @Test
    fun createFlashcardRejectsInvalidDeckBlankQuestionAndBlankAnswer() = runTest {
        val deckError = validationError {
            CreateFlashcardUseCase(repository)(0L, "Question", "Answer")
        }
        val questionError = validationError {
            CreateFlashcardUseCase(repository)(1L, "   ", "Answer")
        }
        val answerError = validationError {
            CreateFlashcardUseCase(repository)(1L, "Question", "  ")
        }

        assertEquals(ValidationError.INVALID_DECK_ID, deckError)
        assertEquals(ValidationError.BLANK_QUESTION, questionError)
        assertEquals(ValidationError.BLANK_ANSWER, answerError)
        assertTrue(repository.createdFlashcards.isEmpty())
    }

    @Test
    fun updateFlashcardTrimsInputAndDelegates() = runTest {
        UpdateFlashcardUseCase(repository)(9L, " New question ", " New answer ")

        assertEquals(
            listOf(Triple(9L, "New question", "New answer")),
            repository.updatedFlashcards,
        )
    }

    @Test
    fun updateFlashcardRejectsInvalidIdAndBlankFields() = runTest {
        val idError = validationError {
            UpdateFlashcardUseCase(repository)(0L, "Question", "Answer")
        }
        val questionError = validationError {
            UpdateFlashcardUseCase(repository)(9L, " ", "Answer")
        }
        val answerError = validationError {
            UpdateFlashcardUseCase(repository)(9L, "Question", "\n\t")
        }

        assertEquals(ValidationError.INVALID_FLASHCARD_ID, idError)
        assertEquals(ValidationError.BLANK_QUESTION, questionError)
        assertEquals(ValidationError.BLANK_ANSWER, answerError)
        assertTrue(repository.updatedFlashcards.isEmpty())
    }

    @Test
    fun deleteFlashcardDelegatesAndRejectsInvalidId() = runTest {
        DeleteFlashcardUseCase(repository)(11L)
        val error = validationError { DeleteFlashcardUseCase(repository)(-2L) }

        assertEquals(listOf(11L), repository.deletedFlashcardIds)
        assertEquals(ValidationError.INVALID_FLASHCARD_ID, error)
    }

    @Test
    fun getFlashcardsReturnsEmptyForInvalidDeckId() = runTest {
        val cards = GetFlashcardsUseCase(repository)(0L).first()

        assertTrue(cards.isEmpty())
    }

    @Test
    fun getFlashcardsDelegatesForValidDeckId() = runTest {
        val card = Flashcard(2L, 8L, "Q", "A", 100L, 100L)
        repository.seed(card)

        val result = GetFlashcardsUseCase(repository)(8L).first()

        assertEquals(listOf(card), result)
        assertTrue(GetFlashcardsUseCase(repository)(9L).first().isEmpty())
    }

    @Test
    fun getFlashcardReturnsNullForInvalidIdAndDelegatesOtherwise() = runTest {
        val card = Flashcard(2L, 8L, "Q", "A", 100L, 100L)
        repository.seed(card)

        assertNull(GetFlashcardUseCase(repository)(0L).first())
        assertEquals(card, GetFlashcardUseCase(repository)(2L).first())
        assertNull(GetFlashcardUseCase(repository)(999L).first())
    }
}
