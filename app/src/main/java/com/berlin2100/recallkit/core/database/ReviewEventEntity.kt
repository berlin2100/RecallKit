package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for append-only review history events.
 *
 * Every event references an existing flashcard and is deleted automatically
 * when that flashcard is deleted. `flashcardId` supports per-card history and
 * `reviewedAt` supports recent-history ordering.
 */
@Entity(
    tableName = "review_events",
    foreignKeys = [
        ForeignKey(
            entity = FlashcardEntity::class,
            parentColumns = ["id"],
            childColumns = ["flashcardId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["flashcardId"]),
        Index(value = ["reviewedAt"]),
    ],
)
data class ReviewEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val flashcardId: Long,
    val quality: Int,
    val previousIntervalDays: Int,
    val newIntervalDays: Int,
    val previousEaseFactor: Double,
    val newEaseFactor: Double,
    val reviewedAt: Long,
    val nextDueAt: Long,
)
