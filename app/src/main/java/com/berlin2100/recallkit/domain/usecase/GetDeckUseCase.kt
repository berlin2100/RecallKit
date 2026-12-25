package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class GetDeckUseCase(private val repository: DeckRepository) {
    operator fun invoke(deckId: Long): Flow<Deck?> =
        if (deckId <= 0L) flowOf(null) else repository.observeDeck(deckId)
}
