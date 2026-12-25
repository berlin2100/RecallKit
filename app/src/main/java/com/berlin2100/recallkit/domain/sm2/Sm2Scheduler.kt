package com.berlin2100.recallkit.domain.sm2

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import kotlin.math.floor
import kotlin.math.max

/**
 * Pure-Kotlin SM-2 scheduling engine.
 *
 * ### Algorithm
 * - Initial ease factor: [INITIAL_EASE_FACTOR] (`2.5`).
 * - Minimum ease factor: [MIN_EASE_FACTOR] (`1.3`).
 * - Ease factor update: `EF' = EF + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))`,
 *   clamped to at least [MIN_EASE_FACTOR].
 * - Quality below 3 resets successful repetitions to 0 and schedules the next
 *   review after 1 day (the ease factor is still updated, as in standard SM-2).
 * - Quality 3 or higher increments the repetition count: the first successful
 *   repetition is 1 day, the second is 6 days, and later repetitions are
 *   `previousIntervalDays * updatedEaseFactor`, rounded to the nearest day.
 *
 * Intervals are positive and capped at [MAX_INTERVAL_DAYS] so large values
 * cannot overflow [Int] or the epoch-millisecond due timestamp. All inputs are
 * validated and the result depends only on the inputs and the injected clock.
 */
class Sm2Scheduler(
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /**
     * Creates the initial schedule for a newly created or migrated card. The
     * card is due immediately at [now].
     */
    fun initialSchedule(flashcardId: Long, now: Long = clock()): ReviewSchedule {
        if (flashcardId <= 0L) {
            throw ValidationException(ValidationError.INVALID_FLASHCARD_ID)
        }
        if (now < 0L) {
            throw ValidationException(ValidationError.INVALID_REVIEW_STATE)
        }
        return ReviewSchedule(
            flashcardId = flashcardId,
            repetitions = 0,
            intervalDays = 0,
            easeFactor = INITIAL_EASE_FACTOR,
            dueAt = now,
            lastReviewedAt = null,
            updatedAt = now,
        )
    }

    /**
     * Applies one review with a 0..5 quality value. Prefer the overload that
     * accepts a [com.berlin2100.recallkit.domain.model.ReviewRating] in
     * application code.
     */
    fun schedule(
        current: ReviewSchedule,
        quality: Int,
        reviewedAt: Long = clock(),
    ): ReviewResult {
        validate(current, quality, reviewedAt)

        val difficulty = 5 - quality
        val easeDelta = 0.1 - difficulty * (0.08 + difficulty * 0.02)
        val updatedEase = max(MIN_EASE_FACTOR, current.easeFactor + easeDelta)

        val updatedRepetitions: Int
        val updatedIntervalDays: Int
        if (quality < 3) {
            updatedRepetitions = 0
            updatedIntervalDays = FIRST_SUCCESS_INTERVAL_DAYS
        } else {
            updatedRepetitions = current.repetitions + 1
            updatedIntervalDays = when (updatedRepetitions) {
                1 -> FIRST_SUCCESS_INTERVAL_DAYS
                2 -> SECOND_SUCCESS_INTERVAL_DAYS
                else -> safeRoundInterval(current.intervalDays * updatedEase)
            }
        }

        val dueAt = addDaysSafely(reviewedAt, updatedIntervalDays)
        val updatedSchedule = current.copy(
            repetitions = updatedRepetitions,
            intervalDays = updatedIntervalDays,
            easeFactor = updatedEase,
            dueAt = dueAt,
            lastReviewedAt = reviewedAt,
            updatedAt = reviewedAt,
        )
        return ReviewResult(
            schedule = updatedSchedule,
            quality = quality,
            previousIntervalDays = current.intervalDays,
            previousEaseFactor = current.easeFactor,
            reviewedAt = reviewedAt,
        )
    }

    private fun validate(
        current: ReviewSchedule,
        quality: Int,
        reviewedAt: Long,
    ) {
        if (current.flashcardId <= 0L) {
            throw ValidationException(ValidationError.INVALID_FLASHCARD_ID)
        }
        if (quality !in MIN_QUALITY..MAX_QUALITY) {
            throw ValidationException(ValidationError.INVALID_REVIEW_QUALITY)
        }
        if (current.repetitions < 0 ||
            current.intervalDays < 0 ||
            !current.easeFactor.isFinite() ||
            current.easeFactor < MIN_EASE_FACTOR ||
            current.dueAt < 0L ||
            current.updatedAt < 0L ||
            (current.lastReviewedAt != null && current.lastReviewedAt < 0L) ||
            reviewedAt < 0L
        ) {
            throw ValidationException(ValidationError.INVALID_REVIEW_STATE)
        }
    }

    private fun safeRoundInterval(rawDays: Double): Int {
        if (!rawDays.isFinite()) return MAX_INTERVAL_DAYS
        if (rawDays <= 0.0) return FIRST_SUCCESS_INTERVAL_DAYS
        val rounded = floor(rawDays + 0.5)
        if (rounded >= MAX_INTERVAL_DAYS.toDouble()) return MAX_INTERVAL_DAYS
        return rounded.toInt().coerceAtLeast(FIRST_SUCCESS_INTERVAL_DAYS)
    }

    private fun addDaysSafely(reviewedAt: Long, days: Int): Long {
        val delta = days.coerceAtLeast(0).toLong() * MILLIS_PER_DAY
        return if (reviewedAt > Long.MAX_VALUE - delta) {
            Long.MAX_VALUE
        } else {
            reviewedAt + delta
        }
    }

    companion object {
        const val INITIAL_EASE_FACTOR = 2.5
        const val MIN_EASE_FACTOR = 1.3
        const val FIRST_SUCCESS_INTERVAL_DAYS = 1
        const val SECOND_SUCCESS_INTERVAL_DAYS = 6

        /** Upper bound (100 years) preventing interval/timestamp overflow. */
        const val MAX_INTERVAL_DAYS = 36_500

        const val MIN_QUALITY = 0
        const val MAX_QUALITY = 5

        const val MILLIS_PER_DAY = 86_400_000L
    }
}
