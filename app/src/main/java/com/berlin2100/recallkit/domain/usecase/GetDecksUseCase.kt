package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow

class GetDecksUseCase(private val repository: DeckRepository) {
    operator fun invoke(): Flow<List<DeckSummary>> = repository.observeDecks()
}
