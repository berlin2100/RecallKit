package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.SearchResults
import kotlinx.coroutines.flow.Flow

/**
 * Offline search boundary backed by Room queries. Searching is read-only and
 * never modifies decks, flashcards, schedules, or review history.
 */
interface SearchRepository {

    /**
     * Observes deck-title, question, and answer matches for [query].
     *
     * When [deckId] is `null` the search spans every deck. When a positive
     * [deckId] is supplied only flashcards in that deck are searched and deck
     * title matches are not returned.
     */
    fun search(query: String, deckId: Long? = null): Flow<SearchResults>
}
