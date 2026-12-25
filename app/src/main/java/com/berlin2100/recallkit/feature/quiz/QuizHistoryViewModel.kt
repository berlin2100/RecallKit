package com.berlin2100.recallkit.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.usecase.GetQuizHistoryUseCase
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

data class QuizHistoryUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val attempts: List<QuizAttempt> = emptyList(),
) {
    val isEmpty: Boolean
        get() = !isLoading && !loadFailed && attempts.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class QuizHistoryViewModel(
    private val getQuizHistoryUseCase: GetQuizHistoryUseCase,
) : ViewModel() {

    private sealed interface HistoryLoad {
        data object Loading : HistoryLoad
        data class Success(val attempts: List<QuizAttempt>) : HistoryLoad
        data object Error : HistoryLoad
    }

    private val retryTrigger = MutableStateFlow(0)

    private val historyLoad: Flow<HistoryLoad> = retryTrigger.flatMapLatest {
        getQuizHistoryUseCase()
            .map<List<QuizAttempt>, HistoryLoad> { HistoryLoad.Success(it) }
            .onStart { emit(HistoryLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(HistoryLoad.Error)
            }
    }

    val uiState: StateFlow<QuizHistoryUiState> = historyLoad
        .map { load ->
            when (load) {
                HistoryLoad.Loading -> QuizHistoryUiState(isLoading = true)
                HistoryLoad.Error -> QuizHistoryUiState(isLoading = false, loadFailed = true)
                is HistoryLoad.Success -> QuizHistoryUiState(
                    isLoading = false,
                    attempts = load.attempts,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QuizHistoryUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }
}
