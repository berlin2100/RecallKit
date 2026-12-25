package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for flashcards.
 *
 * Every card must reference an existing deck; deleting a deck cascades to its
 * cards at the database level. The foreign-key column is indexed as Room
 * requires for efficient lookups and cascade updates.
 */
@Entity(
    tableName = "flashcards",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["deckId"])],
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val deckId: Long,
    val question: String,
    val answer: String,
    val createdAt: Long,
    val updatedAt: Long,
)
