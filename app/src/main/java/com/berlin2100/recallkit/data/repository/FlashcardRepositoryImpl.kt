package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.FlashcardDao
import com.berlin2100.recallkit.core.database.FlashcardEntity
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.repository.FlashcardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FlashcardRepositoryImpl(
    private val flashcardDao: FlashcardDao,
    private val timeProvider: () -> Long = System::currentTimeMillis,
) : FlashcardRepository {

    override fun observeFlashcards(deckId: Long): Flow<List<Flashcard>> =
        flashcardDao.observeFlashcards(deckId)
            .map { entities -> entities.map { it.toDomain() } }
            .mapDatabaseErrors("observe flashcards")

    override fun observeDeckCards(deckId: Long): Flow<List<DeckCardItem>> =
        flashcardDao.observeDeckCards(deckId)
            .map { rows -> rows.map { it.toDomain() } }
            .mapDatabaseErrors("observe deck cards")

    override fun observeFlashcard(flashcardId: Long): Flow<Flashcard?> =
        flashcardDao.observeFlashcard(flashcardId)
            .map { entity -> entity?.toDomain() }
            .mapDatabaseErrors("observe flashcard")

    override suspend fun createFlashcard(deckId: Long, question: String, answer: String): Long =
        dbCall("create flashcard") {
            if (!flashcardDao.deckExists(deckId)) {
                throw NotFoundException("Deck $deckId was not found")
            }
            val now = timeProvider()
            flashcardDao.insertWithInitialReviewState(
                flashcard = FlashcardEntity(
                    deckId = deckId,
                    question = question,
                    answer = answer,
                    createdAt = now,
                    updatedAt = now,
                ),
                now = now,
            )
        }

    override suspend fun updateFlashcard(flashcardId: Long, question: String, answer: String) {
        dbCall("update flashcard") {
            val existing = flashcardDao.getFlashcard(flashcardId)
                ?: throw NotFoundException("Flashcard $flashcardId was not found")
            val updatedRows = flashcardDao.update(
                existing.copy(
                    question = question,
                    answer = answer,
                    updatedAt = timeProvider(),
                ),
            )
            if (updatedRows == 0) {
                throw NotFoundException("Flashcard $flashcardId was not found")
            }
        }
    }

    override suspend fun deleteFlashcard(flashcardId: Long) {
        dbCall("delete flashcard") {
            flashcardDao.deleteById(flashcardId)
            Unit
        }
    }
}
