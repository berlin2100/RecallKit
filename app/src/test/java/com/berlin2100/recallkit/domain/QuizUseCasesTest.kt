package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.GeneratedQuiz
import com.berlin2100.recallkit.domain.model.LearningStatistics
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.model.QuizAttemptQuestion
import com.berlin2100.recallkit.domain.model.QuizDeckOption
import com.berlin2100.recallkit.domain.model.QuizQuestion
import com.berlin2100.recallkit.domain.model.QuizSubmission
import com.berlin2100.recallkit.domain.repository.QuizRepository
import com.berlin2100.recallkit.domain.usecase.GenerateQuizUseCase
import com.berlin2100.recallkit.domain.usecase.GetQuizAttemptDetailUseCase
import com.berlin2100.recallkit.domain.usecase.GetQuizDecksUseCase
import com.berlin2100.recallkit.domain.usecase.GetQuizHistoryUseCase
import com.berlin2100.recallkit.domain.usecase.GetStatisticsUseCase
import com.berlin2100.recallkit.domain.usecase.SaveQuizAttemptUseCase
import com.berlin2100.recallkit.testing.FakeQuizRepository
import com.berlin2100.recallkit.testing.FakeStatisticsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizUseCasesTest {

    private val repository = FakeQuizRepository()
    private val statisticsRepository = FakeStatisticsRepository()

    private fun question(
        text: String = "Capital of France?",
        options: List<String> = listOf("Paris", "Rome", "Berlin", "Madrid"),
        correctIndex: Int = 0,
        flashcardId: Long? = 1L,
    ) = QuizQuestion(
        flashcardId = flashcardId,
        question = text,
        options = options,
        correctOptionIndex = correctIndex,
        correctAnswer = options[correctIndex],
    )

    private fun generatedQuiz(
        deckId: Long = 4L,
        questionCount: Int = 2,
    ) = GeneratedQuiz(
        deckId = deckId,
        deckTitle = "Deck",
        startedAt = 1_000L,
        questions = List(questionCount) { index ->
            question(
                text = "Question $index",
                options = listOf("A$index", "B$index", "C$index", "D$index"),
                correctIndex = index % 4,
                flashcardId = (index + 1).toLong(),
            )
        },
    )

    private fun submission(
        deckId: Long = 4L,
        deckTitle: String = "Deck",
        startedAt: Long = 1_000L,
        questions: List<QuizQuestion> = listOf(question()),
        selections: List<Int> = listOf(0),
    ) = QuizSubmission(
        deckId = deckId,
        deckTitle = deckTitle,
        startedAt = startedAt,
        questions = questions,
        selectedOptionIndices = selections,
    )

    private fun attempt(id: Long = 1L) = QuizAttempt(
        id = id,
        deckId = 4L,
        deckTitle = "Deck",
        startedAt = 1_000L,
        completedAt = 2_000L,
        totalQuestions = 2,
        correctCount = 1,
        incorrectCount = 1,
        percentage = 50.0,
    )

    private fun attemptDetail(attempt: QuizAttempt = attempt()) = QuizAttemptDetail(
        attempt = attempt,
        questions = listOf(
            QuizAttemptQuestion(
                id = 10L,
                attemptId = attempt.id,
                flashcardId = 1L,
                orderIndex = 0,
                questionText = "Q1",
                options = listOf("A", "B", "C", "D"),
                correctOptionIndex = 0,
                selectedOptionIndex = 0,
                correctAnswer = "A",
                selectedAnswer = "A",
                isCorrect = true,
            ),
        ),
    )

    @Test
    fun getQuizDecksDelegatesToRepository() = runTest {
        val options = listOf(
            QuizDeckOption(
                deckId = 1L,
                deckTitle = "Deck",
                description = "Desc",
                totalCardCount = 4,
                eligibleQuestionCount = 4,
                distinctAnswerCount = 4,
                canGenerate = true,
            ),
        )
        repository.setDecks(options)

        assertEquals(options, GetQuizDecksUseCase(repository)().first())
        assertEquals(1, repository.startObservingDecksCalls)
    }

    @Test
    fun generateQuizValidatesAndDelegatesToRepository() = runTest {
        val useCase = GenerateQuizUseCase(repository)
        val quiz = generatedQuiz(deckId = 9L, questionCount = 3)
        repository.generatedQuiz = quiz

        assertEquals(quiz, useCase(9L, 3))
        assertEquals(listOf(9L to 3), repository.generateCalls)
    }

    @Test
    fun generateQuizRejectsInvalidDeckIdAndQuestionCountBeforeRepositoryCall() = runTest {
        val useCase = GenerateQuizUseCase(repository)

        listOf(0L, -1L).forEach { deckId ->
            assertValidationError(ValidationError.INVALID_DECK_ID) {
                useCase(deckId, 2)
            }
        }
        listOf(0, -2).forEach { count ->
            assertValidationError(ValidationError.INVALID_QUESTION_COUNT) {
                useCase(1L, count)
            }
        }
        assertTrue(repository.generateCalls.isEmpty())
    }

    @Test
    fun generateQuizPropagatesRepositoryFailures() = runTest {
        val useCase = GenerateQuizUseCase(repository)

        repository.generateFailure = NotFoundException("missing")
        assertTrue(
            runCatching { useCase(99L, 2) }.exceptionOrNull() is NotFoundException,
        )

        repository.generateFailure = ValidationException(
            ValidationError.INSUFFICIENT_QUIZ_CARDS,
        )
        assertValidationError(ValidationError.INSUFFICIENT_QUIZ_CARDS) {
            useCase(1L, 2)
        }

        repository.generateFailure = DataAccessException("db failed")
        assertTrue(
            runCatching { useCase(1L, 2) }.exceptionOrNull() is DataAccessException,
        )
    }

    @Test
    fun saveQuizAttemptValidatesAndDelegatesToRepository() = runTest {
        val useCase = SaveQuizAttemptUseCase(repository)
        val validSubmission = submission(questions = generatedQuiz(questionCount = 2).questions, selections = listOf(0, 2))

        val saved = useCase(validSubmission)

        assertEquals(1L, saved.id)
        assertEquals(listOf(validSubmission), repository.savedSubmissions)
        assertEquals(2, saved.totalQuestions)
        assertEquals(1, saved.correctCount)
        assertEquals(1, saved.incorrectCount)
        assertEquals(50.0, saved.percentage, 0.0)
    }

    @Test
    fun saveQuizAttemptRejectsInvalidSubmissionBeforeRepositoryCall() = runTest {
        val useCase = SaveQuizAttemptUseCase(repository)
        val validQuestions = generatedQuiz(questionCount = 2).questions

        assertValidationError(ValidationError.INVALID_DECK_ID) {
            useCase(submission(deckId = 0L))
        }
        assertValidationError(ValidationError.INVALID_DECK_ID) {
            useCase(submission(deckId = -4L))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            useCase(submission(deckTitle = "   "))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            useCase(submission(startedAt = -1L))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            useCase(submission(questions = emptyList(), selections = emptyList()))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            useCase(submission(questions = validQuestions, selections = listOf(0)))
        }
        assertValidationError(ValidationError.INVALID_QUIZ_SUBMISSION) {
            useCase(submission(questions = validQuestions, selections = listOf(0, 1, 2)))
        }
        assertTrue(repository.savedSubmissions.isEmpty())
    }

    @Test
    fun saveQuizAttemptPropagatesRepositoryFailures() = runTest {
        val useCase = SaveQuizAttemptUseCase(repository)
        val validSubmission = submission()
        repository.saveFailure = DataAccessException("write failed")

        val error = runCatching { useCase(validSubmission) }.exceptionOrNull()

        assertTrue(error is DataAccessException)
    }

    @Test
    fun getQuizHistoryUsesDefaultAndRequestedLimits() = runTest {
        val attempts = listOf(attempt(2L), attempt(1L))
        repository.setHistory(attempts)

        assertEquals(attempts, GetQuizHistoryUseCase(repository)().first())
        assertEquals(attempts, GetQuizHistoryUseCase(repository)(limit = 25).first())
        assertEquals(listOf(200, 25), repository.observedHistoryLimits)
    }

    @Test
    fun getQuizHistoryRejectsNonPositiveLimit() {
        val useCase = GetQuizHistoryUseCase(repository)

        listOf(0, -1, -50).forEach { limit ->
            val error = runCatching { useCase(limit) }.exceptionOrNull()
            assertTrue("Expected ValidationException but was $error", error is ValidationException)
            assertEquals(
                ValidationError.INVALID_HISTORY_LIMIT,
                (error as ValidationException).error,
            )
        }
        assertTrue(repository.observedHistoryLimits.isEmpty())
    }

    @Test
    fun getQuizHistoryPropagatesFlowFailures() = runTest {
        repository.observeHistoryFailure = DataAccessException("history failed")
        val error = runCatching {
            GetQuizHistoryUseCase(repository)().first()
        }.exceptionOrNull()
        assertTrue(error is DataAccessException)
    }

    @Test
    fun getQuizAttemptDetailDelegatesForPositiveIdAndReturnsNullForInvalidIds() = runTest {
        val useCase = GetQuizAttemptDetailUseCase(repository)
        val detail = attemptDetail()
        repository.setDetail(detail)

        assertEquals(detail, useCase(1L).first())
        assertEquals(listOf(1L), repository.observedDetailIds)

        assertNull(useCase(0L).first())
        assertNull(useCase(-3L).first())
        assertEquals(listOf(1L), repository.observedDetailIds)
    }

    @Test
    fun getQuizAttemptDetailPropagatesFlowFailures() = runTest {
        repository.observeDetailFailure = DataAccessException("detail failed")
        val error = runCatching {
            GetQuizAttemptDetailUseCase(repository)(1L).first()
        }.exceptionOrNull()
        assertTrue(error is DataAccessException)
    }

    @Test
    fun getStatisticsDelegatesToRepository() = runTest {
        val statistics = LearningStatistics(
            totalDecks = 2,
            totalFlashcards = 8,
            totalReviewEvents = 12,
            totalQuizAttempts = 3,
            totalQuizCorrect = 9,
            totalQuizIncorrect = 3,
            overallQuizAccuracy = 75.0,
        )
        statisticsRepository.setStatistics(statistics)

        assertEquals(statistics, GetStatisticsUseCase(statisticsRepository)().first())
        assertEquals(1, statisticsRepository.observeCalls)
    }

    @Test
    fun getStatisticsPropagatesFlowFailures() = runTest {
        statisticsRepository.observeFailure = DataAccessException("stats failed")
        val error = runCatching {
            GetStatisticsUseCase(statisticsRepository)().first()
        }.exceptionOrNull()
        assertTrue(error is DataAccessException)
    }

    private suspend fun assertValidationError(
        expected: ValidationError,
        block: suspend () -> Unit,
    ) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("Expected ValidationException but was $error", error is ValidationException)
        assertEquals(expected, (error as ValidationException).error)
    }
}
