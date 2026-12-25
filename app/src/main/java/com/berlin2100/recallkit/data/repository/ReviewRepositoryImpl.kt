package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.core.database.ReviewDao
import com.berlin2100.recallkit.data.mapper.toDomain
import com.berlin2100.recallkit.data.mapper.toEntity
import com.berlin2100.recallkit.data.mapper.toEventEntity
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewResult
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.repository.ReviewRepository
import com.berlin2100.recallkit.domain.sm2.Sm2Scheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class ReviewRepositoryImpl(
    private val reviewDao: ReviewDao,
    private val scheduler: Sm2Scheduler = Sm2Scheduler(),
    private val transactionRunner: TransactionRunner,
    private val timeProvider: () -> Long = System::currentTimeMillis,
) : ReviewRepository {

    override fun observeDueQueue(): Flow<List<ReviewQueueItem>> =
        flow {
            val now = timeProvider()
            emitAll(
                reviewDao.observeDueQueue(now)
                    .map { rows -> rows.map { it.toDomain() } },
            )
        }.mapDatabaseErrors("observe due review queue")

    override fun observeSummary(): Flow<ReviewSummary> =
        flow {
            val now = timeProvider()
            emitAll(
                reviewDao.observeSummary(now)
                    .map { counts -> counts.toDomain() },
            )
        }.mapDatabaseErrors("observe review summary")

    override fun observeHistory(limit: Int): Flow<List<ReviewHistoryItem>> {
        if (limit <= 0) {
            throw ValidationException(ValidationError.INVALID_HISTORY_LIMIT)
        }
        return flow {
            emitAll(
                reviewDao.observeHistory(limit)
                    .map { rows -> rows.map { it.toDomain() } },
            )
        }.mapDatabaseErrors("observe review history")
    }

    override suspend fun submitReview(
        flashcardId: Long,
        rating: ReviewRating,
    ): ReviewResult = dbCall("submit review") {
        transactionRunner.run {
            val current = reviewDao.getSchedule(flashcardId)
                ?: throw NotFoundException("Flashcard $flashcardId was not found")
            val reviewedAt = timeProvider()
            val result = scheduler.schedule(
                current = current.toDomain(),
                quality = rating.quality,
                reviewedAt = reviewedAt,
            )
            val updatedRows = reviewDao.updateState(result.schedule.toEntity())
            if (updatedRows == 0) {
                throw NotFoundException("Flashcard $flashcardId was not found")
            }
            reviewDao.insertEvent(result.toEventEntity())
            result
        }
    }
}
