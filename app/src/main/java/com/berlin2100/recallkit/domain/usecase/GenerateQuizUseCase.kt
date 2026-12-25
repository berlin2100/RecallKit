package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.repository.QuizRepository

/** Validates inputs and generates a randomized multiple-choice quiz. */
class GenerateQuizUseCase(
    private val repository: QuizRepository,
) {
    suspend operator fun invoke(deckId: Long, questionCount: Int): GeneratedQuiz {
        if (deckId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DECK_ID)
        }
        if (questionCount <= 0) {
            throw ValidationException(ValidationError.INVALID_QUESTION_COUNT)
        }
        return repository.generateQuiz(deckId, questionCount)
    }
}
