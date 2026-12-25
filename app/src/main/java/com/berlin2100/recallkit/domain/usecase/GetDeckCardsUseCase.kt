package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.repository.FlashcardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Observes the cards of a deck enriched with due date, last-review timestamp,
 * and review-history existence for filtering and sorting.
 */
class GetDeckCardsUseCase(private val repository: FlashcardRepository) {
    operator fun invoke(deckId: Long): Flow<List<DeckCardItem>> =
        if (deckId <= 0L) flowOf(emptyList()) else repository.observeDeckCards(deckId)
}
