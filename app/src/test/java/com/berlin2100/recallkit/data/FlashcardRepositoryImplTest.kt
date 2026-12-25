package com.berlin2100.recallkit.data

import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.data.repository.FlashcardRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.testing.FakeFlashcardDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardRepositoryImplTest {

    private val dao = FakeFlashcardDao()
    private var now = 2_000L
    private val repository = FlashcardRepositoryImpl(dao, timeProvider = { now })

    @Test
    fun observeFlashcardsMapsEntitiesForDeckInCreationOrder() = runTest {
        dao.seed(
            FlashcardEntity(1L, 10L, "Second", "A2", createdAt = 20L, updatedAt = 20L),
            FlashcardEntity(2L, 10L, "First", "A1", createdAt = 10L, updatedAt = 10L),
            FlashcardEntity(3L, 20L, "Other deck", "A3", createdAt = 5L, updatedAt = 5L),
        )

        val result = repository.observeFlashcards(10L).first()

        assertEquals(listOf(2L, 1L), result.map { it.id })
        assertEquals("First", result.first().question)
        assertEquals("A1", result.first().answer)
        assertEquals(10L, result.first().deckId)
    }

    @Test
    fun observeFlashcardMapsSingleEntityAndNullWhenMissing() = runTest {
        dao.seed(FlashcardEntity(4L, 1L, "Q", "A", 7L, 8L))

        val card = repository.observeFlashcard(4L).first()
        assertEquals("Q", card?.question)
        assertEquals(8L, card?.updatedAt)
        assertNull(repository.observeFlashcard(500L).first())
    }

    @Test
    fun createFlashcardRequiresExistingDeck() = runTest {
        val error = runCatching {
            repository.createFlashcard(42L, "Question", "Answer")
        }.exceptionOrNull()

        assertTrue(error is NotFoundException)
        assertEquals(0, dao.insertCalls)
    }

    @Test
    fun createFlashcardInsertsTrimmedValuesWithTimestamps() = runTest {
        dao.addDeck(1L)
        now = 8_000L

        val id = repository.createFlashcard(1L, "Question", "Answer")

        assertEquals(1L, id)
        val inserted = requireNotNull(dao.lastInserted)
        assertEquals(1L, inserted.deckId)
        assertEquals("Question", inserted.question)
        assertEquals("Answer", inserted.answer)
        assertEquals(8_000L, inserted.createdAt)
        assertEquals(8_000L, inserted.updatedAt)
        assertEquals(1, dao.initialStateCalls)
        assertEquals(8_000L, dao.initialReviewStateNow(1L))
    }

    @Test
    fun createFlashcardRollsBackWhenInitialReviewStateFails() = runTest {
        dao.addDeck(1L)
        dao.initialStateFailure = IllegalStateException("state insert failed")

        val error = runCatching {
            repository.createFlashcard(1L, "Question", "Answer")
        }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
        assertTrue(dao.snapshot().isEmpty())
        assertNull(dao.initialReviewStateNow(1L))
    }

    @Test
    fun updateFlashcardPreservesInitialReviewState() = runTest {
        dao.addDeck(1L)
        now = 3_000L
        val id = repository.createFlashcard(1L, "Old Q", "Old A")
        now = 9_000L

        repository.updateFlashcard(id, "New Q", "New A")

        assertEquals(1, dao.initialStateCalls)
        assertEquals(3_000L, dao.initialReviewStateNow(id))
        assertEquals("New Q", dao.snapshot().single().question)
    }

    @Test
    fun deleteFlashcardRemovesInitialReviewState() = runTest {
        dao.addDeck(1L)
        now = 3_000L
        val id = repository.createFlashcard(1L, "Q", "A")

        repository.deleteFlashcard(id)

        assertNull(dao.initialReviewStateNow(id))
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun updateFlashcardPreservesCreatedAtAndDeckAndRefreshesUpdatedAt() = runTest {
        dao.seed(FlashcardEntity(3L, 9L, "Old Q", "Old A", createdAt = 50L, updatedAt = 50L))
        now = 7_500L

        repository.updateFlashcard(3L, "New Q", "New A")

        val updated = requireNotNull(dao.snapshot().firstOrNull { it.id == 3L })
        assertEquals(9L, updated.deckId)
        assertEquals("New Q", updated.question)
        assertEquals("New A", updated.answer)
        assertEquals(50L, updated.createdAt)
        assertEquals(7_500L, updated.updatedAt)
    }

    @Test
    fun updateMissingFlashcardThrowsNotFound() = runTest {
        val error = runCatching {
            repository.updateFlashcard(404L, "Q", "A")
        }.exceptionOrNull()

        assertTrue(error is NotFoundException)
        assertEquals(0, dao.updateCalls)
    }

    @Test
    fun updateFlashcardThrowsNotFoundWhenNoRowsChanged() = runTest {
        dao.seed(FlashcardEntity(3L, 9L, "Q", "A", 1L, 1L))
        dao.updateResultOverride = 0

        val error = runCatching {
            repository.updateFlashcard(3L, "Q2", "A2")
        }.exceptionOrNull()

        assertTrue(error is NotFoundException)
    }

    @Test
    fun deleteFlashcardDelegatesToDao() = runTest {
        dao.seed(FlashcardEntity(6L, 1L, "Q", "A", 1L, 1L))

        repository.deleteFlashcard(6L)

        assertEquals(1, dao.deleteCalls)
        assertNull(dao.getFlashcard(6L))
    }

    @Test
    fun insertFailureIsWrappedInDataAccessException() = runTest {
        dao.addDeck(1L)
        dao.insertFailure = IllegalStateException("constraint")

        val error = runCatching {
            repository.createFlashcard(1L, "Q", "A")
        }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }

    @Test
    fun flowFailureIsWrappedInDataAccessException() = runTest {
        dao.observeFailure = IllegalStateException("io error")

        val error = runCatching {
            repository.observeFlashcards(1L).first()
        }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }

    @Test
    fun observeDeckCardsMapsScheduleAndReviewHistoryMetadata() = runTest {
        dao.seed(
            FlashcardEntity(1L, 10L, "Cell", "Unit", createdAt = 5L, updatedAt = 6L),
            FlashcardEntity(2L, 10L, "Atom", "Matter", createdAt = 7L, updatedAt = 8L),
            FlashcardEntity(3L, 20L, "Other deck", "Ignored", createdAt = 1L, updatedAt = 1L),
        )
        dao.setCardOrganization(
            flashcardId = 1L,
            dueAt = 500L,
            lastReviewedAt = 400L,
            hasReviewHistory = true,
        )
        dao.setCardOrganization(
            flashcardId = 2L,
            dueAt = 900L,
            lastReviewedAt = null,
            hasReviewHistory = false,
        )

        val items = repository.observeDeckCards(10L).first()

        assertEquals(listOf(1L, 2L), items.map { it.flashcard.id })
        assertEquals("Cell", items[0].flashcard.question)
        assertEquals(500L, items[0].dueAt)
        assertEquals(400L, items[0].lastReviewedAt)
        assertTrue(items[0].hasReviewHistory)
        assertEquals(900L, items[1].dueAt)
        assertNull(items[1].lastReviewedAt)
        assertEquals(false, items[1].hasReviewHistory)
    }

    @Test
    fun observeDeckCardsWrapsDaoFailureInDataAccessException() = runTest {
        dao.observeFailure = IllegalStateException("io error")

        val error = runCatching {
            repository.observeDeckCards(1L).first()
        }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }
}
