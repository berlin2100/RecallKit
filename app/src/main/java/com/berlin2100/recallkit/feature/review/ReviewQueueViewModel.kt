package com.berlin2100.recallkit.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewSummary
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetReviewSummaryUseCase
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

data class ReviewQueueUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val items: List<ReviewQueueItem> = emptyList(),
    val dueCount: Int = 0,
    val upcomingCount: Int = 0,
) {
    val isEmpty: Boolean
        get() = !isLoading && !loadFailed && items.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewQueueViewModel(
    private val getDueFlashcardsUseCase: GetDueFlashcardsUseCase,
    private val getReviewSummaryUseCase: GetReviewSummaryUseCase,
) : ViewModel() {

    private data class QueueContent(
        val items: List<ReviewQueueItem>,
        val summary: ReviewSummary,
    )

    private sealed interface QueueLoad {
        data object Loading : QueueLoad
        data class Success(val content: QueueContent) : QueueLoad
        data object Error : QueueLoad
    }

    private val retryTrigger = MutableStateFlow(0)

    private val queueLoad: Flow<QueueLoad> = retryTrigger.flatMapLatest {
        combine(
            getDueFlashcardsUseCase(),
            getReviewSummaryUseCase(),
        ) { items, summary -> QueueContent(items, summary) }
            .map<QueueContent, QueueLoad> { QueueLoad.Success(it) }
            .onStart { emit(QueueLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(QueueLoad.Error)
            }
    }

    val uiState: StateFlow<ReviewQueueUiState> = queueLoad
        .map { load ->
            when (load) {
                QueueLoad.Loading -> ReviewQueueUiState(isLoading = true)
                QueueLoad.Error -> ReviewQueueUiState(isLoading = false, loadFailed = true)
                is QueueLoad.Success -> ReviewQueueUiState(
                    isLoading = false,
                    items = load.content.items,
                    dueCount = load.content.summary.dueCount,
                    upcomingCount = load.content.summary.upcomingCount,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReviewQueueUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }
}
