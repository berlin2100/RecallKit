package com.berlin2100.recallkit.data

import com.berlin2100.recallkit.core.database.CardReviewStateEntity
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.data.repository.ReviewRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler
import com.berlin2100.recallkit.testing.FakeReviewDao
import com.berlin2100.recallkit.testing.FakeTransactionRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewRepositoryImplTest {

    private val dao = FakeReviewDao()
    private val transactionRunner = FakeTransactionRunner(dao)
    private var now = 100_000L
    private val repository = ReviewRepositoryImpl(
        reviewDao = dao,
        scheduler = Sm2Scheduler { now },
        transactionRunner = transactionRunner,
        timeProvider = { now },
    )

    private fun seedCard(
        id: Long,
        deckId: Long = 1L,
        deckTitle: String = "Deck $deckId",
        question: String = "Question $id",
        repetitions: Int = 0,
        intervalDays: Int = 0,
        easeFactor: Double = 2.5,
        dueAt: Long = now,
        lastReviewedAt: Long? = null,
        updatedAt: Long = 1_000L,
    ) {
        dao.seed(
            flashcard = FlashcardEntity(
                id = id,
                deckId = deckId,
                question = question,
                answer = "Answer $id",
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
            deckTitle = deckTitle,
            state = CardReviewStateEntity(
                flashcardId = id,
                repetitions = repetitions,
                intervalDays = intervalDays,
                easeFactor = easeFactor,
                dueAt = dueAt,
                lastReviewedAt = lastReviewedAt,
                updatedAt = updatedAt,
            ),
        )
    }

    @Test
    fun dueQueueFiltersByTimeOrdersEarliestFirstAndMapsDomainValues() = runTest {
        seedCard(id = 3L, deckId = 3L, dueAt = 50_000L, question = "Third")
        seedCard(id = 1L, deckId = 1L, dueAt = 20_000L, deckTitle = "Biology", question = "First")
        seedCard(id = 2L, deckId = 2L, dueAt = 20_000L, deckTitle = "Chemistry", question = "Second")
        seedCard(id = 4L, deckId = 4L, dueAt = 200_000L, question = "Future")
        seedCard(id = 5L, deckId = 5L, dueAt = now, question = "Exactly due")

        val queue = repository.observeDueQueue().first()

        assertEquals(listOf(1L, 2L, 3L, 5L), queue.map { it.flashcard.id })
        assertEquals("First", queue.first().flashcard.question)
        assertEquals("Answer 1", queue.first().flashcard.answer)
        assertEquals(1L, queue.first().flashcard.deckId)
        assertEquals("Biology", queue.first().deckTitle)
        assertEquals(20_000L, queue.first().schedule.dueAt)
        assertEquals(2.5, queue.first().schedule.easeFactor, 0.0)
        assertEquals(0, queue.first().schedule.repetitions)
        assertEquals(0, queue.first().schedule.intervalDays)
        assertNull(queue.first().schedule.lastReviewedAt)
    }

    @Test
    fun summaryCountsDueAndUpcomingCards() = runTest {
        seedCard(1L, dueAt = 10L)
        seedCard(2L, dueAt = now)
        seedCard(3L, dueAt = now + 1L)
        seedCard(4L, dueAt = now + 50_000L)

        val summary = repository.observeSummary().first()

        assertEquals(2, summary.dueCount)
        assertEquals(2, summary.upcomingCount)
    }

    @Test
    fun queueAndSummaryUpdateReactivelyAfterReviewSubmission() = runTest {
        seedCard(1L, dueAt = 10_000L)
        seedCard(2L, dueAt = 20_000L)
        assertEquals(listOf(1L, 2L), repository.observeDueQueue().first().map { it.flashcard.id })

        repository.submitReview(1L, ReviewRating.GOOD)

        assertEquals(listOf(2L), repository.observeDueQueue().first().map { it.flashcard.id })
        val summary = repository.observeSummary().first()
        assertEquals(1, summary.dueCount)
        assertEquals(1, summary.upcomingCount)
    }

    @Test
    fun historyReturnsNewestFirstRespectsLimitAndEnrichesCardData() = runTest {
        seedCard(id = 1L, deckTitle = "Biology", question = "First question")
        seedCard(id = 2L, deckTitle = "Chemistry", question = "Second question")
        dao.seedEvent(event(id = 1L, flashcardId = 1L, reviewedAt = 10L))
        dao.seedEvent(event(id = 2L, flashcardId = 2L, reviewedAt = 30L))
        dao.seedEvent(event(id = 3L, flashcardId = 1L, reviewedAt = 20L))
        dao.seedEvent(event(id = 4L, flashcardId = 2L, reviewedAt = 30L))

        val history = repository.observeHistory(limit = 3).first()

        assertEquals(listOf(4L, 2L, 3L), history.map { it.event.id })
        assertEquals("Second question", history.first().flashcardQuestion)
        assertEquals("Chemistry", history.first().deckTitle)
        assertEquals(30L, history.first().event.reviewedAt)
        assertEquals(3, history.size)
        assertEquals(repository.observeHistory(limit = 10).first().size, 4)
    }

    @Test
    fun historyRejectsNonPositiveLimit() {
        listOf(0, -1).forEach { limit ->
            val error = runCatching { repository.observeHistory(limit) }.exceptionOrNull()
            assertTrue("Expected ValidationException but was $error", error is ValidationException)
            assertEquals(
                ValidationError.INVALID_HISTORY_LIMIT,
                (error as ValidationException).error,
            )
        }
    }

    @Test
    fun submitReviewAppliesSm2UpdatesScheduleAndInsertsEvent() = runTest {
        seedCard(id = 1L, dueAt = 10L, question = "Question 1")
        val reviewedAt = now

        val result = repository.submitReview(1L, ReviewRating.GOOD)

        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(1, dao.updateCalls)
        assertEquals(1, dao.insertEventCalls)
        assertEquals(4, result.quality)
        assertEquals(0, result.previousIntervalDays)
        assertEquals(1, result.newIntervalDays)
        assertEquals(2.5, result.previousEaseFactor, 0.0)
        assertEquals(2.5, result.newEaseFactor, 0.0)
        assertEquals(reviewedAt, result.reviewedAt)
        assertEquals(reviewedAt + Sm2Scheduler.MILLIS_PER_DAY, result.nextDueAt)

        val stored = requireNotNull(dao.schedule(1L))
        assertEquals(1, stored.repetitions)
        assertEquals(1, stored.intervalDays)
        assertEquals(2.5, stored.easeFactor, 0.0)
        assertEquals(reviewedAt + Sm2Scheduler.MILLIS_PER_DAY, stored.dueAt)
        assertEquals(reviewedAt, stored.lastReviewedAt)
        assertEquals(reviewedAt, stored.updatedAt)

        val event = dao.eventsSnapshot().single()
        assertEquals(1L, event.id)
        assertEquals(1L, event.flashcardId)
        assertEquals(4, event.quality)
        assertEquals(0, event.previousIntervalDays)
        assertEquals(1, event.newIntervalDays)
        assertEquals(2.5, event.previousEaseFactor, 0.0)
        assertEquals(2.5, event.newEaseFactor, 0.0)
        assertEquals(reviewedAt, event.reviewedAt)
        assertEquals(stored.dueAt, event.nextDueAt)

        val history = repository.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals("Question 1", history.single().flashcardQuestion)
        assertEquals("Deck 1", history.single().deckTitle)
        assertTrue(repository.observeDueQueue().first().isEmpty())
    }

    @Test
    fun submitReviewUsesUpdatedEaseForHardSubsequentReview() = runTest {
        seedCard(id = 1L, repetitions = 2, intervalDays = 6, easeFactor = 2.5, dueAt = 10L)

        val result = repository.submitReview(1L, ReviewRating.HARD)

        assertEquals(3, result.schedule.repetitions)
        assertEquals(14, result.newIntervalDays)
        assertEquals(2.36, result.newEaseFactor, 1e-9)
        assertEquals(6, result.previousIntervalDays)
        assertEquals(2.5, result.previousEaseFactor, 0.0)
        assertEquals(now + 14 * Sm2Scheduler.MILLIS_PER_DAY, result.nextDueAt)
        assertEquals(3, result.quality)
    }

    @Test
    fun submitReviewAgainResetsRepetitionsAndLowersEase() = runTest {
        seedCard(id = 1L, repetitions = 3, intervalDays = 15, easeFactor = 2.5, dueAt = 10L)

        val result = repository.submitReview(1L, ReviewRating.AGAIN)

        assertEquals(0, result.schedule.repetitions)
        assertEquals(1, result.newIntervalDays)
        assertEquals(1.7, result.newEaseFactor, 1e-9)
        assertEquals(15, result.previousIntervalDays)
        assertEquals(now + Sm2Scheduler.MILLIS_PER_DAY, result.nextDueAt)
        assertEquals(0, dao.eventsSnapshot().single().quality)
    }

    @Test
    fun submitReviewForMissingScheduleThrowsNotFoundWithoutWrites() = runTest {
        val error = runCatching {
            repository.submitReview(404L, ReviewRating.GOOD)
        }.exceptionOrNull()

        assertTrue("Expected NotFoundException but was $error", error is NotFoundException)
        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(0, dao.updateCalls)
        assertEquals(0, dao.insertEventCalls)
        assertTrue(dao.eventsSnapshot().isEmpty())
    }

    @Test
    fun submitReviewWhenUpdateChangesNoRowsThrowsNotFoundAndSkipsEvent() = runTest {
        seedCard(id = 1L)
        dao.updateResultOverride = 0

        val error = runCatching {
            repository.submitReview(1L, ReviewRating.GOOD)
        }.exceptionOrNull()

        assertTrue("Expected NotFoundException but was $error", error is NotFoundException)
        assertEquals(1, dao.updateCalls)
        assertEquals(0, dao.insertEventCalls)
        assertTrue(dao.eventsSnapshot().isEmpty())
        assertEquals(0, dao.schedule(1L)?.repetitions)
    }

    @Test
    fun submitReviewRollsBackScheduleWhenEventInsertFails() = runTest {
        seedCard(id = 1L, dueAt = 10L, updatedAt = 1_000L)
        dao.insertEventFailure = IllegalStateException("disk full")

        val error = runCatching {
            repository.submitReview(1L, ReviewRating.GOOD)
        }.exceptionOrNull()

        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
        assertEquals(1, transactionRunner.transactionCount)
        assertEquals(1, transactionRunner.rollbackCount)
        val restored = requireNotNull(dao.schedule(1L))
        assertEquals(0, restored.repetitions)
        assertEquals(0, restored.intervalDays)
        assertEquals(10L, restored.dueAt)
        assertEquals(1_000L, restored.updatedAt)
        assertTrue(dao.eventsSnapshot().isEmpty())
    }

    @Test
    fun storageFailuresAreTranslatedToDataAccessException() = runTest {
        dao.observeFailure = IllegalStateException("corrupt database")
        val queueError = runCatching { repository.observeDueQueue().first() }.exceptionOrNull()
        val summaryError = runCatching { repository.observeSummary().first() }.exceptionOrNull()
        val historyError = runCatching { repository.observeHistory().first() }.exceptionOrNull()

        assertTrue(queueError is DataAccessException)
        assertTrue(queueError?.cause is IllegalStateException)
        assertTrue(summaryError is DataAccessException)
        assertTrue(historyError is DataAccessException)

        dao.observeFailure = null
        seedCard(1L)
        dao.getScheduleFailure = IllegalStateException("read failed")
        val readError = runCatching {
            repository.submitReview(1L, ReviewRating.GOOD)
        }.exceptionOrNull()
        assertTrue(readError is DataAccessException)
        assertEquals(1, transactionRunner.rollbackCount)

        dao.getScheduleFailure = null
        dao.updateFailure = IllegalStateException("write failed")
        val writeError = runCatching {
            repository.submitReview(1L, ReviewRating.GOOD)
        }.exceptionOrNull()
        assertTrue(writeError is DataAccessException)
        assertEquals(2, transactionRunner.rollbackCount)
        assertTrue(dao.eventsSnapshot().isEmpty())
    }

    @Test
    fun cancellationPropagatesThroughFlowsAndSubmission() = runTest {
        dao.observeFailure = CancellationException("cancelled flow")
        val flowError = runCatching { repository.observeDueQueue().first() }.exceptionOrNull()
        assertTrue("Expected CancellationException but was $flowError", flowError is CancellationException)
        dao.observeFailure = null

        seedCard(1L)
        dao.updateFailure = CancellationException("cancelled write")
        val submitError = runCatching {
            repository.submitReview(1L, ReviewRating.GOOD)
        }.exceptionOrNull()
        assertTrue("Expected CancellationException but was $submitError", submitError is CancellationException)
        assertNotNull(dao.schedule(1L))
        assertTrue(dao.eventsSnapshot().isEmpty())
    }

    private fun event(
        id: Long,
        flashcardId: Long,
        reviewedAt: Long,
    ) = ReviewEventEntity(
        id = id,
        flashcardId = flashcardId,
        quality = 4,
        previousIntervalDays = 0,
        newIntervalDays = 1,
        previousEaseFactor = 2.5,
        newEaseFactor = 2.5,
        reviewedAt = reviewedAt,
        nextDueAt = reviewedAt + Sm2Scheduler.MILLIS_PER_DAY,
    )
}
