package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.FlashcardRepository

class UpdateFlashcardUseCase(private val repository: FlashcardRepository) {
    suspend operator fun invoke(flashcardId: Long, question: String, answer: String) {
        if (flashcardId <= 0L) {
            throw ValidationException(ValidationError.INVALID_FLASHCARD_ID)
        }
        val trimmedQuestion = question.trim()
        if (trimmedQuestion.isEmpty()) {
            throw ValidationException(ValidationError.BLANK_QUESTION)
        }
        val trimmedAnswer = answer.trim()
        if (trimmedAnswer.isEmpty()) {
            throw ValidationException(ValidationError.BLANK_ANSWER)
        }
        repository.updateFlashcard(flashcardId, trimmedQuestion, trimmedAnswer)
    }
}
