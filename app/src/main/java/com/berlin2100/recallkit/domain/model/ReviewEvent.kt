package com.berlin2100.recallkit.domain.model

/**
 * One recorded review submission. Events are append-only history and carry
 * both the previous and resulting SM-2 values for auditability.
 */
data class ReviewEvent(
    val id: Long,
    val flashcardId: Long,
    val quality: Int,
    val previousIntervalDays: Int,
    val newIntervalDays: Int,
    val previousEaseFactor: Double,
    val newEaseFactor: Double,
    val reviewedAt: Long,
    val nextDueAt: Long,
)
