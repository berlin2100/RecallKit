package com.berlin2100.recallkit.domain.organization

import com.berlin2100.recallkit.domain.model.CardReviewFilter
import com.berlin2100.recallkit.domain.model.CardSortOption
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.DeckSortOption
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.SortDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class OrganizationSortersTest {

    private fun summary(
        id: Long,
        title: String,
        createdAt: Long,
        updatedAt: Long,
        cardCount: Int,
    ) = DeckSummary(
        deck = Deck(
            id = id,
            title = title,
            description = "Description $id",
            createdAt = createdAt,
            updatedAt = updatedAt,
        ),
        cardCount = cardCount,
    )

    private fun cardItem(
        id: Long,
        question: String,
        createdAt: Long,
        dueAt: Long,
        hasReviewHistory: Boolean = false,
        lastReviewedAt: Long? = null,
        answer: String = "Answer $id",
    ) = DeckCardItem(
        flashcard = Flashcard(
            id = id,
            deckId = 1L,
            question = question,
            answer = answer,
            createdAt = createdAt,
            updatedAt = createdAt + 5L,
        ),
        dueAt = dueAt,
        lastReviewedAt = lastReviewedAt,
        hasReviewHistory = hasReviewHistory,
    )

    @Test
    fun deckSortByAlphabeticalIsCaseInsensitiveAndDirectional() {
        val decks = listOf(
            summary(1L, "Zebra", createdAt = 30L, updatedAt = 10L, cardCount = 1),
            summary(2L, "apple", createdAt = 10L, updatedAt = 30L, cardCount = 3),
            summary(3L, "Mango", createdAt = 20L, updatedAt = 20L, cardCount = 2),
        )

        assertEquals(
            listOf("apple", "Mango", "Zebra"),
            DeckOrganizer.sort(decks, DeckSortOption.ALPHABETICAL, SortDirection.ASCENDING)
                .map { it.deck.title },
        )
        assertEquals(
            listOf("Zebra", "Mango", "apple"),
            DeckOrganizer.sort(decks, DeckSortOption.ALPHABETICAL, SortDirection.DESCENDING)
                .map { it.deck.title },
        )
    }

    @Test
    fun deckSortByCreationUpdatedAndCardCount() {
        val decks = listOf(
            summary(1L, "A", createdAt = 30L, updatedAt = 10L, cardCount = 1),
            summary(2L, "B", createdAt = 10L, updatedAt = 30L, cardCount = 3),
            summary(3L, "C", createdAt = 20L, updatedAt = 20L, cardCount = 2),
        )

        assertEquals(
            listOf(2L, 3L, 1L),
            DeckOrganizer.sort(decks, DeckSortOption.CREATION_DATE, SortDirection.ASCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(1L, 3L, 2L),
            DeckOrganizer.sort(decks, DeckSortOption.CREATION_DATE, SortDirection.DESCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            DeckOrganizer.sort(decks, DeckSortOption.UPDATED_DATE, SortDirection.DESCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(1L, 3L, 2L),
            DeckOrganizer.sort(decks, DeckSortOption.UPDATED_DATE, SortDirection.ASCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(1L, 3L, 2L),
            DeckOrganizer.sort(decks, DeckSortOption.CARD_COUNT, SortDirection.ASCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            DeckOrganizer.sort(decks, DeckSortOption.CARD_COUNT, SortDirection.DESCENDING)
                .map { it.deck.id },
        )
    }

    @Test
    fun deckSortBreaksTiesByAscendingIdRegardlessOfDirection() {
        val decks = listOf(
            summary(9L, "Same", createdAt = 10L, updatedAt = 10L, cardCount = 4),
            summary(3L, "Same", createdAt = 10L, updatedAt = 10L, cardCount = 4),
        )

        assertEquals(
            listOf(3L, 9L),
            DeckOrganizer.sort(decks, DeckSortOption.ALPHABETICAL, SortDirection.ASCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(3L, 9L),
            DeckOrganizer.sort(decks, DeckSortOption.ALPHABETICAL, SortDirection.DESCENDING)
                .map { it.deck.id },
        )
        assertEquals(
            listOf(3L, 9L),
            DeckOrganizer.sort(decks, DeckSortOption.CREATION_DATE, SortDirection.DESCENDING)
                .map { it.deck.id },
        )
    }

    @Test
    fun deckSortHandlesPersianTitles() {
        val decks = listOf(
            summary(1L, "مادر", createdAt = 1L, updatedAt = 1L, cardCount = 0),
            summary(2L, "برادر", createdAt = 2L, updatedAt = 2L, cardCount = 0),
            summary(3L, "سیب", createdAt = 3L, updatedAt = 3L, cardCount = 0),
        )

        val sorted = DeckOrganizer.sort(decks, DeckSortOption.ALPHABETICAL, SortDirection.ASCENDING)

        assertEquals(listOf("برادر", "سیب", "مادر"), sorted.map { it.deck.title })
    }

    @Test
    fun cardFilterSelectsDueUpcomingAndNoHistoryIncludingDueBoundary() {
        val cards = listOf(
            cardItem(1L, "Past", createdAt = 10L, dueAt = 999L, hasReviewHistory = true),
            cardItem(2L, "Boundary", createdAt = 20L, dueAt = 1_000L, hasReviewHistory = false),
            cardItem(3L, "Future new", createdAt = 30L, dueAt = 1_001L, hasReviewHistory = false),
            cardItem(4L, "Future reviewed", createdAt = 40L, dueAt = 5_000L, hasReviewHistory = true),
        )

        assertEquals(
            listOf(1L, 2L),
            CardOrganizer.organize(
                cards = cards,
                filter = CardReviewFilter.DUE,
                sort = CardSortOption.CREATION_ORDER,
                direction = SortDirection.ASCENDING,
                now = 1_000L,
            ).map { it.flashcard.id },
        )
        assertEquals(
            listOf(3L, 4L),
            CardOrganizer.organize(
                cards = cards,
                filter = CardReviewFilter.UPCOMING,
                sort = CardSortOption.CREATION_ORDER,
                direction = SortDirection.ASCENDING,
                now = 1_000L,
            ).map { it.flashcard.id },
        )
        assertEquals(
            listOf(2L, 3L),
            CardOrganizer.organize(
                cards = cards,
                filter = CardReviewFilter.NO_REVIEW_HISTORY,
                sort = CardSortOption.CREATION_ORDER,
                direction = SortDirection.ASCENDING,
                now = 1_000L,
            ).map { it.flashcard.id },
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L),
            CardOrganizer.organize(
                cards = cards,
                filter = CardReviewFilter.ALL,
                sort = CardSortOption.CREATION_ORDER,
                direction = SortDirection.ASCENDING,
                now = 1_000L,
            ).map { it.flashcard.id },
        )
    }

    @Test
    fun cardSortByCreationQuestionAndDueDate() {
        val cards = listOf(
            cardItem(1L, "Zebra", createdAt = 30L, dueAt = 300L, hasReviewHistory = true),
            cardItem(2L, "apple", createdAt = 10L, dueAt = 100L, hasReviewHistory = false),
            cardItem(3L, "Mango", createdAt = 20L, dueAt = 200L, hasReviewHistory = true),
        )

        fun sorted(option: CardSortOption, direction: SortDirection) =
            CardOrganizer.organize(
                cards = cards,
                filter = CardReviewFilter.ALL,
                sort = option,
                direction = direction,
                now = 500L,
            ).map { it.flashcard.id }

        assertEquals(listOf(2L, 3L, 1L), sorted(CardSortOption.CREATION_ORDER, SortDirection.ASCENDING))
        assertEquals(listOf(1L, 3L, 2L), sorted(CardSortOption.CREATION_ORDER, SortDirection.DESCENDING))
        assertEquals(listOf(2L, 3L, 1L), sorted(CardSortOption.QUESTION_ALPHABETICAL, SortDirection.ASCENDING))
        assertEquals(listOf(1L, 3L, 2L), sorted(CardSortOption.QUESTION_ALPHABETICAL, SortDirection.DESCENDING))
        assertEquals(listOf(2L, 3L, 1L), sorted(CardSortOption.NEXT_REVIEW_DATE, SortDirection.ASCENDING))
        assertEquals(listOf(1L, 3L, 2L), sorted(CardSortOption.NEXT_REVIEW_DATE, SortDirection.DESCENDING))
    }

    @Test
    fun cardFilterAndSortPreserveUnderlyingScheduleData() {
        val cards = listOf(
            cardItem(
                id = 1L,
                question = "Q",
                createdAt = 10L,
                dueAt = 300L,
                hasReviewHistory = true,
                lastReviewedAt = 250L,
            ),
            cardItem(
                id = 2L,
                question = "Q",
                createdAt = 10L,
                dueAt = 200L,
                hasReviewHistory = false,
                lastReviewedAt = null,
            ),
        )

        val result = CardOrganizer.organize(
            cards = cards,
            filter = CardReviewFilter.ALL,
            sort = CardSortOption.NEXT_REVIEW_DATE,
            direction = SortDirection.DESCENDING,
            now = 1_000L,
        )

        assertEquals(listOf(1L, 2L), result.map { it.flashcard.id })
        assertEquals(cards[0], result[0])
        assertEquals(cards[1], result[1])
        assertEquals(cards, cards)
    }

    @Test
    fun cardSortBreaksTiesByAscendingIdRegardlessOfDirection() {
        val cards = listOf(
            cardItem(8L, "Same", createdAt = 10L, dueAt = 100L),
            cardItem(4L, "Same", createdAt = 10L, dueAt = 100L),
        )

        for (option in CardSortOption.entries) {
            for (direction in SortDirection.entries) {
                val ids = CardOrganizer.organize(
                    cards = cards,
                    filter = CardReviewFilter.ALL,
                    sort = option,
                    direction = direction,
                    now = 0L,
                ).map { it.flashcard.id }
                assertEquals(listOf(4L, 8L), ids)
            }
        }
    }
}
