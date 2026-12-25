package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.repository.QuizRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Observes one completed attempt and its answers; invalid ids yield `null`. */
class GetQuizAttemptDetailUseCase(
    private val repository: QuizRepository,
) {
    operator fun invoke(attemptId: Long): Flow<QuizAttemptDetail?> =
        if (attemptId <= 0L) flowOf(null) else repository.observeAttemptDetail(attemptId)
}
