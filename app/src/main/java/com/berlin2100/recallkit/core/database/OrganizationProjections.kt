package com.berlin2100.recallkit.core.database

/**
 * Read-only projection joining a flashcard with its current review schedule
 * and whether any review event exists. Used by deck-level filtering/sorting.
 */
data class CardOrganizationRow(
    val flashcardId: Long,
    val deckId: Long,
    val question: String,
    val answer: String,
    val createdAt: Long,
    val updatedAt: Long,
    val dueAt: Long,
    val lastReviewedAt: Long?,
    val hasReviewHistory: Int,
)

/**
 * Read-only projection joining a matching flashcard with its deck title and
 * flags describing which fields matched the search pattern.
 */
data class FlashcardSearchRow(
    val flashcardId: Long,
    val deckId: Long,
    val deckTitle: String,
    val question: String,
    val answer: String,
    val createdAt: Long,
    val updatedAt: Long,
    val questionMatches: Int,
    val answerMatches: Int,
)
