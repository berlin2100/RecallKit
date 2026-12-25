package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for the per-question snapshot of a completed quiz attempt.
 *
 * Questions belong to an attempt and cascade-delete with it. The optional
 * flashcard reference is cleared (`ON DELETE SET NULL`) if the source card is
 * deleted; question text, options, answers, and outcome remain as a snapshot.
 * `(attemptId, orderIndex)` is unique so an attempt cannot store two records
 * for the same position.
 */
@Entity(
    tableName = "quiz_attempt_questions",
    foreignKeys = [
        ForeignKey(
            entity = QuizAttemptEntity::class,
            parentColumns = ["id"],
            childColumns = ["attemptId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FlashcardEntity::class,
            parentColumns = ["id"],
            childColumns = ["flashcardId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["attemptId"]),
        Index(value = ["flashcardId"]),
        Index(value = ["attemptId", "orderIndex"], unique = true),
    ],
)
data class QuizAttemptQuestionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val attemptId: Long,
    val flashcardId: Long?,
    val orderIndex: Int,
    val questionText: String,
    val option1: String,
    val option2: String,
    val option3: String,
    val option4: String,
    val correctOptionIndex: Int,
    val selectedOptionIndex: Int,
    val correctAnswer: String,
    val selectedAnswer: String,
    val isCorrect: Boolean,
)
