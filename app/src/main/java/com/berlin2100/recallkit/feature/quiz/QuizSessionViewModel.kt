package com.berlin2100.recallkit.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizGrade
import com.berlin2100.recallkit.domain.model.QuizQuestion
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.quiz.QuizScoring
import com.berlin2100.recallkit.domain.usecase.GenerateQuizUseCase
import com.berlin2100.recallkit.domain.usecase.SaveQuizAttemptUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class QuizLoadError {
    DECK_MISSING,
    INSUFFICIENT_CONTENT,
    INVALID_REQUEST,
    LOAD_FAILED,
}

data class QuizSessionUiState(
    val isLoading: Boolean = true,
    val loadError: QuizLoadError? = null,
    val quiz: GeneratedQuiz? = null,
    val currentIndex: Int = 0,
    val answers: List<Int?> = emptyList(),
    val grade: QuizGrade? = null,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val completedAttempt: QuizAttempt? = null,
) {
    val totalQuestions: Int
        get() = quiz?.questions?.size ?: 0

    val currentQuestion: QuizQuestion?
        get() = quiz?.questions?.getOrNull(currentIndex)

    val currentSelectedIndex: Int?
        get() = answers.getOrNull(currentIndex)

    val isCurrentAnswered: Boolean
        get() = currentSelectedIndex != null

    val isCurrentCorrect: Boolean
        get() {
            val selected = currentSelectedIndex ?: return false
            return selected == currentQuestion?.correctOptionIndex
        }

    val isLastQuestion: Boolean
        get() = quiz != null && currentIndex == totalQuestions - 1

    val answeredCount: Int
        get() = answers.count { it != null }

    val progressFraction: Float
        get() = if (totalQuestions == 0) {
            0f
        } else {
            val completed = currentIndex + if (isCurrentAnswered) 1 else 0
            (completed.toFloat() / totalQuestions.toFloat()).coerceIn(0f, 1f)
        }

    val showResult: Boolean
        get() = grade != null
}

class QuizSessionViewModel(
    private val deckId: Long,
    private val questionCount: Int,
    private val generateQuizUseCase: GenerateQuizUseCase,
    private val saveQuizAttemptUseCase: SaveQuizAttemptUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuizSessionUiState())
    val uiState: StateFlow<QuizSessionUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        startNewQuiz()
    }

    fun retryLoad() {
        val state = _uiState.value
        if (state.isLoading || state.quiz != null || state.isSaving) return
        startNewQuiz()
    }

    fun onSelectOption(optionIndex: Int) {
        val state = _uiState.value
        if (state.isLoading || state.showResult || state.isSaving) return
        val question = state.currentQuestion ?: return
        if (state.isCurrentAnswered) return
        if (optionIndex !in question.options.indices) return
        _uiState.update { current ->
            if (current.currentIndex != state.currentIndex ||
                current.isCurrentAnswered ||
                current.quiz !== state.quiz
            ) {
                current
            } else {
                val updatedAnswers = current.answers.toMutableList().also { answers ->
                    answers[current.currentIndex] = optionIndex
                }
                current.copy(answers = updatedAnswers)
            }
        }
    }

    fun onNext() {
        val state = _uiState.value
        if (state.isLoading || state.showResult || state.isSaving) return
        if (state.quiz == null || !state.isCurrentAnswered) return
        if (!state.isLastQuestion) {
            _uiState.update { current ->
                if (current.isSaving || current.showResult) {
                    current
                } else {
                    current.copy(currentIndex = current.currentIndex + 1)
                }
            }
            return
        }
        finishQuiz(state)
    }

    fun retrySave() {
        val state = _uiState.value
        val quiz = state.quiz ?: return
        if (state.isSaving || state.completedAttempt != null || !state.saveFailed) return
        val selected = state.answers.map { it ?: return }
        _uiState.update { it.copy(isSaving = true, saveFailed = false) }
        saveAttempt(quiz, selected)
    }

    fun restartQuiz() {
        val state = _uiState.value
        if (state.isSaving || state.completedAttempt == null) return
        startNewQuiz()
    }

    private fun startNewQuiz() {
        if (_uiState.value.isSaving) return
        loadJob?.cancel()
        _uiState.value = QuizSessionUiState(isLoading = true)
        loadJob = viewModelScope.launch {
            try {
                val quiz = generateQuizUseCase(deckId, questionCount)
                _uiState.value = QuizSessionUiState(
                    isLoading = false,
                    quiz = quiz,
                    currentIndex = 0,
                    answers = List(quiz.questions.size) { null },
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: NotFoundException) {
                _uiState.value = QuizSessionUiState(
                    isLoading = false,
                    loadError = QuizLoadError.DECK_MISSING,
                )
            } catch (error: ValidationException) {
                val loadError = when (error.error) {
                    ValidationError.INSUFFICIENT_QUIZ_CARDS ->
                        QuizLoadError.INSUFFICIENT_CONTENT
                    ValidationError.INVALID_DECK_ID,
                    ValidationError.INVALID_QUESTION_COUNT,
                    -> QuizLoadError.INVALID_REQUEST
                    else -> QuizLoadError.INVALID_REQUEST
                }
                _uiState.value = QuizSessionUiState(
                    isLoading = false,
                    loadError = loadError,
                )
            } catch (error: Throwable) {
                _uiState.value = QuizSessionUiState(
                    isLoading = false,
                    loadError = QuizLoadError.LOAD_FAILED,
                )
            }
        }
    }

    private fun finishQuiz(state: QuizSessionUiState) {
        val quiz = state.quiz ?: return
        val selected = state.answers.map { it ?: return }
        val grade = try {
            QuizScoring.grade(quiz.questions, selected)
        } catch (error: ValidationException) {
            _uiState.update { it.copy(loadError = QuizLoadError.INVALID_REQUEST) }
            return
        }
        _uiState.update { it.copy(grade = grade, isSaving = true, saveFailed = false) }
        saveAttempt(quiz, selected)
    }

    private fun saveAttempt(quiz: GeneratedQuiz, selected: List<Int>) {
        val submission = QuizSubmission(
            deckId = quiz.deckId,
            deckTitle = quiz.deckTitle,
            startedAt = quiz.startedAt,
            questions = quiz.questions,
            selectedOptionIndices = selected,
        )
        viewModelScope.launch {
            try {
                val attempt = saveQuizAttemptUseCase(submission)
                _uiState.update { current ->
                    if (current.quiz === quiz) {
                        current.copy(
                            isSaving = false,
                            saveFailed = false,
                            completedAttempt = attempt,
                        )
                    } else {
                        current
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update { current ->
                    if (current.quiz === quiz) {
                        current.copy(isSaving = false, saveFailed = true)
                    } else {
                        current
                    }
                }
            }
        }
    }
}
