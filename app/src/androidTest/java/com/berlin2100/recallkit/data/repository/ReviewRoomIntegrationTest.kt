package com.berlin2100.recallkit.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.berlin2100.recallkit.core.database.RecallKitDatabase
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler
import com.berlin2100.recallkit.domain.usecase.CreateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.CreateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetNextReviewUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewHistoryUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
import com.berlin2100.recallkit.domain.usecase.SubmitReviewUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateFlashcardUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented end-to-end tests for the review feature under real Room.
 * Compiled locally but executed only on a device/emulator.
 */
@RunWith(AndroidJUnit4::class)
class ReviewRoomIntegrationTest {

    private lateinit var context: Context
    private lateinit var database: RecallKitDatabase

    @Before
    fun createDatabase() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            RecallKitDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun reviewRepository(now: () -> Long): ReviewRepositoryImpl =
        ReviewRepositoryImpl(
            reviewDao = database.reviewDao(),
            scheduler = Sm2Scheduler(now),
            transactionRunner = RoomTransactionRunner(database),
            timeProvider = now,
        )

    @Test
    fun newCardStartsWithInitialScheduleAndFullReviewFlowUpdatesState() = runBlocking {
        var now = 10_000L
        val deckRepository = DeckRepositoryImpl(database.deckDao()) { now }
        val cardRepository = FlashcardRepositoryImpl(database.flashcardDao()) { now }
        val reviewRepository = reviewRepository { now }
        val createDeck = CreateDeckUseCase(deckRepository)
        val createCard = CreateFlashcardUseCase(cardRepository)
        val updateCard = UpdateFlashcardUseCase(cardRepository)
        val deleteDeck = DeleteDeckUseCase(deckRepository)
        val getDue = GetDueFlashcardsUseCase(reviewRepository)
        val getNext = GetNextReviewUseCase(reviewRepository)
        val getSummary = GetReviewSummaryUseCase(reviewRepository)
        val submit = SubmitReviewUseCase(reviewRepository)
        val getHistory = GetReviewHistoryUseCase(reviewRepository)

        val deckId = createDeck("Biology", "Cells")
        val cardId = createCard(deckId, "What is a cell?", "Basic unit of life")

        val initial = requireNotNull(database.reviewDao().getSchedule(cardId))
        assertEquals(0, initial.repetitions)
        assertEquals(0, initial.intervalDays)
        assertEquals(2.5, initial.easeFactor, 0.0)
        assertEquals(10_000L, initial.dueAt)
        assertNull(initial.lastReviewedAt)
        assertEquals(10_000L, initial.updatedAt)

        var queue = getDue().first()
        assertEquals(listOf(cardId), queue.map { it.flashcard.id })
        assertEquals("Biology", queue.single().deckTitle)
        assertEquals(cardId, getNext().first()?.flashcard?.id)
        var summary = getSummary().first()
        assertEquals(1, summary.dueCount)
        assertEquals(0, summary.upcomingCount)

        now = 20_000L
        val result = submit(cardId, ReviewRating.GOOD)
        assertEquals(4, result.quality)
        assertEquals(1, result.newIntervalDays)
        assertEquals(2.5, result.newEaseFactor, 0.0)
        assertEquals(20_000L + Sm2Scheduler.MILLIS_PER_DAY, result.nextDueAt)

        val updatedState = requireNotNull(database.reviewDao().getSchedule(cardId))
        assertEquals(1, updatedState.repetitions)
        assertEquals(1, updatedState.intervalDays)
        assertEquals(2.5, updatedState.easeFactor, 0.0)
        assertEquals(20_000L + Sm2Scheduler.MILLIS_PER_DAY, updatedState.dueAt)
        assertEquals(20_000L, updatedState.lastReviewedAt)
        assertEquals(20_000L, updatedState.updatedAt)

        queue = getDue().first()
        assertTrue(queue.isEmpty())
        assertNull(getNext().first())
        summary = getSummary().first()
        assertEquals(0, summary.dueCount)
        assertEquals(1, summary.upcomingCount)

        val history = getHistory().first()
        assertEquals(1, history.size)
        val historyItem = history.single()
        assertEquals(cardId, historyItem.event.flashcardId)
        assertEquals(4, historyItem.event.quality)
        assertEquals(0, historyItem.event.previousIntervalDays)
        assertEquals(1, historyItem.event.newIntervalDays)
        assertEquals(20_000L, historyItem.event.reviewedAt)
        assertEquals("What is a cell?", historyItem.flashcardQuestion)
        assertEquals("Biology", historyItem.deckTitle)

        now = 30_000L
        updateCard(cardId, "Updated question", "Updated answer")

        val stateAfterEdit = requireNotNull(database.reviewDao().getSchedule(cardId))
        assertEquals(1, stateAfterEdit.repetitions)
        assertEquals(1, stateAfterEdit.intervalDays)
        assertEquals(2.5, stateAfterEdit.easeFactor, 0.0)
        assertEquals(updatedState.dueAt, stateAfterEdit.dueAt)
        assertEquals(20_000L, stateAfterEdit.lastReviewedAt)
        assertEquals(20_000L, stateAfterEdit.updatedAt)
        assertEquals(1, getHistory().first().size)

        deleteDeck(deckId)

        assertNull(database.reviewDao().getSchedule(cardId))
        assertTrue(getHistory().first().isEmpty())
        val emptySummary = getSummary().first()
        assertEquals(0, emptySummary.dueCount)
        assertEquals(0, emptySummary.upcomingCount)
    }

