package com.berlin2100.recallkit.feature.quiz

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.QuizAttempt
import com.berlin2100.recallkit.domain.model.QuizAttemptDetail
import com.berlin2100.recallkit.domain.model.QuizAttemptQuestion
import com.berlin2100.recallkit.domain.usecase.GetQuizAttemptDetailUseCase
import com.berlin2100.recallkit.testing.FakeQuizRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class QuizAttemptDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeQuizRepository()

    private fun createViewModel(attemptId: Long) = QuizAttemptDetailViewModel(
        attemptId = attemptId,
        getQuizAttemptDetailUseCase = GetQuizAttemptDetailUseCase(repository),
    )

    private fun attempt(id: Long = 1L) = QuizAttempt(
        id = id,
        deckId = 1L,
        deckTitle = "Deck",
        startedAt = 1_000L,
        completedAt = 2_000L,
        totalQuestions = 1,
        correctCount = 1,
        incorrectCount = 0,
        percentage = 100.0,
    )

    private fun detail(id: Long = 1L, questionText: String = "Stored question"): QuizAttemptDetail =
        QuizAttemptDetail(
            attempt = attempt(id),
            questions = listOf(
                QuizAttemptQuestion(
                    id = 10L + id,
                    attemptId = id,
                    flashcardId = 5L,
                    orderIndex = 0,
                    questionText = questionText,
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
    fun startsLoadingThenLoadsAttemptDetail() = runTest(mainDispatcherRule.dispatcher) {
        val stored = detail(7L)
        repository.setDetail(stored)
        val viewModel = createViewModel(7L)
        assertTrue(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.detail)

        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.notFound)
        assertEquals(stored, state.detail)
        assertNotNull(state.detail?.questions?.single())
        assertEquals(listOf(7L), repository.observedDetailIds)
    }

    @Test
    fun missingAttemptIsReportedAsNotFound() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(55L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertTrue(state.notFound)
        assertNull(state.detail)
        assertEquals(listOf(55L), repository.observedDetailIds)
    }

    @Test
    fun nonPositiveAttemptIdResolvesToNotFoundWithoutObservingRepository() = runTest(mainDispatcherRule.dispatcher) {
        listOf(0L, -1L).forEach { id ->
            val viewModel = createViewModel(id)
            backgroundScope.launch { viewModel.uiState.collect {} }
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertFalse(state.loadFailed)
            assertTrue(state.notFound)
            assertNull(state.detail)
        }
        assertTrue(repository.observedDetailIds.isEmpty())
    }

    @Test
    fun loadFailureIsReportedAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeDetailFailure = DataAccessException("detail failed")
        val viewModel = createViewModel(3L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.loadFailed)
        assertFalse(state.notFound)
        assertNull(state.detail)

        repository.observeDetailFailure = null
        val stored = detail(3L)
        repository.setDetail(stored)
        viewModel.onRetry()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertFalse(state.notFound)
        assertEquals(stored, state.detail)
        assertEquals(listOf(3L, 3L), repository.observedDetailIds)
    }

    @Test
    fun detailFlowUpdatesAndDeletionAreReflected() = runTest(mainDispatcherRule.dispatcher) {
        val initial = detail(4L, questionText = "Initial")
        repository.setDetail(initial)
        val viewModel = createViewModel(4L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals("Initial", viewModel.uiState.value.detail?.questions?.single()?.questionText)

        val updated = detail(4L, questionText = "Updated")
        repository.setDetail(updated)
        advanceUntilIdle()
        assertEquals(updated, viewModel.uiState.value.detail)

        repository.removeDetail(4L)
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertTrue(state.notFound)
        assertNull(state.detail)
        assertFalse(state.loadFailed)
    }
}
