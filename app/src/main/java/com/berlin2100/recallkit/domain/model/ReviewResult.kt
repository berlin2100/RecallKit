package com.berlin2100.recallkit.domain.model

/**
 * Result of applying the SM-2 algorithm to one review submission. It contains
 * the updated [schedule] plus the values needed to write a review history
 * event without recalculating anything.
 */
data class ReviewResult(
    val schedule: ReviewSchedule,
    val quality: Int,
    val previousIntervalDays: Int,
    val previousEaseFactor: Double,
    val reviewedAt: Long,
) {
    val newIntervalDays: Int
        get() = schedule.intervalDays

    val newEaseFactor: Double
        get() = schedule.easeFactor

    val nextDueAt: Long
        get() = schedule.dueAt
}
