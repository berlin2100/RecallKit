package com.berlin2100.recallkit.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.usecase.GetQuizAttemptDetailUseCase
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

data class QuizAttemptDetailUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val notFound: Boolean = false,
    val detail: QuizAttemptDetail? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class QuizAttemptDetailViewModel(
    attemptId: Long,
    private val getQuizAttemptDetailUseCase: GetQuizAttemptDetailUseCase,
) : ViewModel() {

    private sealed interface DetailLoad {
        data object Loading : DetailLoad
        data class Success(val detail: QuizAttemptDetail?) : DetailLoad
        data object Error : DetailLoad
    }

    private val retryTrigger = MutableStateFlow(0)

    private val detailLoad: Flow<DetailLoad> = retryTrigger.flatMapLatest {
        getQuizAttemptDetailUseCase(attemptId)
            .map<QuizAttemptDetail?, DetailLoad> { DetailLoad.Success(it) }
            .onStart { emit(DetailLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DetailLoad.Error)
            }
    }

    val uiState: StateFlow<QuizAttemptDetailUiState> = detailLoad
        .map { load ->
            when (load) {
                DetailLoad.Loading -> QuizAttemptDetailUiState(isLoading = true)
                DetailLoad.Error -> QuizAttemptDetailUiState(isLoading = false, loadFailed = true)
                is DetailLoad.Success -> if (load.detail == null) {
                    QuizAttemptDetailUiState(isLoading = false, notFound = true)
                } else {
                    QuizAttemptDetailUiState(isLoading = false, detail = load.detail)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QuizAttemptDetailUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }
}
