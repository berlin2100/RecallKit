package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.repository.QuizRepository
import kotlinx.coroutines.flow.Flow

/** Observes completed quiz attempts newest-first, capped at [limit]. */
class GetQuizHistoryUseCase(
    private val repository: QuizRepository,
) {
    operator fun invoke(
        limit: Int = QuizRepository.DEFAULT_HISTORY_LIMIT,
    ): Flow<List<QuizAttempt>> {
        if (limit <= 0) {
            throw ValidationException(ValidationError.INVALID_HISTORY_LIMIT)
        }
        return repository.observeHistory(limit)
    }
}
