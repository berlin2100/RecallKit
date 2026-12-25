package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.repository.QuizRepository
import kotlinx.coroutines.flow.Flow

/** Observes decks together with their quiz eligibility for the Quiz Center. */
class GetQuizDecksUseCase(
    private val repository: QuizRepository,
) {
    operator fun invoke(): Flow<List<QuizDeckOption>> = repository.observeQuizDecks()
}
