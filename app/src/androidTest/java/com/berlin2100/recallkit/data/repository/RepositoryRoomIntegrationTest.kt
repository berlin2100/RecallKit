package com.berlin2100.recallkit.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.core.database.RecallKitDatabase
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.usecase.CreateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.CreateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateFlashcardUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented end-to-end tests that run real Room DAOs under the production
 * repositories and domain use cases.
 */
@RunWith(AndroidJUnit4::class)
class RepositoryRoomIntegrationTest {

    private lateinit var database: RecallKitDatabase
    private lateinit var deckRepository: DeckRepositoryImpl
    private lateinit var flashcardRepository: FlashcardRepositoryImpl

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            RecallKitDatabase::class.java,
        ).build()
        deckRepository = DeckRepositoryImpl(database.deckDao())
        flashcardRepository = FlashcardRepositoryImpl(database.flashcardDao())
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun deckAndCardLifecycleWorksThroughUseCasesAndRoom() = runBlocking {
        var now = 1_000L
        val timedDeckRepository = DeckRepositoryImpl(database.deckDao()) { now }
        val timedCardRepository = FlashcardRepositoryImpl(database.flashcardDao()) { now }
        val getDecks = GetDecksUseCase(timedDeckRepository)
        val getDeck = GetDeckUseCase(timedDeckRepository)
        val createDeck = CreateDeckUseCase(timedDeckRepository)
        val updateDeck = UpdateDeckUseCase(timedDeckRepository)
        val createCard = CreateFlashcardUseCase(timedCardRepository)
        val getCards = GetFlashcardsUseCase(timedCardRepository)
        val getCard = GetFlashcardUseCase(timedCardRepository)
        val updateCard = UpdateFlashcardUseCase(timedCardRepository)
        val deleteCard = DeleteFlashcardUseCase(timedCardRepository)

        val deckId = createDeck("  Biology  ", "  Cells and genes  ")
        now = 2_000L
        val cardId = createCard(deckId, "  What is a cell?  ", "  Basic unit of life  ")

        var summary = getDecks().first().single()
        assertEquals(deckId, summary.deck.id)
        assertEquals("Biology", summary.deck.title)
        assertEquals("Cells and genes", summary.deck.description)
        assertEquals(1, summary.cardCount)
        assertEquals(1_000L, summary.deck.createdAt)
        assertEquals(1_000L, summary.deck.updatedAt)

        var card = requireNotNull(getCard(cardId).first())
        assertEquals("What is a cell?", card.question)
        assertEquals("Basic unit of life", card.answer)
        assertEquals(2_000L, card.createdAt)

        now = 3_000L
        updateDeck(deckId, "Cell Biology", "Organelles")
        summary = getDecks().first().single()
        assertEquals("Cell Biology", summary.deck.title)
        assertEquals("Organelles", summary.deck.description)
        assertEquals(1_000L, summary.deck.createdAt)
        assertEquals(3_000L, summary.deck.updatedAt)

        now = 4_000L
        updateCard(cardId, "What is the nucleus?", "Stores DNA")
        card = requireNotNull(getCard(cardId).first())
        assertEquals("What is the nucleus?", card.question)
        assertEquals("Stores DNA", card.answer)
        assertEquals(2_000L, card.createdAt)
        assertEquals(4_000L, card.updatedAt)
        assertEquals(1, getCards(deckId).first().size)

        now = 5_000L
        deleteCard(cardId)
        assertNull(getCard(cardId).first())
        assertTrue(getCards(deckId).first().isEmpty())
        assertEquals(0, getDecks().first().single().cardCount)
        assertEquals("Cell Biology", requireNotNull(getDeck(deckId).first()).title)
    }

    @Test
    fun deletingDeckRemovesItAndCascadesToCards() = runBlocking {
        val deckId = CreateDeckUseCase(deckRepository)("Temporary deck", "")
        val cardId = CreateFlashcardUseCase(flashcardRepository)(deckId, "Q", "A")

        DeleteDeckUseCase(deckRepository)(deckId)

        assertNull(GetDeckUseCase(deckRepository)(deckId).first())
        assertTrue(GetDecksUseCase(deckRepository)().first().isEmpty())
        assertNull(GetFlashcardUseCase(flashcardRepository)(cardId).first())
        assertTrue(GetFlashcardsUseCase(flashcardRepository)(deckId).first().isEmpty())
    }

    @Test
    fun creatingCardForMissingDeckFailsWithNotFound() = runBlocking {
        val error = runCatching {
            CreateFlashcardUseCase(flashcardRepository)(404L, "Question", "Answer")
        }.exceptionOrNull()

        assertTrue("Expected NotFoundException but was $error", error is NotFoundException)
        assertTrue(database.flashcardDao().observeFlashcards(404L).first().isEmpty())
    }

    @Test
    fun updatingMissingDeckOrCardFailsWithNotFound() = runBlocking {
        val deckError = runCatching {
            UpdateDeckUseCase(deckRepository)(404L, "Title", "Description")
        }.exceptionOrNull()
        val cardError = runCatching {
            UpdateFlashcardUseCase(flashcardRepository)(404L, "Question", "Answer")
        }.exceptionOrNull()

        assertTrue("Expected NotFoundException but was $deckError", deckError is NotFoundException)
        assertTrue("Expected NotFoundException but was $cardError", cardError is NotFoundException)
    }

    @Test
    fun dataPersistsAcrossDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "recallkit-reopen-integration-test.db"
        context.deleteDatabase(databaseName)
        try {
            val firstInstance = Room.databaseBuilder(
                context,
                RecallKitDatabase::class.java,
                databaseName,
            )
                .addMigrations(*RecallKitDatabase.MIGRATIONS)
                .build()
            val firstDeckRepository = DeckRepositoryImpl(firstInstance.deckDao())
            val firstCardRepository = FlashcardRepositoryImpl(firstInstance.flashcardDao())
            val deckId = CreateDeckUseCase(firstDeckRepository)("Persistent deck", "Survives reopen")
            CreateFlashcardUseCase(firstCardRepository)(deckId, "Stored question", "Stored answer")
            firstInstance.close()

            val secondInstance = Room.databaseBuilder(
                context,
                RecallKitDatabase::class.java,
                databaseName,
            )
                .addMigrations(*RecallKitDatabase.MIGRATIONS)
                .build()
            try {
                val secondDeckRepository = DeckRepositoryImpl(secondInstance.deckDao())
                val secondCardRepository = FlashcardRepositoryImpl(secondInstance.flashcardDao())

                val deck = GetDeckUseCase(secondDeckRepository)(deckId).first()
                assertNotNull(deck)
                assertEquals("Persistent deck", deck?.title)
                assertEquals("Survives reopen", deck?.description)

                val cards = GetFlashcardsUseCase(secondCardRepository)(deckId).first()
                assertEquals(1, cards.size)
                assertEquals("Stored question", cards.single().question)
                assertEquals("Stored answer", cards.single().answer)

                val summaries = GetDecksUseCase(secondDeckRepository)().first()
                assertEquals(1, summaries.single().cardCount)
            } finally {
                secondInstance.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
