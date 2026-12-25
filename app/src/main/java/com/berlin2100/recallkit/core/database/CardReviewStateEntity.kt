package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for one flashcard's current SM-2 scheduling state.
 *
 * The flashcard id is both the primary key and a foreign key to `flashcards`;
 * deleting a flashcard (directly or via deck cascade) removes its scheduling
 * state atomically. `dueAt` is indexed because the review queue queries cards
 * due at or before the current time ordered by `dueAt`.
 */
@Entity(
    tableName = "card_review_state",
    foreignKeys = [
        ForeignKey(
            entity = FlashcardEntity::class,
            parentColumns = ["id"],
            childColumns = ["flashcardId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["dueAt"])],
)
data class CardReviewStateEntity(
    @PrimaryKey
    val flashcardId: Long,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Double,
    val dueAt: Long,
    val lastReviewedAt: Long?,
    val updatedAt: Long,
)
