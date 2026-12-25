package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.QuizDao
import com.berlin2100.recallkit.core.database.ReviewDao
import com.berlin2100.recallkit.core.database.StatisticsDao
import com.berlin2100.recallkit.data.mapper.quizAccuracy
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.RecentLearningActivity
import com.berlin2100.recallkit.domain.repository.StatisticsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Combines persisted totals with the most recent review and quiz activity.
 * Only stored values are reported; accuracy is derived from stored quiz
 * correct/incorrect totals and is `0.0` when no answers exist.
 */
class StatisticsRepositoryImpl(
    private val statisticsDao: StatisticsDao,
    private val reviewDao: ReviewDao,
    private val quizDao: QuizDao,
    private val recentActivityLimit: Int = StatisticsRepository.DEFAULT_RECENT_ACTIVITY_LIMIT,
) : StatisticsRepository {

    override fun observeStatistics(): Flow<LearningStatistics> =
        combine(
            statisticsDao.observeCounts(),
            reviewDao.observeHistory(recentActivityLimit),
            quizDao.observeAttempts(recentActivityLimit),
        ) { counts, reviewRows, attempts ->
            val reviewActivities = reviewRows.map { row ->
                RecentLearningActivity.Review(
                    eventId = row.eventId,
                    timestamp = row.reviewedAt,
                    deckTitle = row.deckTitle,
                    cardQuestion = row.question,
                )
            }
            val quizActivities = attempts.map { attempt ->
                RecentLearningActivity.QuizCompleted(
                    attemptId = attempt.id,
                    timestamp = attempt.completedAt,
                    deckTitle = attempt.deckTitle,
                    correctCount = attempt.correctCount,
                    totalQuestions = attempt.totalQuestions,
                    percentage = attempt.percentage,
                )
            }
            val recentActivity = (reviewActivities + quizActivities)
                .sortedWith(
                    compareByDescending<RecentLearningActivity> { it.timestamp }
                        .thenByDescending { activity ->
                            when (activity) {
                                is RecentLearningActivity.Review -> activity.eventId
                                is RecentLearningActivity.QuizCompleted -> activity.attemptId
                            }
                        }
                        .thenBy { activity ->
                            if (activity is RecentLearningActivity.Review) 0 else 1
                        },
                )
                .take(recentActivityLimit)

            LearningStatistics(
                totalDecks = counts.totalDecks,
                totalFlashcards = counts.totalFlashcards,
                totalReviewEvents = counts.totalReviewEvents,
                totalQuizAttempts = counts.totalQuizAttempts,
                totalQuizCorrect = counts.totalQuizCorrect,
                totalQuizIncorrect = counts.totalQuizIncorrect,
                overallQuizAccuracy = counts.quizAccuracy(),
                recentActivity = recentActivity,
            )
        }.mapDatabaseErrors("observe learning statistics")
}
