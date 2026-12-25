package com.berlin2100.recallkit.data

import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.QuizAttemptEntity
import com.berlin2100.recallkit.core.database.ReviewEventEntity
import com.berlin2100.recallkit.data.repository.StatisticsRepositoryImpl
import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.RecentLearningActivity
import com.berlin2100.recallkit.testing.FakeQuizDao
import com.berlin2100.recallkit.testing.FakeReviewDao
import com.berlin2100.recallkit.testing.FakeStatisticsDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsRepositoryImplTest {

    private val statisticsDao = FakeStatisticsDao()
    private val reviewDao = FakeReviewDao()
    private val quizDao = FakeQuizDao()

    private fun repository(limit: Int = 10) = StatisticsRepositoryImpl(
        statisticsDao = statisticsDao,
        reviewDao = reviewDao,
        quizDao = quizDao,
        recentActivityLimit = limit,
    )

    private fun seedReview(
        eventId: Long,
        reviewedAt: Long,
        deckTitle: String,
        question: String,
        flashcardId: Long = eventId,
    ) {
        reviewDao.seed(
            flashcard = FlashcardEntity(
                id = flashcardId,
                deckId = eventId,
                question = question,
                answer = "Answer $eventId",
                createdAt = 1L,
                updatedAt = 1L,
            ),
            deckTitle = deckTitle,
        )
        reviewDao.seedEvent(
            ReviewEventEntity(
                id = eventId,
                flashcardId = flashcardId,
                quality = 4,
                previousIntervalDays = 0,
                newIntervalDays = 1,
                previousEaseFactor = 2.5,
                newEaseFactor = 2.5,
                reviewedAt = reviewedAt,
                nextDueAt = reviewedAt + 86_400_000L,
            ),
        )
    }

    private fun seedAttempt(
        attemptId: Long,
        completedAt: Long,
        deckTitle: String,
        correctCount: Int,
        totalQuestions: Int,
        percentage: Double = correctCount * 100.0 / totalQuestions,
    ) {
        quizDao.seedAttempt(
            QuizAttemptEntity(
                id = attemptId,
                deckId = 1L,
                deckTitle = deckTitle,
                startedAt = completedAt - 1_000L,
                completedAt = completedAt,
                totalQuestions = totalQuestions,
                correctCount = correctCount,
                incorrectCount = totalQuestions - correctCount,
                percentage = percentage,
            ),
        )
    }

    @Test
    fun emptyDatabaseProducesZeroTotalsZeroAccuracyAndNoActivity() = runTest {
        val statistics = repository().observeStatistics().first()

        assertEquals(0, statistics.totalDecks)
        assertEquals(0, statistics.totalFlashcards)
        assertEquals(0, statistics.totalReviewEvents)
        assertEquals(0, statistics.totalQuizAttempts)
        assertEquals(0, statistics.totalQuizCorrect)
        assertEquals(0, statistics.totalQuizIncorrect)
        assertEquals(0, statistics.totalQuizAnswers)
        assertFalse(statistics.hasQuizAnswers)
        assertEquals(0.0, statistics.overallQuizAccuracy, 0.0)
        assertTrue(statistics.recentActivity.isEmpty())
    }

    @Test
    fun mapsPersistedCountsAndComputesOverallQuizAccuracy() = runTest {
        statisticsDao.setCounts(
            totalDecks = 4,
            totalFlashcards = 23,
            totalReviewEvents = 11,
            totalQuizAttempts = 3,
            totalQuizCorrect = 17,
            totalQuizIncorrect = 3,
        )

        val statistics = repository().observeStatistics().first()

        assertEquals(4, statistics.totalDecks)
        assertEquals(23, statistics.totalFlashcards)
        assertEquals(11, statistics.totalReviewEvents)
        assertEquals(3, statistics.totalQuizAttempts)
        assertEquals(17, statistics.totalQuizCorrect)
        assertEquals(3, statistics.totalQuizIncorrect)
        assertEquals(20, statistics.totalQuizAnswers)
        assertTrue(statistics.hasQuizAnswers)
        assertEquals(85.0, statistics.overallQuizAccuracy, 0.0)
        assertTrue(statistics.recentActivity.isEmpty())
    }

    @Test
    fun accuracyHandlesBoundaryValuesAndRepeatingDecimals() = runTest {
        val repo = repository()

        statisticsDao.setCounts(
            totalQuizAttempts = 1,
            totalQuizCorrect = 0,
            totalQuizIncorrect = 4,
        )
        var statistics = repo.observeStatistics().first()
        assertTrue(statistics.hasQuizAnswers)
        assertEquals(0.0, statistics.overallQuizAccuracy, 0.0)
        assertEquals(4, statistics.totalQuizAnswers)

        statisticsDao.setCounts(
            totalQuizAttempts = 1,
            totalQuizCorrect = 4,
            totalQuizIncorrect = 0,
        )
        statistics = repo.observeStatistics().first()
        assertTrue(statistics.hasQuizAnswers)
        assertEquals(100.0, statistics.overallQuizAccuracy, 0.0)
        assertEquals(4, statistics.totalQuizAnswers)

        statisticsDao.setCounts(
            totalQuizAttempts = 2,
            totalQuizCorrect = 1,
            totalQuizIncorrect = 2,
        )
        statistics = repo.observeStatistics().first()
        assertEquals(33.333333333333336, statistics.overallQuizAccuracy, 1e-12)
        assertEquals(3, statistics.totalQuizAnswers)
    }

    @Test
    fun combinesRecentReviewsAndQuizzesWithTimestampThenIdThenTypeOrdering() = runTest {
        seedReview(1L, reviewedAt = 100L, deckTitle = "Deck R1", question = "Question R1")
        seedReview(2L, reviewedAt = 300L, deckTitle = "Deck R2", question = "Question R2")
        seedReview(5L, reviewedAt = 200L, deckTitle = "Deck R5", question = "Question R5")
        seedAttempt(9L, completedAt = 400L, deckTitle = "Deck Q9", correctCount = 3, totalQuestions = 5, percentage = 60.0)
        seedAttempt(4L, completedAt = 200L, deckTitle = "Deck Q4", correctCount = 1, totalQuestions = 4, percentage = 25.0)
        seedAttempt(5L, completedAt = 200L, deckTitle = "Deck Q5", correctCount = 2, totalQuestions = 4, percentage = 50.0)
        statisticsDao.setCounts(
            totalDecks = 2,
            totalFlashcards = 3,
            totalReviewEvents = 3,
            totalQuizAttempts = 3,
            totalQuizCorrect = 6,
            totalQuizIncorrect = 7,
        )

        val statistics = repository().observeStatistics().first()

        assertEquals(6, statistics.recentActivity.size)
        val activity = statistics.recentActivity
        // Timestamp desc: Q9(400), R2(300), then at 200: id 5 (review before quiz), quiz 5, quiz 4, then R1(100).
        assertTrue(activity[0] is RecentLearningActivity.QuizCompleted)
        assertEquals(9L, (activity[0] as RecentLearningActivity.QuizCompleted).attemptId)
        assertTrue(activity[1] is RecentLearningActivity.Review)
        assertEquals(2L, (activity[1] as RecentLearningActivity.Review).eventId)
        assertTrue(activity[2] is RecentLearningActivity.Review)
        assertEquals(5L, (activity[2] as RecentLearningActivity.Review).eventId)
        assertTrue(activity[3] is RecentLearningActivity.QuizCompleted)
        assertEquals(5L, (activity[3] as RecentLearningActivity.QuizCompleted).attemptId)
        assertTrue(activity[4] is RecentLearningActivity.QuizCompleted)
        assertEquals(4L, (activity[4] as RecentLearningActivity.QuizCompleted).attemptId)
        assertTrue(activity[5] is RecentLearningActivity.Review)
        assertEquals(1L, (activity[5] as RecentLearningActivity.Review).eventId)

        val quiz9 = activity[0] as RecentLearningActivity.QuizCompleted
        assertEquals(400L, quiz9.timestamp)
        assertEquals("Deck Q9", quiz9.deckTitle)
        assertEquals(3, quiz9.correctCount)
        assertEquals(5, quiz9.totalQuestions)
        assertEquals(60.0, quiz9.percentage, 0.0)

        val review2 = activity[1] as RecentLearningActivity.Review
        assertEquals(300L, review2.timestamp)
        assertEquals("Deck R2", review2.deckTitle)
        assertEquals("Question R2", review2.cardQuestion)
    }

    @Test
    fun limitsRecentActivityWhileKeepingTotalsFromCounts() = runTest {
        seedReview(1L, reviewedAt = 100L, deckTitle = "Deck R1", question = "Q1")
        seedReview(2L, reviewedAt = 200L, deckTitle = "Deck R2", question = "Q2")
        seedReview(3L, reviewedAt = 300L, deckTitle = "Deck R3", question = "Q3")
        seedAttempt(10L, completedAt = 150L, deckTitle = "Deck Q10", correctCount = 1, totalQuestions = 2)
        seedAttempt(11L, completedAt = 250L, deckTitle = "Deck Q11", correctCount = 2, totalQuestions = 2)
        seedAttempt(12L, completedAt = 350L, deckTitle = "Deck Q12", correctCount = 0, totalQuestions = 2)
        statisticsDao.setCounts(
            totalDecks = 5,
            totalFlashcards = 50,
            totalReviewEvents = 3,
            totalQuizAttempts = 3,
            totalQuizCorrect = 3,
            totalQuizIncorrect = 3,
        )

        val statistics = repository(limit = 3).observeStatistics().first()

        assertEquals(3, statistics.recentActivity.size)
        assertEquals(350L, statistics.recentActivity[0].timestamp)
        assertEquals("Deck Q12", statistics.recentActivity[0].deckTitle)
        assertEquals(300L, statistics.recentActivity[1].timestamp)
        assertEquals("Deck R3", statistics.recentActivity[1].deckTitle)
        assertEquals(250L, statistics.recentActivity[2].timestamp)
        assertEquals("Deck Q11", statistics.recentActivity[2].deckTitle)
        // Totals are independent from the recent activity cap.
        assertEquals(5, statistics.totalDecks)
        assertEquals(50, statistics.totalFlashcards)
        assertEquals(3, statistics.totalReviewEvents)
        assertEquals(3, statistics.totalQuizAttempts)
        assertEquals(50.0, statistics.overallQuizAccuracy, 0.0)
    }

    @Test
    fun reactsToPersistedCountReviewAndQuizChanges() = runTest {
        var latest = LearningStatistics()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository().observeStatistics().collect { latest = it }
        }
        advanceUntilIdle()
        assertEquals(0, latest.totalDecks)

        statisticsDao.setCounts(
            totalDecks = 1,
            totalFlashcards = 2,
            totalQuizAttempts = 1,
            totalQuizCorrect = 1,
            totalQuizIncorrect = 1,
        )
        advanceUntilIdle()
        assertEquals(1, latest.totalDecks)
        assertEquals(2, latest.totalFlashcards)
        assertEquals(50.0, latest.overallQuizAccuracy, 0.0)

        seedReview(1L, reviewedAt = 100L, deckTitle = "Deck R1", question = "Q1")
        advanceUntilIdle()
        assertEquals(1, latest.recentActivity.size)
        assertTrue(latest.recentActivity.single() is RecentLearningActivity.Review)

        seedAttempt(
            1L,
            completedAt = 200L,
            deckTitle = "Deck Q1",
            correctCount = 1,
            totalQuestions = 2,
            percentage = 50.0,
        )
        advanceUntilIdle()
        assertEquals(2, latest.recentActivity.size)
        assertTrue(latest.recentActivity.first() is RecentLearningActivity.QuizCompleted)
        assertEquals("Deck Q1", latest.recentActivity.first().deckTitle)
    }

    @Test
    fun wrapsStorageFlowFailuresFromEverySource() = runTest {
        statisticsDao.observeFailure = IllegalStateException("counts failed")
        var error = runCatching { repository().observeStatistics().first() }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
        statisticsDao.observeFailure = null

        reviewDao.observeFailure = IllegalStateException("reviews failed")
        error = runCatching { repository().observeStatistics().first() }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
        reviewDao.observeFailure = null

        quizDao.observeFailure = IllegalStateException("quizzes failed")
        error = runCatching { repository().observeStatistics().first() }.exceptionOrNull()
        assertTrue("Expected DataAccessException but was $error", error is DataAccessException)
        assertTrue(error?.cause is IllegalStateException)
    }
}
