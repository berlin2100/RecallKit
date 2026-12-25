package com.berlin2100.recallkit.core.database

/**
 * Read-only projection joining a deck with its number of flashcards.
 */
data class DeckWithCardCount(
    val id: Long,
    val title: String,
    val description: String,
    val createdAt: Long,
    val updatedAt: Long,
    val cardCount: Int,
)
