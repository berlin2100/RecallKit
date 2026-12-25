package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.model.ReviewSummary
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for spaced-repetition scheduling and review history.
 * Implementations treat Room as the single source of truth and emit changes
 * through [Flow]s.
 */
interface ReviewRepository {

    /** Observes cards due at or before the current time, earliest due first. */
    fun observeDueQueue(): Flow<List<ReviewQueueItem>>

    /** Observes counts of due and future-scheduled cards. */
    fun observeSummary(): Flow<ReviewSummary>

    /** Observes recent review history, newest first, capped at [limit]. */
    fun observeHistory(limit: Int = DEFAULT_HISTORY_LIMIT): Flow<List<ReviewHistoryItem>>

    /**
     * Reads the current schedule, applies SM-2, updates the schedule, and
     * records a review event atomically. Throws
     * [com.berlin2100.recallkit.domain.exception.NotFoundException] when the
     * flashcard or its schedule does not exist.
     */
    suspend fun submitReview(flashcardId: Long, rating: ReviewRating): ReviewResult

    companion object {
        const val DEFAULT_HISTORY_LIMIT = 200
    }
}
