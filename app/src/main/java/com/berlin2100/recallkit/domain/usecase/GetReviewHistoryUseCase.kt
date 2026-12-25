package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow

/**
 * Observes recent review history, newest first. The default limit keeps the
 * history screen lightweight on low-memory devices.
 */
class GetReviewHistoryUseCase(
    private val reviewRepository: ReviewRepository,
) {
    operator fun invoke(
        limit: Int = ReviewRepository.DEFAULT_HISTORY_LIMIT,
    ): Flow<List<ReviewHistoryItem>> {
        if (limit <= 0) {
            throw ValidationException(ValidationError.INVALID_HISTORY_LIMIT)
        }
        return reviewRepository.observeHistory(limit)
    }
}
