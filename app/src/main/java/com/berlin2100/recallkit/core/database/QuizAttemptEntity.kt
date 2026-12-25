package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for completed quiz attempts.
 *
 * A completed attempt snapshots [deckTitle] and all score fields so history
 * stays readable even if the deck is later deleted. Deleting a deck clears
 * [deckId] (`ON DELETE SET NULL`) instead of deleting the attempt. History is
 * ordered by [completedAt], which is indexed.
 */
@Entity(
    tableName = "quiz_attempts",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["deckId"]),
        Index(value = ["completedAt"]),
    ],
)
data class QuizAttemptEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val deckId: Long?,
    val deckTitle: String,
    val startedAt: Long,
    val completedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val percentage: Double,
)
