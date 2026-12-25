package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.DeckRepository

class CreateDeckUseCase(private val repository: DeckRepository) {
    suspend operator fun invoke(title: String, description: String): Long {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            throw ValidationException(ValidationError.BLANK_DECK_TITLE)
        }
        return repository.createDeck(trimmedTitle, description.trim())
    }
}
