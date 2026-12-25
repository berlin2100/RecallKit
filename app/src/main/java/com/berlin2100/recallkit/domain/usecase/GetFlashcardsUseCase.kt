package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.repository.FlashcardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class GetFlashcardsUseCase(private val repository: FlashcardRepository) {
    operator fun invoke(deckId: Long): Flow<List<Flashcard>> =
        if (deckId <= 0L) flowOf(emptyList()) else repository.observeFlashcards(deckId)
}
