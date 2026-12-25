package com.berlin2100.recallkit.data

import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DeckWithCardCount
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.data.repository.DeckRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.testing.FakeDeckDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckRepositoryImplTest {

    private val dao = FakeDeckDao()
    private var now = 1_000L
    private val repository = DeckRepositoryImpl(dao, timeProvider = { now })

    @Test
    fun observeDecksMapsEntitiesAndCardCountsInOrder() = runTest {
        dao.seed(
            DeckEntity(1L, "Older", "First", createdAt = 10L, updatedAt = 10L),
            DeckEntity(2L, "Newer", "Second", createdAt = 20L, updatedAt = 30L),
        )
        dao.setCardCount(1L, 2)

        val result = repository.observeDecks().first()

        assertEquals(listOf("Newer", "Older"), result.map { it.deck.title })
        assertEquals(listOf(0, 2), result.map { it.cardCount })
        assertEquals("Second", result.first().deck.description)
        assertEquals(20L, result.first().deck.createdAt)
    }

    @Test
    fun observeDeckEmitsNullWhenMissingAndDomainWhenPresent() = runTest {
        dao.seed(DeckEntity(3L, "Chemistry", "Atoms", 5L, 6L))

        assertEquals("Chemistry", repository.observeDeck(3L).first()?.title)
        assertNull(repository.observeDeck(99L).first())
    }

    @Test
    fun createDeckInsertsEntityWithCurrentTimestampsAndReturnsGeneratedId() = runTest {
        now = 4_500L

        val id = repository.createDeck("Physics", "Forces")

        assertEquals(1L, id)
        assertEquals(1, dao.insertCalls)
        val inserted = requireNotNull(dao.lastInserted)
        assertEquals(0L, inserted.id)
        assertEquals("Physics", inserted.title)
        assertEquals("Forces", inserted.description)
        assertEquals(4_500L, inserted.createdAt)
        assertEquals(4_500L, inserted.updatedAt)
    }

    @Test
    fun updateDeckPreservesCreatedAtAndRefreshesUpdatedAt() = runTest {
        dao.seed(DeckEntity(5L, "Old", "Old description", createdAt = 100L, updatedAt = 100L))
        now = 9_000L

        repository.updateDeck(5L, "New", "New description")

        val updated = requireNotNull(dao.snapshot().firstOrNull { it.id == 5L })
        assertEquals("New", updated.title)
        assertEquals("New description", updated.description)
        assertEquals(100L, updated.createdAt)
        assertEquals(9_000L, updated.updatedAt)
        assertEquals(1, dao.updateCalls)
    }

    @Test
    fun updateMissingDeckThrowsNotFound() = runTest {
        val error = runCatching { repository.updateDeck(77L, "Title", "Desc") }.exceptionOrNull()

        assertTrue(error is NotFoundException)
        assertEquals(0, dao.updateCalls)
    }

    @Test
    fun updateDeckThrowsNotFoundWhenDaoReportsNoRowsChanged() = runTest {
        dao.seed(DeckEntity(5L, "Old", "Old description", 100L, 100L))
        dao.updateResultOverride = 0

        val error = runCatching { repository.updateDeck(5L, "New", "Desc") }.exceptionOrNull()

        assertTrue(error is NotFoundException)
    }

    @Test
    fun deleteDeckDelegatesToDao() = runTest {
        dao.seed(DeckEntity(8L, "Delete me", "", 1L, 1L))

        repository.deleteDeck(8L)

        assertEquals(1, dao.deleteCalls)
        assertNull(dao.getDeck(8L))
    }

    @Test
    fun createFailureIsWrappedInDataAccessException() = runTest {
        dao.insertFailure = IllegalStateException("disk full")

        val error = runCatching { repository.createDeck("Title", "Desc") }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }

    @Test
    fun flowFailureIsWrappedInDataAccessException() = runTest {
        dao.observeFailure = IllegalStateException("corrupt")

        val error = runCatching { repository.observeDecks().first() }.exceptionOrNull()

        assertTrue(error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }

    @Test
    fun mappersConvertEntitiesToDomainModels() {
        val deck = DeckEntity(1L, "T", "D", 10L, 20L).toDomain()
        assertEquals(1L, deck.id)
        assertEquals("T", deck.title)
        assertEquals("D", deck.description)
        assertEquals(10L, deck.createdAt)
        assertEquals(20L, deck.updatedAt)

        val summary = DeckWithCardCount(2L, "T2", "D2", 30L, 40L, 5).toDomain()
        assertEquals(2L, summary.deck.id)
        assertEquals(5, summary.cardCount)

        val card = FlashcardEntity(3L, 1L, "Q", "A", 50L, 60L).toDomain()
        assertEquals(3L, card.id)
        assertEquals(1L, card.deckId)
        assertEquals("Q", card.question)
        assertEquals("A", card.answer)
        assertEquals(50L, card.createdAt)
        assertEquals(60L, card.updatedAt)
    }
}
