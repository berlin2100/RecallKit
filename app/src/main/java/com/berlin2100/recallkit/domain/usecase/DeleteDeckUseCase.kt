package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.DeckRepository

class DeleteDeckUseCase(private val repository: DeckRepository) {
    suspend operator fun invoke(deckId: Long) {
        if (deckId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DECK_ID)
        }
        repository.deleteDeck(deckId)
    }
}
