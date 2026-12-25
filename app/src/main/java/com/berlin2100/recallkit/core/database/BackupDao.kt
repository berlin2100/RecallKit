package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/**
 * Read/replace helpers used by the offline backup feature. These queries do
 * not alter the Room schema; they expose the same tables with deterministic
 * id ordering so backups are stable and restore can replace data atomically.
 */
@Dao
interface BackupDao {

    @Query("SELECT * FROM decks ORDER BY id ASC")
    suspend fun getAllDecks(): List<DeckEntity>

    @Query("SELECT * FROM flashcards ORDER BY id ASC")
    suspend fun getAllFlashcards(): List<FlashcardEntity>

    @Query("SELECT * FROM card_review_state ORDER BY flashcardId ASC")
    suspend fun getAllReviewStates(): List<CardReviewStateEntity>

    @Query("SELECT * FROM review_events ORDER BY id ASC")
    suspend fun getAllReviewEvents(): List<ReviewEventEntity>

    @Query("SELECT * FROM documents ORDER BY id ASC")
    suspend fun getAllDocuments(): List<DocumentEntity>

    @Query("SELECT * FROM quiz_attempts ORDER BY id ASC")
    suspend fun getAllQuizAttempts(): List<QuizAttemptEntity>

    @Query("SELECT * FROM quiz_attempt_questions ORDER BY id ASC")
    suspend fun getAllQuizQuestions(): List<QuizAttemptQuestionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDecks(decks: List<DeckEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFlashcards(flashcards: List<FlashcardEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReviewStates(states: List<CardReviewStateEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReviewEvents(events: List<ReviewEventEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocuments(documents: List<DocumentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertQuizAttempts(attempts: List<QuizAttemptEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertQuizQuestions(questions: List<QuizAttemptQuestionEntity>)

    @Query("DELETE FROM quiz_attempt_questions")
    suspend fun deleteAllQuizQuestions()

    @Query("DELETE FROM quiz_attempts")
    suspend fun deleteAllQuizAttempts()

    @Query("DELETE FROM review_events")
    suspend fun deleteAllReviewEvents()

    @Query("DELETE FROM card_review_state")
    suspend fun deleteAllReviewStates()

    @Query("DELETE FROM documents")
    suspend fun deleteAllDocuments()

    @Query("DELETE FROM flashcards")
    suspend fun deleteAllFlashcards()

    @Query("DELETE FROM decks")
    suspend fun deleteAllDecks()

    /**
     * Replaces every user table inside one Room transaction. Deletes run in
     * foreign-key-safe order and inserts in parent-first order. Any constraint
     * failure rolls back the whole replacement.
     */
    @Transaction
    suspend fun replaceAll(
        decks: List<DeckEntity>,
        flashcards: List<FlashcardEntity>,
        reviewStates: List<CardReviewStateEntity>,
        reviewEvents: List<ReviewEventEntity>,
        documents: List<DocumentEntity>,
        quizAttempts: List<QuizAttemptEntity>,
        quizQuestions: List<QuizAttemptQuestionEntity>,
    ) {
        deleteAllQuizQuestions()
        deleteAllQuizAttempts()
        deleteAllReviewEvents()
        deleteAllReviewStates()
        deleteAllDocuments()
        deleteAllFlashcards()
        deleteAllDecks()

        insertDecks(decks)
        insertFlashcards(flashcards)
        insertReviewStates(reviewStates)
        insertReviewEvents(reviewEvents)
        insertDocuments(documents)
        insertQuizAttempts(quizAttempts)
        insertQuizQuestions(quizQuestions)
    }
}
