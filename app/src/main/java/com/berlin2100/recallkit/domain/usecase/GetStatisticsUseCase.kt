package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.repository.StatisticsRepository
import kotlinx.coroutines.flow.Flow

/** Observes learning totals and recent activity calculated from storage. */
class GetStatisticsUseCase(
    private val repository: StatisticsRepository,
) {
    operator fun invoke(): Flow<LearningStatistics> = repository.observeStatistics()
}
