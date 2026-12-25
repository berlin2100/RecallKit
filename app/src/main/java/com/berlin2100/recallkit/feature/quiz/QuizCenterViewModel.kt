package com.berlin2100.recallkit.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.quiz.QuizRules
import com.berlin2100.recallkit.domain.usecase.GetQuizDecksUseCase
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

data class QuizCenterUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val decks: List<QuizDeckOption> = emptyList(),
    val selectedDeckId: Long? = null,
    val questionCount: Int = QuizRules.DEFAULT_QUESTION_COUNT,
) {
    val selectedDeck: QuizDeckOption?
        get() = decks.firstOrNull { it.deckId == selectedDeckId }

    val maxQuestions: Int
        get() = selectedDeck?.maxQuestions ?: 0

    val canStart: Boolean
        get() = selectedDeck?.canGenerate == true &&
            maxQuestions > 0 &&
            questionCount in 1..maxQuestions

    val isEmpty: Boolean
        get() = !isLoading && !loadFailed && decks.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class QuizCenterViewModel(
    private val getQuizDecksUseCase: GetQuizDecksUseCase,
) : ViewModel() {

    private data class Selection(
        val deckId: Long? = null,
        val questionCount: Int = QuizRules.DEFAULT_QUESTION_COUNT,
    )

    private sealed interface DecksLoad {
        data object Loading : DecksLoad
        data class Success(val decks: List<QuizDeckOption>) : DecksLoad
        data object Error : DecksLoad
    }

    private val retryTrigger = MutableStateFlow(0)
    private val selection = MutableStateFlow(Selection())

    private val decksLoad: Flow<DecksLoad> = retryTrigger.flatMapLatest {
        getQuizDecksUseCase()
            .map<List<QuizDeckOption>, DecksLoad> { DecksLoad.Success(it) }
            .onStart { emit(DecksLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DecksLoad.Error)
            }
    }

    val uiState: StateFlow<QuizCenterUiState> =
        combine(decksLoad, selection) { load, selected ->
            when (load) {
                DecksLoad.Loading -> QuizCenterUiState(isLoading = true)
                DecksLoad.Error -> QuizCenterUiState(isLoading = false, loadFailed = true)
                is DecksLoad.Success -> {
                    val selectedDeck = load.decks.firstOrNull {
                        it.deckId == selected.deckId
                    }
                    val maxQuestions = selectedDeck?.maxQuestions ?: 0
                    val effectiveCount = if (maxQuestions > 0) {
                        selected.questionCount.coerceIn(1, maxQuestions)
                    } else {
                        selected.questionCount
                    }
                    QuizCenterUiState(
                        isLoading = false,
                        loadFailed = false,
                        decks = load.decks,
                        selectedDeckId = selectedDeck?.deckId,
                        questionCount = effectiveCount,
                    )
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QuizCenterUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onSelectDeck(deckId: Long) {
        val deck = uiState.value.decks.firstOrNull { it.deckId == deckId }
        selection.update { current ->
            val clampedCount = if (deck?.canGenerate == true) {
                current.questionCount.coerceIn(1, deck.maxQuestions)
            } else {
                current.questionCount
            }
            current.copy(deckId = deckId, questionCount = clampedCount)
        }
    }

    fun onIncrementQuestionCount() {
        val state = uiState.value
        val deck = state.selectedDeck ?: return
        if (!deck.canGenerate) return
        val next = (state.questionCount + 1).coerceAtMost(deck.maxQuestions)
        selection.update { it.copy(questionCount = next) }
    }

    fun onDecrementQuestionCount() {
        val state = uiState.value
        val deck = state.selectedDeck ?: return
        if (!deck.canGenerate) return
        val next = (state.questionCount - 1).coerceAtLeast(1)
        selection.update { it.copy(questionCount = next) }
    }
}