    @Test
    fun reviewingMissingCardFailsWithNotFound() = runBlocking {
        var now = 1_000L
        val repository = reviewRepository { now }
        val submit = SubmitReviewUseCase(repository)

        val error = runCatching { submit(404L, ReviewRating.GOOD) }.exceptionOrNull()

        assertTrue("Expected NotFoundException but was $error", error is NotFoundException)
        assertTrue(repository.observeHistory().first().isEmpty())
    }

    @Test
    fun reviewStateAndHistoryPersistAcrossDatabaseReopen() = runBlocking {
        val databaseName = "recallkit-review-reopen-test.db"
        context.deleteDatabase(databaseName)
        try {
            var now = 1_000L
            val firstInstance = Room.databaseBuilder(
                context,
                RecallKitDatabase::class.java,
                databaseName,
            )
                .addMigrations(*RecallKitDatabase.MIGRATIONS)
                .build()
            val deckId: Long
            val cardId: Long
            try {
                val deckRepository = DeckRepositoryImpl(firstInstance.deckDao()) { now }
                val cardRepository = FlashcardRepositoryImpl(firstInstance.flashcardDao()) { now }
                val reviewRepository = ReviewRepositoryImpl(
                    reviewDao = firstInstance.reviewDao(),
                    scheduler = Sm2Scheduler { now },
                    transactionRunner = RoomTransactionRunner(firstInstance),
                    timeProvider = { now },
                )
                deckId = CreateDeckUseCase(deckRepository)("Persistent", "Review")
                now = 2_000L
                cardId = CreateFlashcardUseCase(cardRepository)(
                    deckId,
                    "Persistent question",
                    "Persistent answer",
                )
                now = 3_000L
                SubmitReviewUseCase(reviewRepository)(cardId, ReviewRating.HARD)
            } finally {
                firstInstance.close()
            }

            val secondInstance = Room.databaseBuilder(
                context,
                RecallKitDatabase::class.java,
                databaseName,
            )
                .addMigrations(*RecallKitDatabase.MIGRATIONS)
                .build()
            try {
                val secondReviewRepository = ReviewRepositoryImpl(
                    reviewDao = secondInstance.reviewDao(),
                    scheduler = Sm2Scheduler { 10_000L },
                    transactionRunner = RoomTransactionRunner(secondInstance),
                    timeProvider = { 10_000L },
                )
                val state = requireNotNull(secondInstance.reviewDao().getSchedule(cardId))
                assertEquals(1, state.repetitions)
                assertEquals(1, state.intervalDays)
                assertEquals(2.36, state.easeFactor, 1e-9)
                assertEquals(3_000L + Sm2Scheduler.MILLIS_PER_DAY, state.dueAt)
                assertEquals(3_000L, state.lastReviewedAt)

                val history = secondReviewRepository.observeHistory().first()
                assertEquals(1, history.size)
                assertEquals(cardId, history.single().event.flashcardId)
                assertEquals(3, history.single().event.quality)
                assertEquals("Persistent question", history.single().flashcardQuestion)
                assertEquals("Persistent", history.single().deckTitle)

                val summary = secondReviewRepository.observeSummary().first()
                assertEquals(0, summary.dueCount)
                assertEquals(1, summary.upcomingCount)
                assertTrue(secondReviewRepository.observeDueQueue().first().isEmpty())
                assertNotNull(secondInstance.deckDao().getDeck(deckId))
                assertFalse(secondInstance.flashcardDao().getFlashcard(cardId) == null)
            } finally {
                secondInstance.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
