package com.berlin2100.recallkit.domain.model

/**
 * A due flashcard together with its deck title and current scheduling state.
 * Used by the review queue and review session.
 */
data class ReviewQueueItem(
    val flashcard: Flashcard,
    val deckTitle: String,
    val schedule: ReviewSchedule,
)
