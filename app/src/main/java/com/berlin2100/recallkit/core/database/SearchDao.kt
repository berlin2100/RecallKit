package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Read-only offline search queries over deck titles and flashcard
 * questions/answers.
 *
 * Queries use SQLite `LIKE ... ESCAPE '\'` with a pattern produced by
 * [com.berlin2100.recallkit.data.repository.SearchRepositoryImpl]. SQLite's
 * `LIKE` performs ASCII case-insensitive substring matching, which covers
 * English case-insensitivity while Persian text (which has no letter case)
 * matches literally. No schema change or extra index is required: a leading
 * wildcard substring search cannot use a B-tree index.
 */
@Dao
interface SearchDao {

    @Query(
        """
        SELECT decks.id AS id,
               decks.title AS title,
               decks.description AS description,
               decks.createdAt AS createdAt,
               decks.updatedAt AS updatedAt,
               COUNT(flashcards.id) AS cardCount
        FROM decks
        LEFT JOIN flashcards ON flashcards.deckId = decks.id
        WHERE decks.title LIKE :pattern ESCAPE '\'
        GROUP BY decks.id
        ORDER BY decks.title COLLATE NOCASE ASC, decks.id ASC
        """,
    )
    fun searchDecks(pattern: String): Flow<List<DeckWithCardCount>>

    @Query(
        """
        SELECT flashcards.id AS flashcardId,
               flashcards.deckId AS deckId,
               decks.title AS deckTitle,
               flashcards.question AS question,
               flashcards.answer AS answer,
               flashcards.createdAt AS createdAt,
               flashcards.updatedAt AS updatedAt,
               CASE WHEN flashcards.question LIKE :pattern ESCAPE '\' THEN 1 ELSE 0 END
                   AS questionMatches,
               CASE WHEN flashcards.answer LIKE :pattern ESCAPE '\' THEN 1 ELSE 0 END
                   AS answerMatches
        FROM flashcards
        INNER JOIN decks ON decks.id = flashcards.deckId
        WHERE flashcards.question LIKE :pattern ESCAPE '\'
           OR flashcards.answer LIKE :pattern ESCAPE '\'
        ORDER BY decks.title COLLATE NOCASE ASC,
                 flashcards.question COLLATE NOCASE ASC,
                 flashcards.id ASC
        """,
    )
    fun searchFlashcards(pattern: String): Flow<List<FlashcardSearchRow>>

    @Query(
        """
        SELECT flashcards.id AS flashcardId,
               flashcards.deckId AS deckId,
               decks.title AS deckTitle,
               flashcards.question AS question,
               flashcards.answer AS answer,
               flashcards.createdAt AS createdAt,
               flashcards.updatedAt AS updatedAt,
               CASE WHEN flashcards.question LIKE :pattern ESCAPE '\' THEN 1 ELSE 0 END
                   AS questionMatches,
               CASE WHEN flashcards.answer LIKE :pattern ESCAPE '\' THEN 1 ELSE 0 END
                   AS answerMatches
        FROM flashcards
        INNER JOIN decks ON decks.id = flashcards.deckId
        WHERE flashcards.deckId = :deckId
          AND (
              flashcards.question LIKE :pattern ESCAPE '\'
              OR flashcards.answer LIKE :pattern ESCAPE '\'
          )
        ORDER BY flashcards.question COLLATE NOCASE ASC, flashcards.id ASC
        """,
    )
    fun searchFlashcardsInDeck(
        deckId: Long,
        pattern: String,
    ): Flow<List<FlashcardSearchRow>>
}
