package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StatisticsDao {

    /**
     * Counts persisted learning data in one observable query. Room tracks
     * every referenced table so the flow updates after decks, cards, reviews,
     * or quiz attempts change.
     */
    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM decks) AS totalDecks,
            (SELECT COUNT(*) FROM flashcards) AS totalFlashcards,
            (SELECT COUNT(*) FROM review_events) AS totalReviewEvents,
            (SELECT COUNT(*) FROM quiz_attempts) AS totalQuizAttempts,
            COALESCE((SELECT SUM(correctCount) FROM quiz_attempts), 0) AS totalQuizCorrect,
            COALESCE((SELECT SUM(incorrectCount) FROM quiz_attempts), 0) AS totalQuizIncorrect
        """,
    )
    fun observeCounts(): Flow<StatisticsCountsRow>
}
