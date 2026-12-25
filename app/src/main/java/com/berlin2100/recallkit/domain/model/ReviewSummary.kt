package com.berlin2100.recallkit.domain.model

/**
 * Counts of cards currently due and cards scheduled for a future review.
 */
data class ReviewSummary(
    val dueCount: Int,
    val upcomingCount: Int,
)
