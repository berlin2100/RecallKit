package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Observes the next card due for review, or `null` when nothing is due.
 */
class GetNextReviewUseCase(
    private val reviewRepository: ReviewRepository,
) {
    operator fun invoke(): Flow<ReviewQueueItem?> =
        reviewRepository.observeDueQueue().map { queue -> queue.firstOrNull() }
}
