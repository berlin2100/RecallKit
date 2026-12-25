package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.repository.SearchRepository
import com.berlin2100.recallkit.domain.usecase.GetDeckCardsUseCase
import com.berlin2100.recallkit.domain.usecase.SearchUseCase
import com.berlin2100.recallkit.testing.FakeFlashcardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchOrganizationUseCasesTest {

    private class RecordingSearchRepository : SearchRepository {
        val calls = mutableListOf<Pair<String, Long?>>()
        var results = SearchResults()

        override fun search(query: String, deckId: Long?): Flow<SearchResults> {
            calls += query to deckId
            return flowOf(results)
        }
    }

    @Test
    fun searchUseCaseTrimsQueryAndDelegatesGlobalScope() = runTest {
        val repository = RecordingSearchRepository()
        val useCase = SearchUseCase(repository)
        val expected = SearchResults(
            deckMatches = listOf(
                DeckSummary(
                    deck = Deck(1L, "Biology", "", 1L, 1L),
                    cardCount = 1,
                ),
            ),
        )
        repository.results = expected

        val result = useCase("  cell  ").first()

        assertEquals(expected, result)
        assertEquals(listOf<Pair<String, Long?>>("cell" to null), repository.calls)
    }

    @Test
    fun searchUseCasePassesPositiveDeckScope() = runTest {
        val repository = RecordingSearchRepository()
        val useCase = SearchUseCase(repository)

        useCase("cell", deckId = 5L).first()

        assertEquals(listOf<Pair<String, Long?>>("cell" to 5L), repository.calls)
    }

    @Test
    fun searchUseCaseReturnsEmptyForBlankQueryWithoutCallingRepository() = runTest {
        val repository = RecordingSearchRepository()
        val useCase = SearchUseCase(repository)

        assertTrue(useCase("").first().isEmpty)
        assertTrue(useCase("   ").first().isEmpty)
        assertTrue(useCase("\n\t").first().isEmpty)

        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun searchUseCaseReturnsEmptyForNonPositiveDeckScopeWithoutCallingRepository() = runTest {
        val repository = RecordingSearchRepository()
        val useCase = SearchUseCase(repository)

        assertTrue(useCase("cell", deckId = 0L).first().isEmpty)
        assertTrue(useCase("cell", deckId = -3L).first().isEmpty)

        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun getDeckCardsUseCaseDelegatesPositiveDeckId() = runTest {
        val repository = FakeFlashcardRepository()
        val card = Flashcard(1L, 4L, "Cell", "Unit", 10L, 10L)
        repository.seed(
            card = card,
            dueAt = 500L,
            lastReviewedAt = 200L,
            hasReviewHistory = true,
        )
        val useCase = GetDeckCardsUseCase(repository)

        val cards = useCase(4L).first()

        assertEquals(1, cards.size)
        assertEquals(card, cards.single().flashcard)
        assertEquals(500L, cards.single().dueAt)
        assertEquals(200L, cards.single().lastReviewedAt)
        assertTrue(cards.single().hasReviewHistory)
        assertEquals(listOf(4L), repository.observedDeckCardDeckIds)
    }

    @Test
    fun getDeckCardsUseCaseReturnsEmptyForNonPositiveDeckIdWithoutRepositoryCall() = runTest {
        val repository = FakeFlashcardRepository()
        val useCase = GetDeckCardsUseCase(repository)

        assertTrue(useCase(0L).first().isEmpty())
        assertTrue(useCase(-1L).first().isEmpty())
        assertTrue(repository.observedDeckCardDeckIds.isEmpty())
    }
}
