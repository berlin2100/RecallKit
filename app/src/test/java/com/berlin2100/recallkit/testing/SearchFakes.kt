package com.berlin2100.recallkit.testing

import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.core.database.DeckWithCardCount
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.core.database.FlashcardSearchRow
import com.berlin2100.recallkit.core.database.SearchDao
import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.repository.SearchRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory fake SearchDao that mirrors SQLite `LIKE ... ESCAPE '\'`
 * substring semantics, including ASCII case-insensitivity and literal
 * matching for Persian text. Useful for JVM repository and use case tests.
 */
class FakeSearchDao : SearchDao {

    private val decks = MutableStateFlow<List<DeckEntity>>(emptyList())
    private val cards = MutableStateFlow<List<FlashcardEntity>>(emptyList())

    var observeFailure: Throwable? = null
    var searchDecksCalls = 0
    var searchFlashcardsCalls = 0
    var searchFlashcardsInDeckCalls = 0
    var lastPattern: String? = null
    var lastScopedDeckId: Long? = null
    var lastScopedPattern: String? = null

    fun seedDecks(vararg entities: DeckEntity) {
        decks.value = entities.toList()
    }

    fun seedCards(vararg entities: FlashcardEntity) {
        cards.value = entities.toList()
    }

    fun addDeck(entity: DeckEntity) {
        decks.update { it + entity }
    }

    fun addCard(entity: FlashcardEntity) {
        cards.update { it + entity }
    }

    fun removeCard(cardId: Long) {
        cards.update { list -> list.filterNot { it.id == cardId } }
    }

    override fun searchDecks(pattern: String): Flow<List<DeckWithCardCount>> = observe {
        searchDecksCalls += 1
        lastPattern = pattern
        val counts = cards.value.groupingBy { it.deckId }.eachCount()
        decks.value
            .filter { sqlLike(it.title, pattern) }
            .sortedWith(
                compareBy<DeckEntity> { it.title.lowercase() }
                    .thenBy { it.title }
                    .thenBy { it.id },
            )
            .map { deck ->
                DeckWithCardCount(
                    id = deck.id,
                    title = deck.title,
                    description = deck.description,
                    createdAt = deck.createdAt,
                    updatedAt = deck.updatedAt,
                    cardCount = counts[deck.id] ?: 0,
                )
            }
    }

    override fun searchFlashcards(pattern: String): Flow<List<FlashcardSearchRow>> = observe {
        searchFlashcardsCalls += 1
        lastPattern = pattern
        cardSearchRows(pattern) { true }
    }

    override fun searchFlashcardsInDeck(
        deckId: Long,
        pattern: String,
    ): Flow<List<FlashcardSearchRow>> = observe {
        searchFlashcardsInDeckCalls += 1
        lastScopedDeckId = deckId
        lastScopedPattern = pattern
        cardSearchRows(pattern) { card -> card.deckId == deckId }
    }

    private fun cardSearchRows(
        pattern: String,
        deckFilter: (FlashcardEntity) -> Boolean,
    ): List<FlashcardSearchRow> {
        val deckTitles = decks.value.associate { it.id to it.title }
        return cards.value
            .asSequence()
            .filter(deckFilter)
            .mapNotNull { card ->
                val deckTitle = deckTitles[card.deckId] ?: return@mapNotNull null
                val questionMatches = sqlLike(card.question, pattern)
                val answerMatches = sqlLike(card.answer, pattern)
                if (!questionMatches && !answerMatches) return@mapNotNull null
                FlashcardSearchRow(
                    flashcardId = card.id,
                    deckId = card.deckId,
                    deckTitle = deckTitle,
                    question = card.question,
                    answer = card.answer,
                    createdAt = card.createdAt,
                    updatedAt = card.updatedAt,
                    questionMatches = if (questionMatches) 1 else 0,
                    answerMatches = if (answerMatches) 1 else 0,
                )
            }
            .sortedWith(
                compareBy<FlashcardSearchRow> { it.deckTitle.lowercase() }
                    .thenBy { it.deckTitle }
                    .thenBy { it.question.lowercase() }
                    .thenBy { it.question }
                    .thenBy { it.flashcardId },
            )
            .toList()
    }

    private fun <T> observe(transform: () -> T): Flow<T> =
        combine(decks, cards) { _, _ -> Unit }.map {
            observeFailure?.let { throw it }
            transform()
        }

    companion object {
        /**
         * Small SQLite-compatible LIKE matcher supporting `%`, `_`, `\`
         * escapes, and ASCII case-insensitive comparison.
         */
        fun sqlLike(text: String, pattern: String): Boolean {
            var textIndex = 0
            var patternIndex = 0
            var lastWildcard = -1
            var matchAfterWildcard = 0

            while (textIndex < text.length) {
                val patternChar = pattern.getOrNull(patternIndex)
                when {
                    patternChar == '\\' -> {
                        val escaped = pattern.getOrNull(patternIndex + 1)
                        if (escaped != null &&
                            asciiLower(escaped) == asciiLower(text[textIndex])
                        ) {
                            patternIndex += 2
                            textIndex += 1
                        } else if (lastWildcard >= 0) {
                            matchAfterWildcard += 1
                            textIndex = matchAfterWildcard
                            patternIndex = lastWildcard + 1
                        } else {
                            return false
                        }
                    }

                    patternChar == '%' -> {
                        lastWildcard = patternIndex
                        matchAfterWildcard = textIndex
                        patternIndex += 1
                    }

                    patternChar == '_' ||
                        (patternChar != null &&
                            asciiLower(patternChar) == asciiLower(text[textIndex])) -> {
                        patternIndex += 1
                        textIndex += 1
                    }

                    lastWildcard >= 0 -> {
                        matchAfterWildcard += 1
                        textIndex = matchAfterWildcard
                        patternIndex = lastWildcard + 1
                    }

                    else -> return false
                }
            }
            while (patternIndex < pattern.length && pattern[patternIndex] == '%') {
                patternIndex += 1
            }
            return patternIndex == pattern.length
        }

        private fun asciiLower(char: Char): Char =
            if (char in 'A'..'Z') char + ('a' - 'A') else char
    }
}

/**
 * Simple in-memory SearchRepository fake with call recording, optional query
 * dependent results, and injectable failures.
 */
class FakeSearchRepository : SearchRepository {
    val resultsFlow = MutableStateFlow(SearchResults())
    var searchFailure: Throwable? = null
    val searchCalls = mutableListOf<Pair<String, Long?>>()
    var onSearch: ((String, Long?) -> SearchResults)? = null

    override fun search(query: String, deckId: Long?): Flow<SearchResults> {
        searchCalls += query to deckId
        return flow {
            searchFailure?.let { throw it }
            emitAll(
                resultsFlow.map { results ->
                    onSearch?.invoke(query, deckId) ?: results
                },
            )
        }
    }
}
