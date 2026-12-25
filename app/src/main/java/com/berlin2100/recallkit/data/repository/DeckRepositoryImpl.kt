package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.DeckDao
import com.berlin2100.recallkit.core.database.DeckEntity
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.repository.DeckRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DeckRepositoryImpl(
    private val deckDao: DeckDao,
    private val timeProvider: () -> Long = System::currentTimeMillis,
) : DeckRepository {

    override fun observeDecks(): Flow<List<DeckSummary>> =
        deckDao.observeDecksWithCardCount()
            .map { rows -> rows.map { it.toDomain() } }
            .mapDatabaseErrors("observe decks")

    override fun observeDeck(deckId: Long): Flow<Deck?> =
        deckDao.observeDeck(deckId)
            .map { entity -> entity?.toDomain() }
            .mapDatabaseErrors("observe deck")

    override suspend fun createDeck(title: String, description: String): Long =
        dbCall("create deck") {
            val now = timeProvider()
            deckDao.insert(
                DeckEntity(
                    title = title,
                    description = description,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }

    override suspend fun updateDeck(deckId: Long, title: String, description: String) {
        dbCall("update deck") {
            val existing = deckDao.getDeck(deckId)
                ?: throw NotFoundException("Deck $deckId was not found")
            val updatedRows = deckDao.update(
                existing.copy(
                    title = title,
                    description = description,
                    updatedAt = timeProvider(),
                ),
            )
            if (updatedRows == 0) {
                throw NotFoundException("Deck $deckId was not found")
            }
        }
    }

    override suspend fun deleteDeck(deckId: Long) {
        dbCall("delete deck") {
            deckDao.deleteById(deckId)
            Unit
        }
    }
}
