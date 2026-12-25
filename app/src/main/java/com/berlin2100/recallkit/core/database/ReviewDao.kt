package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReviewDao {

    @Query(
        """
        SELECT flashcards.id AS flashcardId,
               flashcards.deckId AS deckId,
               flashcards.question AS question,
               flashcards.answer AS answer,
               flashcards.createdAt AS cardCreatedAt,
               flashcards.updatedAt AS cardUpdatedAt,
               decks.title AS deckTitle,
               card_review_state.repetitions AS repetitions,
               card_review_state.intervalDays AS intervalDays,
               card_review_state.easeFactor AS easeFactor,
               card_review_state.dueAt AS dueAt,
               card_review_state.lastReviewedAt AS lastReviewedAt,
               card_review_state.updatedAt AS scheduleUpdatedAt
        FROM card_review_state
        INNER JOIN flashcards ON flashcards.id = card_review_state.flashcardId
        INNER JOIN decks ON decks.id = flashcards.deckId
        WHERE card_review_state.dueAt <= :now
        ORDER BY card_review_state.dueAt ASC, flashcards.id ASC
        """,
    )
    fun observeDueQueue(now: Long): Flow<List<ReviewQueueRow>>

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN card_review_state.dueAt <= :now THEN 1 ELSE 0 END), 0) AS dueCount,
               COALESCE(SUM(CASE WHEN card_review_state.dueAt > :now THEN 1 ELSE 0 END), 0) AS upcomingCount
        FROM card_review_state
        INNER JOIN flashcards ON flashcards.id = card_review_state.flashcardId
        INNER JOIN decks ON decks.id = flashcards.deckId
        """,
    )
    fun observeSummary(now: Long): Flow<ReviewCounts>

    @Query(
        """
        SELECT review_events.id AS eventId,
               review_events.flashcardId AS flashcardId,
               review_events.quality AS quality,
               review_events.previousIntervalDays AS previousIntervalDays,
               review_events.newIntervalDays AS newIntervalDays,
               review_events.previousEaseFactor AS previousEaseFactor,
               review_events.newEaseFactor AS newEaseFactor,
               review_events.reviewedAt AS reviewedAt,
               review_events.nextDueAt AS nextDueAt,
               flashcards.question AS question,
               decks.title AS deckTitle
        FROM review_events
        INNER JOIN flashcards ON flashcards.id = review_events.flashcardId
        INNER JOIN decks ON decks.id = flashcards.deckId
        ORDER BY review_events.reviewedAt DESC, review_events.id DESC
        LIMIT :limit
        """,
    )
    fun observeHistory(limit: Int): Flow<List<ReviewHistoryRow>>

    @Query("SELECT * FROM card_review_state WHERE flashcardId = :flashcardId LIMIT 1")
    suspend fun getSchedule(flashcardId: Long): CardReviewStateEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertState(state: CardReviewStateEntity)

    @Update
    suspend fun updateState(state: CardReviewStateEntity): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: ReviewEventEntity): Long
}
