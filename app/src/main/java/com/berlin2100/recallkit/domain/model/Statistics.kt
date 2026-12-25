package com.berlin2100.recallkit.domain.model

/**
 * Accurately calculated learning totals derived only from persisted data.
 *
 * [overallQuizAccuracy] is the percentage of correct answers across all
 * completed quiz attempts (0.0 when no answers exist). No streak or invented
 * metric is included.
 */
data class LearningStatistics(
    val totalDecks: Int = 0,
    val totalFlashcards: Int = 0,
    val totalReviewEvents: Int = 0,
    val totalQuizAttempts: Int = 0,
    val totalQuizCorrect: Int = 0,
    val totalQuizIncorrect: Int = 0,
    val overallQuizAccuracy: Double = 0.0,
    val recentActivity: List<RecentLearningActivity> = emptyList(),
) {
    val totalQuizAnswers: Int
        get() = totalQuizCorrect + totalQuizIncorrect

    val hasQuizAnswers: Boolean
        get() = totalQuizAnswers > 0
}

/**
 * A single persisted learning event used in the recent-activity list. Review
 * activity comes from review events and quiz activity from completed attempts.
 */
sealed interface RecentLearningActivity {
    val timestamp: Long
    val deckTitle: String

    data class Review(
        val eventId: Long,
        override val timestamp: Long,
        override val deckTitle: String,
        val cardQuestion: String,
    ) : RecentLearningActivity

    data class QuizCompleted(
        val attemptId: Long,
        override val timestamp: Long,
        override val deckTitle: String,
        val correctCount: Int,
        val totalQuestions: Int,
        val percentage: Double,
    ) : RecentLearningActivity
}
