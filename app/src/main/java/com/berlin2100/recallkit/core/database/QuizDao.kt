package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(attempt: QuizAttemptEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertQuestions(questions: List<QuizAttemptQuestionEntity>)

    @Query("SELECT * FROM quiz_attempts ORDER BY completedAt DESC, id DESC LIMIT :limit")
    fun observeAttempts(limit: Int): Flow<List<QuizAttemptEntity>>

    @Query("SELECT * FROM quiz_attempts WHERE id = :attemptId LIMIT 1")
    fun observeAttempt(attemptId: Long): Flow<QuizAttemptEntity?>

    @Query(
        """
        SELECT * FROM quiz_attempt_questions
        WHERE attemptId = :attemptId
        ORDER BY orderIndex ASC, id ASC
        """,
    )
    fun observeQuestions(attemptId: Long): Flow<List<QuizAttemptQuestionEntity>>
}
