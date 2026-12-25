package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for decks. Implementations must treat their backing
 * store as the single source of truth and emit updates through [Flow]s.
 */
interface DeckRepository {

    /** Observes every deck together with its card count, newest-updated first. */
    fun observeDecks(): Flow<List<DeckSummary>>

    /** Observes a single deck, emitting `null` when it does not exist. */
    fun observeDeck(deckId: Long): Flow<Deck?>

    /** Creates a deck and returns its generated identifier. */
    suspend fun createDeck(title: String, description: String): Long

    /** Updates an existing deck, throwing [com.berlin2100.recallkit.domain.exception.NotFoundException] if absent. */
    suspend fun updateDeck(deckId: Long, title: String, description: String)

    /** Deletes a deck and (via the persistence layer) all of its flashcards. */
    suspend fun deleteDeck(deckId: Long)
}
