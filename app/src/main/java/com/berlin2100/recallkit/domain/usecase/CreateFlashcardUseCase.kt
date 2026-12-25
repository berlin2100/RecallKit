package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.FlashcardRepository

class CreateFlashcardUseCase(private val repository: FlashcardRepository) {
    suspend operator fun invoke(deckId: Long, question: String, answer: String): Long {
        if (deckId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DECK_ID)
        }
        val trimmedQuestion = question.trim()
        if (trimmedQuestion.isEmpty()) {
            throw ValidationException(ValidationError.BLANK_QUESTION)
        }
        val trimmedAnswer = answer.trim()
        if (trimmedAnswer.isEmpty()) {
            throw ValidationException(ValidationError.BLANK_ANSWER)
        }
        return repository.createFlashcard(deckId, trimmedQuestion, trimmedAnswer)
    }
}
