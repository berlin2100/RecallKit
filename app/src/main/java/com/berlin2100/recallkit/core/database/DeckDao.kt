package com.berlin2100.recallkit.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {

    @Query("SELECT * FROM decks ORDER BY updatedAt DESC, id ASC")
    fun observeDecks(): Flow<List<DeckEntity>>

    @Query(
        """
        SELECT decks.id AS id,
               decks.title AS title,
               decks.description AS description,
               decks.createdAt AS createdAt,
               decks.updatedAt AS updatedAt,
               COUNT(flashcards.id) AS cardCount
        FROM decks
        LEFT JOIN flashcards ON flashcards.deckId = decks.id
        GROUP BY decks.id
        ORDER BY decks.updatedAt DESC, decks.id ASC
        """,
    )
    fun observeDecksWithCardCount(): Flow<List<DeckWithCardCount>>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    fun observeDeck(deckId: Long): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    suspend fun getDeck(deckId: Long): DeckEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(deck: DeckEntity): Long

    @Update
    suspend fun update(deck: DeckEntity): Int

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun deleteById(deckId: Long): Int
}
