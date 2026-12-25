package com.berlin2100.recallkit.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.SubmitReviewUseCase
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
import kotlinx.coroutines.launch

data class ReviewSessionUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val currentItem: ReviewQueueItem? = null,
    val remainingCount: Int = 0,
    val completedCount: Int = 0,
    val isAnswerRevealed: Boolean = false,
    val isSubmitting: Boolean = false,
    val submitFailed: Boolean = false,
) {
    val totalCount: Int
        get() = completedCount + remainingCount

    /** 1-based position of the current card in the session, or 0 when complete. */
    val position: Int
        get() = if (currentItem != null) completedCount + 1 else 0

    val isComplete: Boolean
        get() = !isLoading && !loadFailed && currentItem == null

    val hasDueCards: Boolean
        get() = currentItem != null
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewSessionViewModel(
    private val getDueFlashcardsUseCase: GetDueFlashcardsUseCase,
    private val submitReviewUseCase: SubmitReviewUseCase,
) : ViewModel() {

    private sealed interface QueueLoad {
        data object Loading : QueueLoad
        data class Success(val items: List<ReviewQueueItem>) : QueueLoad
        data object Error : QueueLoad
    }

    private data class SessionProgress(
        val revealedCardId: Long? = null,
        val isSubmitting: Boolean = false,
        val submitFailed: Boolean = false,
        val completedCount: Int = 0,
        val hiddenCardIds: Set<Long> = emptySet(),
    )

    private val progress = MutableStateFlow(SessionProgress())
    private val retryTrigger = MutableStateFlow(0)

    private val queueLoad: Flow<QueueLoad> = retryTrigger.flatMapLatest {
        getDueFlashcardsUseCase()
            .map<List<ReviewQueueItem>, QueueLoad> { QueueLoad.Success(it) }
            .onStart { emit(QueueLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(QueueLoad.Error)
            }
    }

    val uiState: StateFlow<ReviewSessionUiState> =
        combine(queueLoad, progress) { load, progressState ->
            when (load) {
                QueueLoad.Loading -> ReviewSessionUiState(
                    isLoading = true,
                    completedCount = progressState.completedCount,
                )

                QueueLoad.Error -> ReviewSessionUiState(
                    isLoading = false,
                    loadFailed = true,
                    completedCount = progressState.completedCount,
                )

                is QueueLoad.Success -> {
                    val visibleItems = load.items.filterNot {
                        it.flashcard.id in progressState.hiddenCardIds
                    }
                    val current = visibleItems.firstOrNull()
                    ReviewSessionUiState(
                        isLoading = false,
                        loadFailed = false,
                        currentItem = current,
                        remainingCount = visibleItems.size,
                        completedCount = progressState.completedCount,
                        isAnswerRevealed = current != null &&
                            progressState.revealedCardId == current.flashcard.id,
                        isSubmitting = progressState.isSubmitting,
                        submitFailed = progressState.submitFailed,
                    )
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReviewSessionUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onRevealAnswer() {
        val item = uiState.value.currentItem ?: return
        progress.update { it.copy(revealedCardId = item.flashcard.id) }
    }

    fun onRatingSelected(rating: ReviewRating) {
        val item = uiState.value.currentItem ?: return
        val snapshot = progress.value
        val cardId = item.flashcard.id
        if (snapshot.isSubmitting ||
            cardId in snapshot.hiddenCardIds ||
            snapshot.revealedCardId != cardId
        ) {
            return
        }
        // Mark the submission synchronously so rapid taps cannot submit twice.
        progress.update { it.copy(isSubmitting = true, submitFailed = false) }
        viewModelScope.launch {
            try {
                submitReviewUseCase(cardId, rating)
                progress.update { current ->
                    current.copy(
                        isSubmitting = false,
                        submitFailed = false,
                        completedCount = current.completedCount + 1,
                        hiddenCardIds = current.hiddenCardIds + cardId,
                        revealedCardId = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: NotFoundException) {
                // The card disappeared while reviewing; skip it gracefully.
                progress.update { current ->
                    current.copy(
                        isSubmitting = false,
                        submitFailed = false,
                        hiddenCardIds = current.hiddenCardIds + cardId,
                        revealedCardId = null,
                    )
                }
            } catch (e: Throwable) {
                progress.update { current ->
                    current.copy(isSubmitting = false, submitFailed = true)
                }
            }
        }
    }
}
