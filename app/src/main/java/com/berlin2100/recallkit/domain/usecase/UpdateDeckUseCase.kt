package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.DeckRepository

class UpdateDeckUseCase(private val repository: DeckRepository) {
    suspend operator fun invoke(deckId: Long, title: String, description: String) {
        if (deckId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DECK_ID)
        }
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            throw ValidationException(ValidationError.BLANK_DECK_TITLE)
        }
        repository.updateDeck(deckId, trimmedTitle, description.trim())
    }
}
