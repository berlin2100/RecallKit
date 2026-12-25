package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.SearchDao
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.data.mapper.toSearchMatch
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.repository.SearchRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Room-backed offline search over deck titles and flashcard questions/answers.
 *
 * Search input is trimmed and escaped so `%`, `_`, and `\` are treated as
 * literal characters rather than SQL wildcards. Global searches query decks
 * and flashcards separately and combine their reactive results; deck-scoped
 * searches query only that deck's flashcards.
 */
class SearchRepositoryImpl(
    private val searchDao: SearchDao,
) : SearchRepository {

    override fun search(query: String, deckId: Long?): Flow<SearchResults> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return flowOf(SearchResults())
        if (deckId != null && deckId <= 0L) return flowOf(SearchResults())
        val pattern = likePattern(trimmed)

        val deckFlow: Flow<List<DeckSummary>> =
            if (deckId == null) {
                searchDao.searchDecks(pattern)
                    .map { rows -> rows.map { it.toDomain() } }
            } else {
                flowOf(emptyList())
            }
        val cardFlow = if (deckId == null) {
            searchDao.searchFlashcards(pattern)
        } else {
            searchDao.searchFlashcardsInDeck(deckId, pattern)
        }

        return combine(deckFlow, cardFlow) { decks, cards ->
            SearchResults(
                deckMatches = decks,
                cardMatches = cards.map { it.toSearchMatch() },
            )
        }.mapDatabaseErrors("search")
    }

    companion object {
        /**
         * Wraps [query] in a `LIKE` contains pattern, escaping the SQL
         * wildcard characters `%` and `_` and the escape character `\`.
         */
        fun likePattern(query: String): String {
            val escaped = buildString(query.length + 2) {
                append('%')
                query.forEach { char ->
                    when (char) {
                        '\\', '%', '_' -> {
                            append('\\')
                            append(char)
                        }
                        else -> append(char)
                    }
                }
                append('%')
            }
            return escaped
        }
    }
}
