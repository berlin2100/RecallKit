package com.berlin2100.recallkit.domain.model

/**
 * A user-created collection of flashcards.
 *
 * Domain models are plain Kotlin types: they carry no Room or Android
 * framework annotations and are safe to use from use cases and ViewModels.
 */
data class Deck(
    val id: Long,
    val title: String,
    val description: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * A deck together with the number of flashcards it currently contains.
 */
data class DeckSummary(
    val deck: Deck,
    val cardCount: Int,
)
