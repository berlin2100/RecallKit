package com.berlin2100.recallkit.feature.quiz

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.QuizQuestion
import com.berlin2100.recallkit.domain.usecase.GenerateQuizUseCase
import com.berlin2100.recallkit.domain.usecase.SaveQuizAttemptUseCase
import com.berlin2100.recallkit.testing.FakeQuizRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuizSessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeQuizRepository()

    private fun createViewModel(
        deckId: Long = 1L,
        questionCount: Int = 2,
    ) = QuizSessionViewModel(
        deckId = deckId,
        questionCount = questionCount,
        generateQuizUseCase = GenerateQuizUseCase(repository),
        saveQuizAttemptUseCase = SaveQuizAttemptUseCase(repository),
    )

    private fun question(
        index: Int,
        correctIndex: Int = index % 4,
        flashcardId: Long? = (index + 1).toLong(),
    ): QuizQuestion {
        val options = listOf("A$index", "B$index", "C$index", "D$index")
        return QuizQuestion(
            flashcardId = flashcardId,
            question = "Question $index",
            options = options,
            correctOptionIndex = correctIndex,
            correctAnswer = options[correctIndex],
        )
    }

    private fun generatedQuiz(
        deckId: Long = 1L,
        questionCount: Int = 2,
        deckTitle: String = "  Deck 1  ",
        startedAt: Long = 1_000L,
        questions: List<QuizQuestion>? = null,
    ) = GeneratedQuiz(
        deckId = deckId,
        deckTitle = deckTitle,
        startedAt = startedAt,
        questions = questions ?: List(questionCount) { index -> question(index) },
    )

    @Test
    fun loadsGeneratedQuizWithInitialState() = runTest(mainDispatcherRule.dispatcher) {
        val quiz = generatedQuiz(questionCount = 2)
        repository.generatedQuiz = quiz

        val viewModel = createViewModel(deckId = 1L, questionCount = 2)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.loadError)
        assertEquals(quiz, state.quiz)
        assertEquals(0, state.currentIndex)
        assertEquals(listOf<Int?>(null, null), state.answers)
        assertNull(state.grade)
        assertFalse(state.isSaving)
        assertFalse(state.saveFailed)
        assertNull(state.completedAttempt)
        assertEquals(2, state.totalQuestions)
        assertEquals("Question 0", state.currentQuestion?.question)
        assertNull(state.currentSelectedIndex)
        assertFalse(state.isCurrentAnswered)
        assertFalse(state.isCurrentCorrect)
        assertFalse(state.isLastQuestion)
        assertEquals(0, state.answeredCount)
        assertEquals(0f, state.progressFraction, 0f)
        assertFalse(state.showResult)
        assertEquals(listOf(1L to 2), repository.generateCalls)
    }

    @Test
    fun showsLoadingWhileGenerationIsSuspendedAndIgnoresInput() = runTest(mainDispatcherRule.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        repository.generatedQuiz = generatedQuiz()
        repository.generateGate = gate

        val viewModel = createViewModel()
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertTrue(state.isLoading)
        assertNull(state.quiz)
        assertNull(state.loadError)
        assertNull(state.currentQuestion)
        assertEquals(0, state.totalQuestions)
        assertFalse(state.isLastQuestion)
        assertEquals(0f, state.progressFraction, 0f)

        viewModel.onSelectOption(0)
        viewModel.onNext()
        viewModel.retryLoad()
        advanceUntilIdle()
        assertEquals(listOf(1L to 2), repository.generateCalls)
        assertTrue(viewModel.uiState.value.isLoading)

        gate.complete(Unit)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.totalQuestions)
        assertEquals(listOf<Int?>(null, null), state.answers)
    }

    @Test
    fun generationErrorsMapToSpecificLoadErrorsAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        val cases = listOf(
            NotFoundException("missing") to QuizLoadError.DECK_MISSING,
            ValidationException(ValidationError.INSUFFICIENT_QUIZ_CARDS) to QuizLoadError.INSUFFICIENT_CONTENT,
            ValidationException(ValidationError.INVALID_DECK_ID) to QuizLoadError.INVALID_REQUEST,
            ValidationException(ValidationError.INVALID_QUESTION_COUNT) to QuizLoadError.INVALID_REQUEST,
            ValidationException(ValidationError.INVALID_QUIZ_SUBMISSION) to QuizLoadError.INVALID_REQUEST,
            DataAccessException("storage") to QuizLoadError.LOAD_FAILED,
            IllegalStateException("unexpected") to QuizLoadError.LOAD_FAILED,
        )
        cases.forEach { (failure, expected) ->
            repository.generateFailure = failure
            repository.generatedQuiz = generatedQuiz()
            val viewModel = createViewModel()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals("Wrong error for $failure", expected, state.loadError)
            assertNull(state.quiz)
            assertEquals(0, state.totalQuestions)
            assertNull(state.grade)
            assertFalse(state.isSaving)
            assertFalse(state.showResult)
        }

        repository.generateFailure = NotFoundException("missing once")
        val retryViewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(QuizLoadError.DECK_MISSING, retryViewModel.uiState.value.loadError)
        val callsBefore = repository.generateCalls.size

        repository.generateFailure = null
        repository.generatedQuiz = generatedQuiz(questionCount = 3)
        retryViewModel.retryLoad()
        advanceUntilIdle()

        val recovered = retryViewModel.uiState.value
        assertNull(recovered.loadError)
        assertFalse(recovered.isLoading)
        assertEquals(3, recovered.totalQuestions)
        assertEquals(callsBefore + 1, repository.generateCalls.size)

        retryViewModel.retryLoad()
        advanceUntilIdle()
        assertEquals(callsBefore + 1, repository.generateCalls.size)
    }

    @Test
    fun invalidDeckIdOrQuestionCountFailsValidationRequestWithoutRepositoryCall() = runTest(mainDispatcherRule.dispatcher) {
        val invalidDeck = createViewModel(deckId = 0L, questionCount = 2)
        val invalidDeckNegative = createViewModel(deckId = -5L, questionCount = 2)
        val invalidCountZero = createViewModel(deckId = 1L, questionCount = 0)
        val invalidCountNegative = createViewModel(deckId = 1L, questionCount = -3)
        advanceUntilIdle()

        listOf(invalidDeck, invalidDeckNegative, invalidCountZero, invalidCountNegative).forEach { viewModel ->
            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals(QuizLoadError.INVALID_REQUEST, state.loadError)
            assertNull(state.quiz)
            assertFalse(state.isSaving)
        }
        assertTrue(repository.generateCalls.isEmpty())
        assertTrue(repository.savedSubmissions.isEmpty())
    }

    @Test
    fun answeringLocksSelectionAndNavigatesThroughQuestions() = runTest(mainDispatcherRule.dispatcher) {
        val quiz = generatedQuiz(questionCount = 3)
        repository.generatedQuiz = quiz
        val viewModel = createViewModel(questionCount = 3)
        advanceUntilIdle()

        // Next is ignored before answering.
        viewModel.onNext()
        advanceUntilIdle()
        var state = viewModel.uiState.value
        assertEquals(0, state.currentIndex)
        assertEquals(0, state.answeredCount)
        assertEquals(0f, state.progressFraction, 0f)

        // Out-of-range options are ignored.
        viewModel.onSelectOption(-1)
        viewModel.onSelectOption(4)
        viewModel.onSelectOption(99)
        state = viewModel.uiState.value
        assertFalse(state.isCurrentAnswered)
        assertNull(state.answers[0])

        // Correct answer locks immediately and later taps change nothing.
        viewModel.onSelectOption(0)
        state = viewModel.uiState.value
        assertEquals(0, state.currentSelectedIndex)
        assertTrue(state.isCurrentAnswered)
        assertTrue(state.isCurrentCorrect)
        assertEquals(1, state.answeredCount)
        assertEquals(1f / 3f, state.progressFraction, 0.0001f)
        assertFalse(state.isLastQuestion)
        viewModel.onSelectOption(1)
        state = viewModel.uiState.value
        assertEquals(0, state.answers[0])

        // Advance to the second question without answering it first.
        viewModel.onNext()
        state = viewModel.uiState.value
        assertEquals(1, state.currentIndex)
        assertEquals("Question 1", state.currentQuestion?.question)
        assertNull(state.currentSelectedIndex)
        assertFalse(state.isCurrentAnswered)
        assertFalse(state.isCurrentCorrect)
        assertEquals(1, state.answeredCount)
        assertEquals(1f / 3f, state.progressFraction, 0.0001f)
        viewModel.onNext()
        state = viewModel.uiState.value
        assertEquals(1, state.currentIndex)

        // Wrong answer is tracked as answered but incorrect.
        val wrongForSecond = (1 + 1) % 4
        viewModel.onSelectOption(wrongForSecond)
        state = viewModel.uiState.value
        assertEquals(wrongForSecond, state.currentSelectedIndex)
        assertTrue(state.isCurrentAnswered)
        assertFalse(state.isCurrentCorrect)
        assertEquals(2, state.answeredCount)
        assertEquals(2f / 3f, state.progressFraction, 0.0001f)

        viewModel.onNext()
        state = viewModel.uiState.value
        assertEquals(2, state.currentIndex)
        assertTrue(state.isLastQuestion)
        assertEquals(2f / 3f, state.progressFraction, 0.0001f)
        viewModel.onNext()
        state = viewModel.uiState.value
        assertEquals(2, state.currentIndex)
        assertFalse(state.showResult)
        assertTrue(repository.savedSubmissions.isEmpty())

        viewModel.onSelectOption(2)
        state = viewModel.uiState.value
        assertTrue(state.isCurrentCorrect)
        assertEquals(3, state.answeredCount)
        assertEquals(1f, state.progressFraction, 0f)
        assertEquals(listOf<Int?>(0, wrongForSecond, 2), state.answers)
        assertFalse(state.showResult)
    }

    @Test
    fun finishingQuizScoresSavesAtomicallyAndLocksWhileSaving() = runTest(mainDispatcherRule.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val quiz = generatedQuiz(questionCount = 2, deckTitle = "  Deck 1  ", startedAt = 1_000L)
        repository.generatedQuiz = quiz
        repository.saveGate = gate
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onSelectOption(0) // Q0 correct (correct index 0)
        viewModel.onNext()
        viewModel.onSelectOption(2) // Q1 wrong (correct index 1)
        viewModel.onNext()
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertTrue(state.showResult)
        assertTrue(state.isSaving)
        assertFalse(state.saveFailed)
        assertNull(state.completedAttempt)
        val grade = requireNotNull(state.grade)
        assertEquals(2, grade.totalQuestions)
        assertEquals(1, grade.correctCount)
        assertEquals(1, grade.incorrectCount)
        assertEquals(50.0, grade.percentage, 0.0)
        assertEquals(listOf(0, 2), grade.outcomes.map { it.selectedOptionIndex })
        assertEquals(listOf(0, 1), grade.outcomes.map { it.correctOptionIndex })
        assertEquals(listOf("A0", "C1"), grade.outcomes.map { it.selectedAnswer })
        assertEquals(listOf("A0", "B1"), grade.outcomes.map { it.correctAnswer })
        assertEquals(listOf(true, false), grade.outcomes.map { it.isCorrect })
        assertEquals(1, repository.savedSubmissions.size)
        val submission = repository.savedSubmissions.single()
        assertEquals(1L, submission.deckId)
        assertEquals("  Deck 1  ", submission.deckTitle)
        assertEquals(1_000L, submission.startedAt)
        assertEquals(quiz.questions, submission.questions)
        assertEquals(listOf(0, 2), submission.selectedOptionIndices)

        // All interactions are ignored while the completion save is in flight.
        viewModel.onSelectOption(1)
        viewModel.onNext()
        viewModel.retrySave()
        viewModel.restartQuiz()
        viewModel.onNext()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertEquals(listOf<Int?>(0, 2), state.answers)
        assertEquals(1, repository.savedSubmissions.size)
        assertEquals(1, repository.generateCalls.size)
        assertTrue(state.isSaving)

        gate.complete(Unit)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.isSaving)
        assertFalse(state.saveFailed)
        assertTrue(state.showResult)
        val attempt = requireNotNull(state.completedAttempt)
        assertEquals(1L, attempt.id)
        assertEquals(1L, attempt.deckId)
        assertEquals("Deck 1", attempt.deckTitle)
        assertEquals(1_000L, attempt.startedAt)
        assertEquals(5_000L, attempt.completedAt)
        assertEquals(2, attempt.totalQuestions)
        assertEquals(1, attempt.correctCount)
        assertEquals(1, attempt.incorrectCount)
        assertEquals(50.0, attempt.percentage, 0.0)
        assertEquals(1, repository.savedSubmissions.size)
        assertEquals(listOf(attempt), repository.historyFlow.value)

        // Post-completion taps and duplicate retry/next are ignored; restart is still available.
        viewModel.onSelectOption(1)
        viewModel.onNext()
        viewModel.retrySave()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertEquals(listOf<Int?>(0, 2), state.answers)
        assertEquals(1, repository.savedSubmissions.size)
        assertEquals(1, repository.generateCalls.size)
    }

    @Test
    fun allCorrectAnswersProduceFullScoreAttempt() = runTest(mainDispatcherRule.dispatcher) {
        repository.generatedQuiz = generatedQuiz(questionCount = 2)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onSelectOption(0)
        viewModel.onNext()
        viewModel.onSelectOption(1)
        viewModel.onNext()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val attempt = requireNotNull(state.completedAttempt)
        assertEquals(2, attempt.totalQuestions)
        assertEquals(2, attempt.correctCount)
        assertEquals(0, attempt.incorrectCount)
        assertEquals(100.0, attempt.percentage, 0.0)
        assertFalse(state.isSaving)
        assertFalse(state.saveFailed)
        assertTrue(state.grade?.outcomes?.all { it.isCorrect } == true)
        assertEquals(1L, attempt.id)
    }

    @Test
    fun saveFailureShowsRetryStateAndRetryPersistsAttempt() = runTest(mainDispatcherRule.dispatcher) {
        repository.generatedQuiz = generatedQuiz(questionCount = 2)
        repository.saveFailure = DataAccessException("write failed")
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Retry before finishing does nothing.
        viewModel.retrySave()
        assertEquals(0, repository.savedSubmissions.size)

        viewModel.onSelectOption(0)
        viewModel.onNext()
        viewModel.onSelectOption(1)
        viewModel.onNext()
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertTrue(state.showResult)
        assertFalse(state.isSaving)
        assertTrue(state.saveFailed)
        assertNull(state.completedAttempt)
        assertNotNull(state.grade)
        assertEquals(1, repository.savedSubmissions.size)

        // Restart is unavailable until saving succeeds.
        viewModel.restartQuiz()
        advanceUntilIdle()
        assertEquals(1, repository.generateCalls.size)
        assertTrue(viewModel.uiState.value.showResult)

        // Retrying while the failure persists keeps the retry state.
        viewModel.retrySave()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertTrue(state.saveFailed)
        assertFalse(state.isSaving)
        assertNull(state.completedAttempt)
        assertEquals(2, repository.savedSubmissions.size)

        repository.saveFailure = null
        viewModel.retrySave()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.saveFailed)
        assertFalse(state.isSaving)
        val attempt = requireNotNull(state.completedAttempt)
        assertEquals(1L, attempt.id)
        assertEquals(2, attempt.correctCount)
        assertEquals(100.0, attempt.percentage, 0.0)
        assertEquals(3, repository.savedSubmissions.size)

        viewModel.retrySave()
        advanceUntilIdle()
        assertEquals(3, repository.savedSubmissions.size)
    }

    @Test
    fun restartReloadsFreshQuizAndResetsProgress() = runTest(mainDispatcherRule.dispatcher) {
        repository.generatedQuiz = generatedQuiz(questionCount = 2, deckTitle = "Deck 1")
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Restart is ignored before a saved completion exists.
        viewModel.restartQuiz()
        advanceUntilIdle()
        assertEquals(1, repository.generateCalls.size)

        viewModel.onSelectOption(0)
        viewModel.onNext()
        viewModel.onSelectOption(1)
        viewModel.onNext()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.completedAttempt)

        val secondGate = CompletableDeferred<Unit>()
        val freshQuiz = generatedQuiz(questionCount = 3, deckTitle = "Deck 1", startedAt = 2_000L)
        repository.generatedQuiz = freshQuiz
        repository.generateGate = secondGate
        viewModel.restartQuiz()

        var state = viewModel.uiState.value
        assertTrue(state.isLoading)
        assertNull(state.quiz)
        assertNull(state.grade)
        assertNull(state.completedAttempt)
        assertFalse(state.isSaving)
        assertFalse(state.saveFailed)
        assertEquals(2, repository.generateCalls.size)
        assertEquals(listOf(1L to 2, 1L to 2), repository.generateCalls)

        secondGate.complete(Unit)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(freshQuiz, state.quiz)
        assertEquals(0, state.currentIndex)
        assertEquals(listOf<Int?>(null, null, null), state.answers)
        assertNull(state.grade)
        assertNull(state.completedAttempt)
        assertEquals(0, state.answeredCount)
        assertEquals(0f, state.progressFraction, 0f)
        assertFalse(state.showResult)
    }

    @Test
    fun invalidGeneratedQuestionFailsFinishingWithoutSaving() = runTest(mainDispatcherRule.dispatcher) {
        val invalidQuestion = QuizQuestion(
            flashcardId = 1L,
            question = "Broken",
            options = listOf("Duplicate", " duplicate ", "C", "D"),
            correctOptionIndex = 0,
            correctAnswer = "Duplicate",
        )
        repository.generatedQuiz = generatedQuiz(questions = listOf(invalidQuestion))
        val viewModel = createViewModel(questionCount = 1)
        advanceUntilIdle()

        viewModel.onSelectOption(0)
        viewModel.onNext()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(QuizLoadError.INVALID_REQUEST, state.loadError)
        assertNull(state.grade)
        assertFalse(state.showResult)
        assertFalse(state.isSaving)
        assertFalse(state.saveFailed)
        assertNotNull(state.quiz)
        assertTrue(repository.savedSubmissions.isEmpty())
        assertTrue(repository.historyFlow.value.isEmpty())

        // Retry-load is ignored while a quiz object exists.
        val callsBefore = repository.generateCalls.size
        viewModel.retryLoad()
        advanceUntilIdle()
        assertEquals(callsBefore, repository.generateCalls.size)
    }
}
