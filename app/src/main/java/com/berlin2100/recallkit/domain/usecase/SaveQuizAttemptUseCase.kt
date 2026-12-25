package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.repository.QuizRepository

/** Validates and persists a completed quiz attempt atomically. */
class SaveQuizAttemptUseCase(
    private val repository: QuizRepository,
) {
    suspend operator fun invoke(submission: QuizSubmission): QuizAttempt {
        if (submission.deckId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DECK_ID)
        }
        if (submission.deckTitle.isBlank() || submission.startedAt < 0L) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        if (submission.questions.isEmpty() ||
            submission.questions.size != submission.selectedOptionIndices.size
        ) {
            throw ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION)
        }
        return repository.saveCompletedAttempt(submission)
    }
}
