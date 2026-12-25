package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FlashcardDao {

    @Query("SELECT * FROM flashcards WHERE deckId = :deckId ORDER BY createdAt ASC, id ASC")
    fun observeFlashcards(deckId: Long): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards WHERE id = :flashcardId LIMIT 1")
    fun observeFlashcard(flashcardId: Long): Flow<FlashcardEntity?>

    @Query("SELECT * FROM flashcards WHERE id = :flashcardId LIMIT 1")
    suspend fun getFlashcard(flashcardId: Long): FlashcardEntity?

    @Query("SELECT * FROM flashcards ORDER BY deckId ASC, createdAt ASC, id ASC")
    fun observeAllFlashcards(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards WHERE deckId = :deckId ORDER BY createdAt ASC, id ASC")
    suspend fun getFlashcards(deckId: Long): List<FlashcardEntity>

    @Query("SELECT id FROM flashcards WHERE id IN (:flashcardIds)")
    suspend fun getExistingFlashcardIds(flashcardIds: List<Long>): List<Long>

    /**
     * Observes every card in a deck joined with its current due date and
     * whether review history exists. Used for deck-level filtering/sorting.
     */
    @Query(
        """
        SELECT flashcards.id AS flashcardId,
               flashcards.deckId AS deckId,
               flashcards.question AS question,
               flashcards.answer AS answer,
               flashcards.createdAt AS createdAt,
               flashcards.updatedAt AS updatedAt,
               COALESCE(card_review_state.dueAt, flashcards.createdAt) AS dueAt,
               card_review_state.lastReviewedAt AS lastReviewedAt,
               CASE WHEN EXISTS (
                   SELECT 1 FROM review_events
                   WHERE review_events.flashcardId = flashcards.id
               ) THEN 1 ELSE 0 END AS hasReviewHistory
        FROM flashcards
        LEFT JOIN card_review_state ON card_review_state.flashcardId = flashcards.id
        WHERE flashcards.deckId = :deckId
        ORDER BY flashcards.createdAt ASC, flashcards.id ASC
        """,
    )
    fun observeDeckCards(deckId: Long): Flow<List<CardOrganizationRow>>

    @Query("SELECT EXISTS(SELECT 1 FROM decks WHERE id = :deckId)")
    suspend fun deckExists(deckId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(flashcard: FlashcardEntity): Long

    @Update
    suspend fun update(flashcard: FlashcardEntity): Int

    /** Inserts the initial SM-2 schedule for a newly created flashcard. */
    @Query(
        """
        INSERT INTO card_review_state
            (flashcardId, repetitions, intervalDays, easeFactor, dueAt, lastReviewedAt, updatedAt)
        VALUES (:flashcardId, 0, 0, 2.5, :now, NULL, :now)
        """,
    )
    suspend fun insertInitialReviewState(flashcardId: Long, now: Long)

    /**
     * Inserts a flashcard and its initial review state atomically so every new
     * card is immediately part of the review system.
     */
    @Transaction
    suspend fun insertWithInitialReviewState(flashcard: FlashcardEntity, now: Long): Long {
        val id = insert(flashcard)
        insertInitialReviewState(id, now)
        return id
    }

    @Query("DELETE FROM flashcards WHERE id = :flashcardId")
    suspend fun deleteById(flashcardId: Long): Int
}
