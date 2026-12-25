package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow

/**
 * Observes the due and upcoming review counts for dashboards and review
 * overviews.
 */
class GetReviewSummaryUseCase(
    private val reviewRepository: ReviewRepository,
) {
    operator fun invoke(): Flow<ReviewSummary> =
        reviewRepository.observeSummary()
}
