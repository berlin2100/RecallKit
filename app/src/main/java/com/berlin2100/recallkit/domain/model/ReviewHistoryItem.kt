package com.berlin2100.recallkit.domain.model

/**
 * A review history entry enriched with the reviewed card's question and deck
 * title for display. The underlying [event] keeps all scheduling details.
 */
data class ReviewHistoryItem(
    val event: ReviewEvent,
    val flashcardQuestion: String,
    val deckTitle: String,
)
