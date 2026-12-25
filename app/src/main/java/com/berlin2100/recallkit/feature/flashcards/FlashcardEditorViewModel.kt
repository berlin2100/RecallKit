package com.berlin2100.recallkit.feature.flashcards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.usecase.CreateFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateFlashcardUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FlashcardEditorUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val deckMissing: Boolean = false,
    val cardMissing: Boolean = false,
    val deckTitle: String = "",
    val question: String = "",
    val answer: String = "",
    val questionError: ValidationError? = null,
    val answerError: ValidationError? = null,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val saved: Boolean = false,
)

class FlashcardEditorViewModel(
    private val deckId: Long,
    private val flashcardId: Long?,
    private val getDeckUseCase: GetDeckUseCase,
    private val getFlashcardUseCase: GetFlashcardUseCase,
    private val createFlashcardUseCase: CreateFlashcardUseCase,
    private val updateFlashcardUseCase: UpdateFlashcardUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FlashcardEditorUiState())
    val uiState: StateFlow<FlashcardEditorUiState> = _uiState.asStateFlow()

    init {
        loadForm()
    }

    private fun loadForm() {
        when {
            deckId <= 0L -> {
                _uiState.value = FlashcardEditorUiState(isLoading = false, deckMissing = true)
            }

            flashcardId != null && flashcardId <= 0L -> {
                _uiState.value = FlashcardEditorUiState(isLoading = false, cardMissing = true)
            }

            else -> viewModelScope.launch {
                try {
                    val deck = getDeckUseCase(deckId).first()
                    if (deck == null) {
                        _uiState.update {
                            it.copy(isLoading = false, deckMissing = true)
                        }
                        return@launch
                    }
                    if (flashcardId == null) {
                        _uiState.update {
                            it.copy(isLoading = false, deckTitle = deck.title)
                        }
                        return@launch
                    }
                    val card = getFlashcardUseCase(flashcardId).first()
                    if (card == null || card.deckId != deckId) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                deckTitle = deck.title,
                                cardMissing = true,
                            )
                        }
                        return@launch
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            deckTitle = deck.title,
                            question = card.question,
                            answer = card.answer,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _uiState.update {
                        it.copy(isLoading = false, loadFailed = true)
                    }
                }
            }
        }
    }

    fun onRetry() {
        _uiState.value = FlashcardEditorUiState()
        loadForm()
    }

    fun onQuestionChange(value: String) {
        _uiState.update { it.copy(question = value, questionError = null, saveFailed = false) }
    }

    fun onAnswerChange(value: String) {
        _uiState.update { it.copy(answer = value, answerError = null, saveFailed = false) }
    }

    fun onSave() {
        val current = _uiState.value
        if (current.isLoading || current.isSaving || current.deckMissing || current.cardMissing) return
        _uiState.update {
            it.copy(
                isSaving = true,
                questionError = null,
                answerError = null,
                saveFailed = false,
            )
        }
        viewModelScope.launch {
            try {
                if (flashcardId == null) {
                    createFlashcardUseCase(deckId, current.question, current.answer)
                } else {
                    updateFlashcardUseCase(flashcardId, current.question, current.answer)
                }
                _uiState.update { it.copy(isSaving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ValidationException) {
                _uiState.update { state ->
                    state.copy(
                        isSaving = false,
                        questionError = e.error.takeIf {
                            it == ValidationError.BLANK_QUESTION ||
                                it == ValidationError.INVALID_DECK_ID ||
                                it == ValidationError.INVALID_FLASHCARD_ID
                        },
                        answerError = e.error.takeIf { it == ValidationError.BLANK_ANSWER },
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    fun onSavedHandled() {
        _uiState.update { it.copy(saved = false) }
    }
}
