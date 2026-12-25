package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.model.QuizSubmission
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for quiz generation, completed attempts, and history.
 * Questions are generated only from existing flashcards/decks; PDFs are never
 * used as a quiz source.
 */
interface QuizRepository {

    /** Observes decks with quiz eligibility metadata, preserving deck order. */
    fun observeQuizDecks(): Flow<List<QuizDeckOption>>

    /**
     * Generates a randomized quiz for [deckId]. Throws
     * [com.berlin2100.recallkit.domain.exception.NotFoundException] when the
     * deck is missing and validation errors for invalid counts or insufficient
     * eligible content.
     */
    suspend fun generateQuiz(deckId: Long, questionCount: Int): GeneratedQuiz

    /**
     * Grades and persists a completed attempt with all question snapshots in
     * one transaction. Returns the stored attempt with its generated ID.
     */
    suspend fun saveCompletedAttempt(submission: QuizSubmission): QuizAttempt

    /** Observes completed attempts, newest first, capped at [limit]. */
    fun observeHistory(limit: Int = DEFAULT_HISTORY_LIMIT): Flow<List<QuizAttempt>>

    /** Observes one completed attempt and its ordered questions, or `null`. */
    fun observeAttemptDetail(attemptId: Long): Flow<QuizAttemptDetail?>

    companion object {
        const val DEFAULT_HISTORY_LIMIT = 200
    }
}
