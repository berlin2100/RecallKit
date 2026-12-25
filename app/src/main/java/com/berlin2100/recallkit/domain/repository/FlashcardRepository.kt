package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.Flashcard
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for flashcards. Implementations must treat their backing
 * store as the single source of truth and emit updates through [Flow]s.
 */
interface FlashcardRepository {

    /** Observes all cards in a deck in stable creation order. */
    fun observeFlashcards(deckId: Long): Flow<List<Flashcard>>

    /**
     * Observes all cards in a deck with due date, last-review timestamp, and
     * review-history presence for filtering and sorting.
     */
    fun observeDeckCards(deckId: Long): Flow<List<DeckCardItem>>

    /** Observes a single card, emitting `null` when it does not exist. */
    fun observeFlashcard(flashcardId: Long): Flow<Flashcard?>

    /** Creates a card in an existing deck and returns its generated identifier. */
    suspend fun createFlashcard(deckId: Long, question: String, answer: String): Long

    /** Updates an existing card, throwing [com.berlin2100.recallkit.domain.exception.NotFoundException] if absent. */
    suspend fun updateFlashcard(flashcardId: Long, question: String, answer: String)

    /** Deletes a card. Deleting an already absent card is a no-op. */
    suspend fun deleteFlashcard(flashcardId: Long)
}
