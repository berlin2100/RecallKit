package com.berlin2100.recallkit.domain.model

/**
 * Shared organization models for Phase 6 (search and organization).
 *
 * These types are plain Kotlin and contain no Android or Room references so
 * sorting, filtering, and search-result mapping can be unit tested on the JVM.
 */
enum class SortDirection {
    ASCENDING,
    DESCENDING,
}

enum class DeckSortOption {
    ALPHABETICAL,
    CREATION_DATE,
    CARD_COUNT,
    UPDATED_DATE,
}

enum class CardReviewFilter {
    ALL,
    DUE,
    UPCOMING,
    NO_REVIEW_HISTORY,
}

enum class CardSortOption {
    CREATION_ORDER,
    QUESTION_ALPHABETICAL,
    NEXT_REVIEW_DATE,
}

enum class CardMatchField {
    QUESTION,
    ANSWER,
    QUESTION_AND_ANSWER,
}

/**
 * A flashcard enriched with its current scheduling metadata for deck-level
 * organization. Read-only: the underlying review schedule and history are
 * never modified by filtering or sorting.
 */
data class DeckCardItem(
    val flashcard: Flashcard,
    val dueAt: Long,
    val lastReviewedAt: Long?,
    val hasReviewHistory: Boolean,
)

/**
 * A flashcard search match together with the deck it belongs to and the field
 * that matched the query.
 */
data class CardSearchMatch(
    val flashcard: Flashcard,
    val deckTitle: String,
    val matchField: CardMatchField,
)

/**
 * Results of one offline search. Deck title matches and flashcard question or
 * answer matches are kept separate so the UI can present them as sections and
 * highlight the matched field.
 */
data class SearchResults(
    val deckMatches: List<DeckSummary> = emptyList(),
    val cardMatches: List<CardSearchMatch> = emptyList(),
) {
    val totalCount: Int
        get() = deckMatches.size + cardMatches.size

    val isEmpty: Boolean
        get() = deckMatches.isEmpty() && cardMatches.isEmpty()
}
