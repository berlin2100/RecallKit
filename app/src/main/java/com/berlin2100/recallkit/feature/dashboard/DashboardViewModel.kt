package com.berlin2100.recallkit.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
import com.berlin2100.recallkit.domain.usecase.GetStatisticsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class DashboardUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val decks: List<DeckSummary> = emptyList(),
    val dueReviewCount: Int = 0,
    val upcomingReviewCount: Int = 0,
    val statistics: LearningStatistics = LearningStatistics(),
) {
    val deckCount: Int
        get() = decks.size

    val cardCount: Int
        get() = decks.sumOf { it.cardCount }

    val recentDecks: List<DeckSummary>
        get() = decks.take(3)

    val hasDueReviews: Boolean
        get() = dueReviewCount > 0

    /** Cards that are not currently waiting in the due review queue. */
    val upToDateCount: Int
        get() = (cardCount - dueReviewCount).coerceIn(0, cardCount)

    /** Fraction of cards that are up to date, in the range 0f..1f. */
    val learningProgress: Float
        get() = if (cardCount == 0) 0f else upToDateCount.toFloat() / cardCount.toFloat()
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val getDecksUseCase: GetDecksUseCase,
    private val getReviewSummaryUseCase: GetReviewSummaryUseCase,
    private val getStatisticsUseCase: GetStatisticsUseCase,
) : ViewModel() {

    private data class DashboardContent(
        val decks: List<DeckSummary>,
        val summary: ReviewSummary,
        val statistics: LearningStatistics,
    )

    private sealed interface DashboardLoad {
        data object Loading : DashboardLoad
        data class Success(val content: DashboardContent) : DashboardLoad
        data object Error : DashboardLoad
    }

    private val retryTrigger = MutableStateFlow(0)

    private val dashboardLoad: Flow<DashboardLoad> = retryTrigger.flatMapLatest {
        combine(
            getDecksUseCase(),
            getReviewSummaryUseCase(),
            getStatisticsUseCase(),
        ) { decks, summary, statistics ->
            DashboardContent(decks, summary, statistics)
        }
            .map<DashboardContent, DashboardLoad> { DashboardLoad.Success(it) }
            .onStart { emit(DashboardLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DashboardLoad.Error)
            }
    }

    val uiState: StateFlow<DashboardUiState> = dashboardLoad
        .map { load ->
            when (load) {
                DashboardLoad.Loading -> DashboardUiState(isLoading = true)
                DashboardLoad.Error -> DashboardUiState(isLoading = false, loadFailed = true)
                is DashboardLoad.Success -> DashboardUiState(
                    isLoading = false,
                    decks = load.content.decks,
                    dueReviewCount = load.content.summary.dueCount,
                    upcomingReviewCount = load.content.summary.upcomingCount,
                    statistics = load.content.statistics,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }
}
