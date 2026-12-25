package com.berlin2100.recallkit.feature.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.usecase.GetStatisticsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class StatisticsUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val statistics: LearningStatistics = LearningStatistics(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModel(
    private val getStatisticsUseCase: GetStatisticsUseCase,
) : ViewModel() {

    private sealed interface StatisticsLoad {
        data object Loading : StatisticsLoad
        data class Success(val statistics: LearningStatistics) : StatisticsLoad
        data object Error : StatisticsLoad
    }

    private val retryTrigger = MutableStateFlow(0)

    private val statisticsLoad: Flow<StatisticsLoad> = retryTrigger.flatMapLatest {
        getStatisticsUseCase()
            .map<LearningStatistics, StatisticsLoad> { StatisticsLoad.Success(it) }
            .onStart { emit(StatisticsLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(StatisticsLoad.Error)
            }
    }

    val uiState: StateFlow<StatisticsUiState> = statisticsLoad
        .map { load ->
            when (load) {
                StatisticsLoad.Loading -> StatisticsUiState(isLoading = true)
                StatisticsLoad.Error -> StatisticsUiState(isLoading = false, loadFailed = true)
                is StatisticsLoad.Success -> StatisticsUiState(
                    isLoading = false,
                    statistics = load.statistics,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StatisticsUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }
}
