package com.berlin2100.recallkit.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table for flashcard decks.
 *
 * `id = 0` means "not yet assigned"; Room generates a stable positive key on
 * insert. `updatedAt` is indexed because deck lists are ordered by it.
 */
@Entity(
    tableName = "decks",
    indices = [Index(value = ["updatedAt"])],
)
data class DeckEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val description: String,
    val createdAt: Long,
    val updatedAt: Long,
)
