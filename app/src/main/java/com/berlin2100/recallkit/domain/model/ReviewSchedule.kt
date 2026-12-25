package com.berlin2100.recallkit.domain.model

/**
 * Persisted SM-2 scheduling state for one flashcard.
 *
 * Identifiers are positive database keys and all timestamps are epoch
 * milliseconds. A brand-new card starts with zero repetitions, a zero-day
 * interval, ease factor 2.5, and a due time equal to its creation time so it
 * is immediately available for review.
 */
data class ReviewSchedule(
    val flashcardId: Long,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Double,
    val dueAt: Long,
    val lastReviewedAt: Long?,
    val updatedAt: Long,
)
