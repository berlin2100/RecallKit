package com.berlin2100.recallkit.core.database

/**
 * Read-only projection of persisted learning totals used by statistics.
 */
data class StatisticsCountsRow(
    val totalDecks: Int,
    val totalFlashcards: Int,
    val totalReviewEvents: Int,
    val totalQuizAttempts: Int,
    val totalQuizCorrect: Int,
    val totalQuizIncorrect: Int,
)
