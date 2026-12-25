package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow

/**
 * Observes the due-review queue. The queue is driven by the repository and
 * updates automatically when schedules change.
 */
class GetDueFlashcardsUseCase(
    private val reviewRepository: ReviewRepository,
) {
    operator fun invoke(): Flow<List<ReviewQueueItem>> =
        reviewRepository.observeDueQueue()
}
