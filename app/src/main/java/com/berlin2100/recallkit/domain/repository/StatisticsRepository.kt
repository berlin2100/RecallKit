package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.LearningStatistics
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for aggregated learning statistics computed from
 * stored decks, flashcards, review events, and quiz attempts.
 */
interface StatisticsRepository {

    /** Observes all learning totals and recent persisted activity. */
    fun observeStatistics(): Flow<LearningStatistics>

    companion object {
        const val DEFAULT_RECENT_ACTIVITY_LIMIT = 10
    }
}
