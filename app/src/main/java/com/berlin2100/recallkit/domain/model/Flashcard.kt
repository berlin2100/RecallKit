package com.berlin2100.recallkit.domain.model

/**
 * A question/answer pair that belongs to exactly one [Deck].
 */
data class Flashcard(
    val id: Long,
    val deckId: Long,
    val question: String,
    val answer: String,
    val createdAt: Long,
    val updatedAt: Long,
)
