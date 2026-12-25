package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.repository.ReviewRepository

/**
 * Submits a graded review for a flashcard. The repository updates the
 * schedule and appends the history event atomically.
 */
class SubmitReviewUseCase(
    private val reviewRepository: ReviewRepository,
) {
    suspend operator fun invoke(flashcardId: Long, rating: ReviewRating): ReviewResult {
        if (flashcardId <= 0L) {
            throw ValidationException(ValidationError.INVALID_FLASHCARD_ID)
        }
        return reviewRepository.submitReview(flashcardId, rating)
    }
}
