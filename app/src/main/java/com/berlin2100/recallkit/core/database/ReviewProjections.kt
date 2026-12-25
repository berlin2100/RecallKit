package com.berlin2100.recallkit.core.database

/**
 * Read-only projections used by review queries. They keep queue and history
 * queries to a single efficient SQL query without loading tables that are not
 * needed.
 */
data class ReviewQueueRow(
    val flashcardId: Long,
    val deckId: Long,
    val question: String,
    val answer: String,
    val cardCreatedAt: Long,
    val cardUpdatedAt: Long,
    val deckTitle: String,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Double,
    val dueAt: Long,
    val lastReviewedAt: Long?,
    val scheduleUpdatedAt: Long,
)

data class ReviewCounts(
    val dueCount: Int,
    val upcomingCount: Int,
)

data class ReviewHistoryRow(
    val eventId: Long,
    val flashcardId: Long,
    val quality: Int,
    val previousIntervalDays: Int,
    val newIntervalDays: Int,
    val previousEaseFactor: Double,
    val newEaseFactor: Double,
    val reviewedAt: Long,
    val nextDueAt: Long,
    val question: String,
    val deckTitle: String,
)
