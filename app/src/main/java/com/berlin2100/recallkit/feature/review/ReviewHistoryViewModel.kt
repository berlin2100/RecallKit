package com.berlin2100.recallkit.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.ReviewHistoryItem
import com.berlin2100.recallkit.domain.usecase.GetReviewHistoryUseCase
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

data class ReviewHistoryUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val items: List<ReviewHistoryItem> = emptyList(),
) {
    val isEmpty: Boolean
        get() = !isLoading && !loadFailed && items.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewHistoryViewModel(
    private val getReviewHistoryUseCase: GetReviewHistoryUseCase,
) : ViewModel() {

    private sealed interface HistoryLoad {
        data object Loading : HistoryLoad
        data class Success(val items: List<ReviewHistoryItem>) : HistoryLoad
        data object Error : HistoryLoad
    }

    private val retryTrigger = MutableStateFlow(0)

    private val historyLoad: Flow<HistoryLoad> = retryTrigger.flatMapLatest {
        getReviewHistoryUseCase()
            .map<List<ReviewHistoryItem>, HistoryLoad> { HistoryLoad.Success(it) }
            .onStart { emit(HistoryLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(HistoryLoad.Error)
            }
    }

    val uiState: StateFlow<ReviewHistoryUiState> = historyLoad
        .map { load ->
            when (load) {
                HistoryLoad.Loading -> ReviewHistoryUiState(isLoading = true)
                HistoryLoad.Error -> ReviewHistoryUiState(isLoading = false, loadFailed = true)
                is HistoryLoad.Success -> ReviewHistoryUiState(
                    isLoading = false,
                    items = load.items,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReviewHistoryUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }
}
