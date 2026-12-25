package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.ReviewEvent
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetNextReviewUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewHistoryUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
import com.berlin2100.recallkit.domain.usecase.SubmitReviewUseCase
import com.berlin2100.recallkit.testing.FakeReviewRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewUseCasesTest {

    private val repository = FakeReviewRepository()

    private fun queueItem(id: Long, dueAt: Long = 100L): ReviewQueueItem = ReviewQueueItem(
        flashcard = Flashcard(id, 1L, "Question $id", "Answer $id", 10L, 10L),
        deckTitle = "Deck",
        schedule = ReviewSchedule(id, 0, 0, 2.5, dueAt, null, 10L),
    )

    @Test
    fun getDueFlashcardsDelegatesQueueFlow() = runTest {
        val items = listOf(queueItem(1L, 20L), queueItem(2L, 40L))
        repository.seedQueue(*items.toTypedArray())

        assertEquals(items, GetDueFlashcardsUseCase(repository)().first())
    }

    @Test
    fun getReviewSummaryDelegatesSummaryFlow() = runTest {
        repository.summaryFlow.value = ReviewSummary(dueCount = 4, upcomingCount = 9)

        assertEquals(
            ReviewSummary(4, 9),
            GetReviewSummaryUseCase(repository)().first(),
        )
    }

    @Test
    fun getNextReviewReturnsFirstDueCardOrNull() = runTest {
        val first = queueItem(1L, 20L)
        val second = queueItem(2L, 40L)
        repository.seedQueue(first, second)

        assertEquals(first, GetNextReviewUseCase(repository)().first())

        repository.seedQueue()
        assertNull(GetNextReviewUseCase(repository)().first())
    }

    @Test
    fun getReviewHistoryUsesDefaultAndRequestedLimits() = runTest {
        val item = ReviewHistoryItem(
            event = ReviewEvent(1L, 1L, 4, 0, 1, 2.5, 2.5, 10L, 86_400_010L),
            flashcardQuestion = "Question",
            deckTitle = "Deck",
        )
        repository.historyFlow.value = listOf(item)

        assertEquals(listOf(item), GetReviewHistoryUseCase(repository)().first())
        assertEquals(listOf(item), GetReviewHistoryUseCase(repository)(limit = 25).first())
        assertEquals(listOf(200, 25), repository.observedHistoryLimits)
    }

    @Test
    fun getReviewHistoryRejectsNonPositiveLimit() {
        val useCase = GetReviewHistoryUseCase(repository)

        listOf(0, -1, -50).forEach { limit ->
            val error = runCatching { useCase(limit) }.exceptionOrNull()
            assertTrue("Expected ValidationException but was $error", error is ValidationException)
            assertEquals(
                ValidationError.INVALID_HISTORY_LIMIT,
                (error as ValidationException).error,
            )
        }
        assertTrue(repository.observedHistoryLimits.isEmpty())
    }

    @Test
    fun submitReviewDelegatesAllRatingsWithTheirQuality() = runTest {
        val useCase = SubmitReviewUseCase(repository)

        val results = ReviewRating.entries.map { rating -> useCase(7L, rating) }

        assertEquals(
            listOf(0, 3, 4, 5),
            results.map { it.quality },
        )
        assertEquals(
            ReviewRating.entries.map { 7L to it },
            repository.submittedReviews,
        )
    }

    @Test
    fun submitReviewRejectsNonPositiveFlashcardId() = runTest {
        val useCase = SubmitReviewUseCase(repository)

        listOf(0L, -1L).forEach { id ->
            val error = runCatching { useCase(id, ReviewRating.GOOD) }.exceptionOrNull()
            assertTrue("Expected ValidationException but was $error", error is ValidationException)
            assertEquals(
                ValidationError.INVALID_FLASHCARD_ID,
                (error as ValidationException).error,
            )
        }
        assertTrue(repository.submittedReviews.isEmpty())
    }

    @Test
    fun submitReviewPropagatesRepositoryFailures() = runTest {
        val useCase = SubmitReviewUseCase(repository)

        repository.submitFailure = NotFoundException("missing")
        assertTrue(
            runCatching { useCase(99L, ReviewRating.GOOD) }.exceptionOrNull() is NotFoundException,
        )

        repository.submitFailure = DataAccessException("storage failure")
        assertTrue(
            runCatching { useCase(99L, ReviewRating.GOOD) }.exceptionOrNull() is DataAccessException,
        )
    }
}
