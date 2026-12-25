package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.FlashcardRepository

class DeleteFlashcardUseCase(private val repository: FlashcardRepository) {
    suspend operator fun invoke(flashcardId: Long) {
        if (flashcardId <= 0L) {
            throw ValidationException(ValidationError.INVALID_FLASHCARD_ID)
        }
        repository.deleteFlashcard(flashcardId)
    }
}
