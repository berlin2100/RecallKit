package com.berlin2100.recallkit.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.RecallKitDatabase
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.domain.model.CardMatchField
import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.usecase.GetDeckCardsUseCase
import com.berlin2100.recallkit.domain.usecase.SearchUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented verification of Phase 6 read-only Room queries against real
 * SQLite: LIKE escaping/case-insensitivity/Persian matching and the
 * join/projection used for deck card organization.
 *
 * Compiled locally but executed only on a device/emulator.
 */
@RunWith(AndroidJUnit4::class)
class SearchOrganizationRoomIntegrationTest {

    private lateinit var database: RecallKitDatabase
    private lateinit var searchRepository: SearchRepositoryImpl
    private lateinit var flashcardRepository: FlashcardRepositoryImpl

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            RecallKitDatabase::class.java,
        ).build()
        searchRepository = SearchRepositoryImpl(database.searchDao())
        flashcardRepository = FlashcardRepositoryImpl(database.flashcardDao())
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private suspend fun insertDeck(
        title: String,
        description: String = "Description",
        createdAt: Long = 1_000L,
    ): Long = database.deckDao().insert(
        DeckEntity(
            title = title,
            description = description,
            createdAt = createdAt,
            updatedAt = createdAt,
        ),
    )

    private suspend fun insertCard(
        deckId: Long,
        question: String,
        answer: String,
        createdAt: Long = 2_000L,
    ): Long = database.flashcardDao().insertWithInitialReviewState(
        flashcard = FlashcardEntity(
            deckId = deckId,
            question = question,
            answer = answer,
            createdAt = createdAt,
            updatedAt = createdAt,
        ),
        now = createdAt,
    )

    @Test
    fun globalSearchFindsDeckQuestionAndAnswerMatchesCaseInsensitively() = runBlocking {
        val biologyId = insertDeck("Cell Biology")
        val historyId = insertDeck("World History")
        val questionCard = insertCard(biologyId, "What is a CELL?", "Basic unit")
        val answerCard = insertCard(biologyId, "Powerhouse?", "The cell membrane")
        val bothCard = insertCard(biologyId, "Cell structure?", "A cell has parts")
        val otherCard = insertCard(historyId, "When was it?", "A cell of history")

        val results = searchRepository.search("cell", deckId = null).first()

        assertEquals(listOf(biologyId), results.deckMatches.map { it.deck.id })
        assertEquals(3, results.deckMatches.single().cardCount)
        assertEquals(
            setOf(questionCard, answerCard, bothCard, otherCard),
            results.cardMatches.map { it.flashcard.id }.toSet(),
        )
        val byId = results.cardMatches.associateBy { it.flashcard.id }
        assertEquals(CardMatchField.QUESTION, byId.getValue(questionCard).matchField)
        assertEquals(CardMatchField.ANSWER, byId.getValue(answerCard).matchField)
        assertEquals(CardMatchField.QUESTION_AND_ANSWER, byId.getValue(bothCard).matchField)
        assertEquals("World History", byId.getValue(otherCard).deckTitle)
    }

    @Test
    fun persianSearchMatchesPartialDeckQuestionAndAnswerText() = runBlocking {
        val deckId = insertDeck("زیست‌شناسی پایه")
        val cardId = insertCard(deckId, "پایتخت ایران کجاست؟", "تهران")

        val answerResults = searchRepository.search("تهران").first()
        assertEquals(listOf(cardId), answerResults.cardMatches.map { it.flashcard.id })
        assertEquals(CardMatchField.ANSWER, answerResults.cardMatches.single().matchField)

        val questionResults = searchRepository.search("ایران").first()
        assertEquals(listOf(cardId), questionResults.cardMatches.map { it.flashcard.id })
        assertEquals(CardMatchField.QUESTION, questionResults.cardMatches.single().matchField)

        val deckResults = searchRepository.search("زیست").first()
        assertEquals(listOf(deckId), deckResults.deckMatches.map { it.deck.id })
        assertTrue(deckResults.cardMatches.isEmpty())
    }

    @Test
    fun deckScopedSearchOnlyReturnsMatchingCardsInThatDeck() = runBlocking {
        val biologyId = insertDeck("Biology")
        val chemistryId = insertDeck("Chemistry")
        val matchingId = insertCard(biologyId, "Cell structure", "Membrane")
        insertCard(biologyId, "Photosynthesis", "Chloroplast")
        insertCard(chemistryId, "Cell chemistry", "Atoms")

        val results = searchRepository.search("cell", deckId = biologyId).first()

        assertTrue(results.deckMatches.isEmpty())
        assertEquals(listOf(matchingId), results.cardMatches.map { it.flashcard.id })

        val titleOnly = searchRepository.search("biol", deckId = biologyId).first()
        assertTrue(titleOnly.isEmpty)
    }

    @Test
    fun likeWildcardCharactersMatchLiterallyInSqlite() = runBlocking {
        val literalPercent = insertDeck("100% guide")
        insertDeck("100x guide")
        val literalUnderscore = insertCard(literalPercent, "Use 50_off", "Deal")

        val percentResults = searchRepository.search("100%").first()
        assertEquals(listOf(literalPercent), percentResults.deckMatches.map { it.deck.id })

        val underscoreResults = searchRepository.search("50_off").first()
        assertEquals(
            listOf(literalUnderscore),
            underscoreResults.cardMatches.map { it.flashcard.id },
        )

        val everything = searchRepository.search("%").first()
        assertEquals(listOf(literalPercent), everything.deckMatches.map { it.deck.id })
        assertTrue(everything.cardMatches.isEmpty())
    }

    @Test
    fun emptyQueryAndInvalidScopeProduceEmptyResults() = runBlocking {
        val deckId = insertDeck("Biology")
        insertCard(deckId, "Cell", "Unit")

        assertTrue(searchRepository.search("").first().isEmpty)
        assertTrue(searchRepository.search("   ").first().isEmpty)
        assertTrue(searchRepository.search("cell", deckId = 0L).first().isEmpty)
        assertTrue(searchRepository.search("cell", deckId = -1L).first().isEmpty)
    }

    @Test
    fun searchUseCaseCombinesWithRoomRepository() = runBlocking {
        val deckId = insertDeck("Biology")
        val cardId = insertCard(deckId, "Cell question", "Answer")
        val useCase = SearchUseCase(searchRepository)

        val global: SearchResults = useCase("  cell  ").first()
        assertEquals(listOf(deckId), global.deckMatches.map { it.deck.id })
        assertEquals(listOf(cardId), global.cardMatches.map { it.flashcard.id })

        val scoped = useCase("cell", deckId = deckId).first()
        assertTrue(scoped.deckMatches.isEmpty())
        assertEquals(listOf(cardId), scoped.cardMatches.map { it.flashcard.id })
    }

    @Test
    fun observeDeckCardsReturnsScheduleMetadataAndReviewHistoryPresence() = runBlocking {
        val deckId = insertDeck("Biology")
        val reviewedCardId = insertCard(deckId, "Reviewed", "Answer", createdAt = 10L)
        val newCardId = insertCard(deckId, "New", "Answer", createdAt = 20L)
        val otherDeckId = insertDeck("Chemistry")
        insertCard(otherDeckId, "Ignored", "Answer", createdAt = 5L)

        val initial = database.reviewDao().getSchedule(reviewedCardId)!!
        database.reviewDao().updateState(
            initial.copy(
                dueAt = 5_000L,
                lastReviewedAt = 4_000L,
                updatedAt = 4_000L,
            ),
        )
        database.reviewDao().insertEvent(
            ReviewEventEntity(
                flashcardId = reviewedCardId,
                quality = 4,
                previousIntervalDays = 0,
                newIntervalDays = 1,
                previousEaseFactor = 2.5,
                newEaseFactor = 2.5,
                reviewedAt = 4_000L,
                nextDueAt = 5_000L,
            ),
        )

        val items = GetDeckCardsUseCase(flashcardRepository)(deckId).first()

        assertEquals(listOf(reviewedCardId, newCardId), items.map { it.flashcard.id })
        assertEquals(5_000L, items[0].dueAt)
        assertEquals(4_000L, items[0].lastReviewedAt)
        assertTrue(items[0].hasReviewHistory)
        assertEquals(20L, items[1].dueAt)
        assertNull(items[1].lastReviewedAt)
        assertFalse(items[1].hasReviewHistory)

        val filtered = items.filter { !it.hasReviewHistory }
        assertEquals(listOf(newCardId), filtered.map { it.flashcard.id })
        assertEquals(2, items.size)
    }
}
