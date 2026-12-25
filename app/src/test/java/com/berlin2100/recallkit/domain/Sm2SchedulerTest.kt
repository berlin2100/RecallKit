package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler.Companion.FIRST_SUCCESS_INTERVAL_DAYS
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler.Companion.INITIAL_EASE_FACTOR
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler.Companion.MAX_INTERVAL_DAYS
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler.Companion.MILLIS_PER_DAY
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler.Companion.MIN_EASE_FACTOR
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler.Companion.SECOND_SUCCESS_INTERVAL_DAYS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Sm2SchedulerTest {

    private val reviewedAt = 1_000_000L

    private fun schedule(
        flashcardId: Long = 1L,
        repetitions: Int = 0,
        intervalDays: Int = 0,
        easeFactor: Double = INITIAL_EASE_FACTOR,
        dueAt: Long = 500L,
        lastReviewedAt: Long? = null,
        updatedAt: Long = 500L,
    ) = ReviewSchedule(
        flashcardId = flashcardId,
        repetitions = repetitions,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        dueAt = dueAt,
        lastReviewedAt = lastReviewedAt,
        updatedAt = updatedAt,
    )

    private fun validationError(block: () -> Unit): ValidationError {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        return (error as ValidationException).error
    }

    private fun assertSchedule(
        result: ReviewResult,
        repetitions: Int,
        intervalDays: Int,
        easeFactor: Double,
        reviewedAt: Long = this.reviewedAt,
    ) {
        assertEquals(repetitions, result.schedule.repetitions)
        assertEquals(intervalDays, result.schedule.intervalDays)
        assertEquals(intervalDays, result.newIntervalDays)
        assertEquals(easeFactor, result.schedule.easeFactor, 1e-9)
        assertEquals(easeFactor, result.newEaseFactor, 1e-9)
        assertEquals(reviewedAt + intervalDays * MILLIS_PER_DAY, result.schedule.dueAt)
        assertEquals(result.schedule.dueAt, result.nextDueAt)
        assertEquals(reviewedAt, result.schedule.lastReviewedAt)
        assertEquals(reviewedAt, result.schedule.updatedAt)
        assertEquals(reviewedAt, result.reviewedAt)
    }

    @Test
    fun initialScheduleUsesInitialValuesAndInjectedClock() {
        val scheduler = Sm2Scheduler { 12_345L }

        val initial = scheduler.initialSchedule(7L)

        assertEquals(7L, initial.flashcardId)
        assertEquals(0, initial.repetitions)
        assertEquals(0, initial.intervalDays)
        assertEquals(INITIAL_EASE_FACTOR, initial.easeFactor, 0.0)
        assertEquals(12_345L, initial.dueAt)
        assertEquals(null, initial.lastReviewedAt)
        assertEquals(12_345L, initial.updatedAt)
    }

    @Test
    fun initialScheduleAcceptsExplicitTimestamp() {
        val scheduler = Sm2Scheduler { 12_345L }

        val initial = scheduler.initialSchedule(3L, now = 99L)

        assertEquals(99L, initial.dueAt)
        assertEquals(99L, initial.updatedAt)
    }

    @Test
    fun initialScheduleRejectsInvalidInputs() {
        val scheduler = Sm2Scheduler { 1_000L }

        assertEquals(
            ValidationError.INVALID_FLASHCARD_ID,
            validationError { scheduler.initialSchedule(0L) },
        )
        assertEquals(
            ValidationError.INVALID_FLASHCARD_ID,
            validationError { scheduler.initialSchedule(-4L) },
        )
        assertEquals(
            ValidationError.INVALID_REVIEW_STATE,
            validationError { scheduler.initialSchedule(1L, now = -1L) },
        )
    }

    @Test
    fun firstSuccessfulRepetitionSchedulesOneDay() {
        val scheduler = Sm2Scheduler { 0L }
        val current = schedule()

        val hard = scheduler.schedule(current, 3, reviewedAt)
        val good = scheduler.schedule(current, 4, reviewedAt)
        val easy = scheduler.schedule(current, 5, reviewedAt)

        assertSchedule(hard, repetitions = 1, intervalDays = 1, easeFactor = 2.36)
        assertSchedule(good, repetitions = 1, intervalDays = 1, easeFactor = 2.5)
        assertSchedule(easy, repetitions = 1, intervalDays = 1, easeFactor = 2.6)
        assertEquals(3, hard.quality)
        assertEquals(4, good.quality)
        assertEquals(5, easy.quality)
        assertEquals(0, hard.previousIntervalDays)
        assertEquals(INITIAL_EASE_FACTOR, hard.previousEaseFactor, 0.0)
        assertEquals(current.flashcardId, hard.schedule.flashcardId)
    }

    @Test
    fun againRatingResetsRepetitionsAndSchedulesOneDay() {
        val scheduler = Sm2Scheduler { 0L }
        val current = schedule(repetitions = 4, intervalDays = 30, easeFactor = 2.5)
        val reviewed = 2_000_000L

        val result = scheduler.schedule(current, 0, reviewed)

        assertSchedule(result, repetitions = 0, intervalDays = 1, easeFactor = 1.7, reviewedAt = reviewed)
        assertEquals(0, result.quality)
        assertEquals(30, result.previousIntervalDays)
        assertEquals(2.5, result.previousEaseFactor, 0.0)
    }

    @Test
    fun againRatingFromInitialStateSchedulesOneDayAndLowersEase() {
        val scheduler = Sm2Scheduler { 0L }

        val result = scheduler.schedule(schedule(), 0, reviewedAt)

        assertSchedule(result, repetitions = 0, intervalDays = 1, easeFactor = 1.7)
    }

    @Test
    fun secondSuccessfulRepetitionSchedulesSixDays() {
        val scheduler = Sm2Scheduler { 0L }
        val current = schedule(repetitions = 1, intervalDays = 1, easeFactor = 2.5)

        val hard = scheduler.schedule(current, 3, reviewedAt)
        val good = scheduler.schedule(current, 4, reviewedAt)
        val easy = scheduler.schedule(current, 5, reviewedAt)

        assertSchedule(hard, repetitions = 2, intervalDays = 6, easeFactor = 2.36)
        assertSchedule(good, repetitions = 2, intervalDays = 6, easeFactor = 2.5)
        assertSchedule(easy, repetitions = 2, intervalDays = 6, easeFactor = 2.6)
        assertEquals(1, good.previousIntervalDays)
    }

    @Test
    fun subsequentRepetitionsUsePreviousIntervalTimesUpdatedEaseFactor() {
        val scheduler = Sm2Scheduler { 0L }
        val current = schedule(repetitions = 2, intervalDays = 6, easeFactor = 2.5)

        val hard = scheduler.schedule(current, 3, reviewedAt)
        val good = scheduler.schedule(current, 4, reviewedAt)
        val easy = scheduler.schedule(current, 5, reviewedAt)

        // Hard: 6 * (2.5 - 0.14) = 14.16 -> 14 days
        assertSchedule(hard, repetitions = 3, intervalDays = 14, easeFactor = 2.36)
        // Good: 6 * 2.5 = 15 days
        assertSchedule(good, repetitions = 3, intervalDays = 15, easeFactor = 2.5)
        // Easy: 6 * (2.5 + 0.1) = 15.6 -> 16 days
        assertSchedule(easy, repetitions = 3, intervalDays = 16, easeFactor = 2.6)
        assertEquals(6, good.previousIntervalDays)
        assertEquals(2.5, good.previousEaseFactor, 0.0)
    }

    @Test
    fun intervalRoundingUsesNearestDayHalfUp() {
        val scheduler = Sm2Scheduler { 0L }
        val quarter = schedule(repetitions = 2, intervalDays = 5, easeFactor = 2.5)

        val half = scheduler.schedule(quarter, 4, reviewedAt)
        // 5 * 2.5 = 12.5 rounds up to 13.
        assertSchedule(half, repetitions = 3, intervalDays = 13, easeFactor = 2.5)

        val below = scheduler.schedule(quarter, 3, reviewedAt)
        // 5 * 2.36 = 11.8 rounds up to 12.
        assertSchedule(below, repetitions = 3, intervalDays = 12, easeFactor = 2.36)
    }

    @Test
    fun easeFactorNeverDropsBelowMinimum() {
        val scheduler = Sm2Scheduler { 0L }

        val atMinimum = scheduler.schedule(
            schedule(repetitions = 1, intervalDays = 1, easeFactor = 1.3),
            0,
            reviewedAt,
        )
        assertSchedule(atMinimum, repetitions = 0, intervalDays = 1, easeFactor = 1.3)

        val fromLow = scheduler.schedule(
            schedule(repetitions = 2, intervalDays = 6, easeFactor = 1.35),
            0,
            reviewedAt,
        )
        assertSchedule(fromLow, repetitions = 0, intervalDays = 1, easeFactor = 1.3)

        val hardAtMinimum = scheduler.schedule(
            schedule(repetitions = 2, intervalDays = 6, easeFactor = 1.3),
            3,
            reviewedAt,
        )
        assertSchedule(hardAtMinimum, repetitions = 3, intervalDays = 8, easeFactor = 1.3)

        // Repeated Again reviews must clamp at 1.3, not keep decreasing.
        var current = schedule(repetitions = 5, intervalDays = 40, easeFactor = 2.5)
        repeat(10) {
            current = scheduler.schedule(current, 0, reviewedAt).schedule
        }
        assertEquals(MIN_EASE_FACTOR, current.easeFactor, 0.0)
    }

    @Test
    fun largeIntervalsAreCappedAndTimestampsSaturate() {
        val scheduler = Sm2Scheduler { 0L }
        val hugeInterval = scheduler.schedule(
            schedule(repetitions = 5, intervalDays = Int.MAX_VALUE, easeFactor = 2.5),
            4,
            reviewedAt,
        )

        assertEquals(MAX_INTERVAL_DAYS, hugeInterval.newIntervalDays)
        assertEquals(reviewedAt + MAX_INTERVAL_DAYS * MILLIS_PER_DAY, hugeInterval.nextDueAt)

        val hugeEase = scheduler.schedule(
            schedule(repetitions = 2, intervalDays = 6, easeFactor = Double.MAX_VALUE),
            4,
            reviewedAt,
        )
        assertEquals(MAX_INTERVAL_DAYS, hugeEase.newIntervalDays)
        assertTrue(hugeEase.nextDueAt > reviewedAt)

        val nearMaxTimestamp = scheduler.schedule(
            schedule(repetitions = 1, intervalDays = 1),
            4,
            reviewedAt = Long.MAX_VALUE - 10L,
        )
        assertEquals(6, nearMaxTimestamp.newIntervalDays)
        assertEquals(Long.MAX_VALUE, nearMaxTimestamp.nextDueAt)
        assertEquals(Long.MAX_VALUE - 10L, nearMaxTimestamp.schedule.updatedAt)

        val saturatingAgain = scheduler.schedule(
            schedule(repetitions = 2, intervalDays = 6, dueAt = Long.MAX_VALUE - 5L),
            0,
            reviewedAt = Long.MAX_VALUE - 5L,
        )
        assertEquals(FIRST_SUCCESS_INTERVAL_DAYS, saturatingAgain.newIntervalDays)
        assertEquals(Long.MAX_VALUE, saturatingAgain.nextDueAt)
    }

    @Test
    fun invalidQualityIsRejected() {
        val scheduler = Sm2Scheduler { 0L }
        val current = schedule()

        assertEquals(
            ValidationError.INVALID_REVIEW_QUALITY,
            validationError { scheduler.schedule(current, -1, reviewedAt) },
        )
        assertEquals(
            ValidationError.INVALID_REVIEW_QUALITY,
            validationError { scheduler.schedule(current, 6, reviewedAt) },
        )
    }

    @Test
    fun invalidReviewStateAndTimestampAreRejected() {
        val scheduler = Sm2Scheduler { 0L }

        listOf(0L, -2L).forEach { id ->
            assertEquals(
                ValidationError.INVALID_FLASHCARD_ID,
                validationError { scheduler.schedule(schedule(flashcardId = id), 4, reviewedAt) },
            )
        }
        val invalidStates = listOf(
            schedule(repetitions = -1),
            schedule(intervalDays = -1),
            schedule(easeFactor = 1.29),
            schedule(easeFactor = Double.NaN),
            schedule(easeFactor = Double.POSITIVE_INFINITY),
            schedule(dueAt = -1L),
            schedule(updatedAt = -1L),
            schedule(lastReviewedAt = -1L),
        )
        invalidStates.forEach { state ->
            assertEquals(
                ValidationError.INVALID_REVIEW_STATE,
                validationError { scheduler.schedule(state, 4, reviewedAt) },
            )
        }
        assertEquals(
            ValidationError.INVALID_REVIEW_STATE,
            validationError { scheduler.schedule(schedule(), 4, reviewedAt = -1L) },
        )
    }

    @Test
    fun scheduleUsesInjectedClockAndIsDeterministic() {
        var now = 777_000L
        val scheduler = Sm2Scheduler { now }
        val current = schedule()
        val first = scheduler.schedule(current, 4)

        assertEquals(777_000L, first.reviewedAt)
        assertEquals(777_000L + MILLIS_PER_DAY, first.nextDueAt)
        assertEquals(777_000L, first.schedule.lastReviewedAt)

        now = 888_000L
        val second = scheduler.schedule(current, 4)
        assertEquals(888_000L, second.reviewedAt)
        assertEquals(1, second.newIntervalDays)
        assertEquals(888_000L + MILLIS_PER_DAY, second.nextDueAt)

        val fixed = Sm2Scheduler { 1_234L }
        assertEquals(fixed.schedule(current, 5), fixed.schedule(current, 5))
        assertEquals(fixed.schedule(current, 5).hashCode(), fixed.schedule(current, 5).hashCode())
    }

    @Test
    fun reviewRatingMapsExactlyFourGradesToSm2Quality() {
        assertEquals(0, ReviewRating.AGAIN.quality)
        assertEquals(3, ReviewRating.HARD.quality)
        assertEquals(4, ReviewRating.GOOD.quality)
        assertEquals(5, ReviewRating.EASY.quality)
        assertEquals(ReviewRating.AGAIN, ReviewRating.fromQuality(0))
        assertEquals(ReviewRating.HARD, ReviewRating.fromQuality(3))
        assertEquals(ReviewRating.GOOD, ReviewRating.fromQuality(4))
        assertEquals(ReviewRating.EASY, ReviewRating.fromQuality(5))
        assertEquals(null, ReviewRating.fromQuality(1))
        assertEquals(null, ReviewRating.fromQuality(2))
        assertEquals(null, ReviewRating.fromQuality(6))
    }
}
