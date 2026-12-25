package com.berlin2100.recallkit.domain.organization

import com.berlin2100.recallkit.domain.model.CardReviewFilter
import com.berlin2100.recallkit.domain.model.CardSortOption
import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.DeckSortOption
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.SortDirection

/**
 * Pure sorting rules for the deck list. Ties are broken by ascending deck id
 * so ordering is deterministic regardless of the chosen direction.
 */
object DeckOrganizer {

    fun sort(
        decks: List<DeckSummary>,
        option: DeckSortOption,
        direction: SortDirection,
    ): List<DeckSummary> {
        val comparator = Comparator<DeckSummary> { a, b ->
            val primary = when (option) {
                DeckSortOption.ALPHABETICAL -> compareText(a.deck.title, b.deck.title)
                DeckSortOption.CREATION_DATE -> a.deck.createdAt.compareTo(b.deck.createdAt)
                DeckSortOption.CARD_COUNT -> a.cardCount.compareTo(b.cardCount)
                DeckSortOption.UPDATED_DATE -> a.deck.updatedAt.compareTo(b.deck.updatedAt)
            }
            val directed = if (direction == SortDirection.ASCENDING) primary else -primary
            if (directed != 0) directed else a.deck.id.compareTo(b.deck.id)
        }
        return decks.sortedWith(comparator)
    }

    private fun compareText(a: String, b: String): Int {
        val insensitive = a.compareTo(b, ignoreCase = true)
        return if (insensitive != 0) insensitive else a.compareTo(b)
    }
}

/**
 * Pure filtering and sorting rules for the flashcards inside a deck.
 *
 * - [CardReviewFilter.DUE] keeps cards with `dueAt <= now`.
 * - [CardReviewFilter.UPCOMING] keeps cards with `dueAt > now`.
 * - [CardReviewFilter.NO_REVIEW_HISTORY] keeps cards with no review events.
 *
 * Ties are broken by ascending flashcard id for deterministic output.
 */
object CardOrganizer {

    fun organize(
        cards: List<DeckCardItem>,
        filter: CardReviewFilter,
        sort: CardSortOption,
        direction: SortDirection,
        now: Long,
    ): List<DeckCardItem> {
        val filtered = cards.filter { item ->
            when (filter) {
                CardReviewFilter.ALL -> true
                CardReviewFilter.DUE -> item.dueAt <= now
                CardReviewFilter.UPCOMING -> item.dueAt > now
                CardReviewFilter.NO_REVIEW_HISTORY -> !item.hasReviewHistory
            }
        }
        val comparator = Comparator<DeckCardItem> { a, b ->
            val primary = when (sort) {
                CardSortOption.CREATION_ORDER ->
                    a.flashcard.createdAt.compareTo(b.flashcard.createdAt)
                CardSortOption.QUESTION_ALPHABETICAL ->
                    compareText(a.flashcard.question, b.flashcard.question)
                CardSortOption.NEXT_REVIEW_DATE ->
                    a.dueAt.compareTo(b.dueAt)
            }
            val directed = if (direction == SortDirection.ASCENDING) primary else -primary
            if (directed != 0) directed else a.flashcard.id.compareTo(b.flashcard.id)
        }
        return filtered.sortedWith(comparator)
    }

    private fun compareText(a: String, b: String): Int {
        val insensitive = a.compareTo(b, ignoreCase = true)
        return if (insensitive != 0) insensitive else a.compareTo(b)
    }
}
