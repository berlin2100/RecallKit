package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.repository.SearchRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Validates and trims search input before delegating to [SearchRepository].
 * Blank queries and non-positive deck scopes resolve to empty results without
 * touching the database.
 */
class SearchUseCase(private val repository: SearchRepository) {

    operator fun invoke(query: String, deckId: Long? = null): Flow<SearchResults> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return flowOf(SearchResults())
        if (deckId != null && deckId <= 0L) return flowOf(SearchResults())
        return repository.search(trimmed, deckId)
    }
}
