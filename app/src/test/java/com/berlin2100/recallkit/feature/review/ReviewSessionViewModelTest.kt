package com.berlin2100.recallkit.feature.review

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.ReviewQueueItem
import com.berlin2100.recallkit.domain.model.ReviewRating
import com.berlin2100.recallkit.domain.model.ReviewSchedule
import com.berlin2100.recallkit.domain.usecase.GetDueFlashcardsUseCase
import com.berlin2100.recallkit.domain.usecase.SubmitReviewUseCase
import com.berlin2100.recallkit.testing.FakeReviewRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewSessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeReviewRepository()

    private fun createViewModel() = ReviewSessionViewModel(
        getDueFlashcardsUseCase = GetDueFlashcardsUseCase(repository),
        submitReviewUseCase = SubmitReviewUseCase(repository),
    )

    private fun item(id: Long, dueAt: Long = 1_000L) = ReviewQueueItem(
        flashcard = Flashcard(id, 1L, "Question $id", "Answer $id", 10L, 10L),
        deckTitle = "Deck",
        schedule = ReviewSchedule(id, 0, 0, 2.5, dueAt, null, 10L),
    )

    @Test
    fun exposesFirstDueCardProgressAndRevealState() = runTest(mainDispatcherRule.dispatcher) {
        repository.seedQueue(item(1L), item(2L), item(3L))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isComplete)
        assertTrue(state.hasDueCards)
        assertEquals(1L, state.currentItem?.flashcard?.id)
        assertEquals(3, state.remainingCount)
        assertEquals(0, state.completedCount)
        assertEquals(3, state.totalCount)
        assertEquals(1, state.position)
        assertFalse(state.isAnswerRevealed)
        assertFalse(state.isSubmitting)
        assertFalse(state.submitFailed)

        viewModel.onRevealAnswer()
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertTrue(state.isAnswerRevealed)
        assertTrue(repository.submittedReviews.isEmpty())
    }

    @Test
    fun ratingBeforeRevealIsIgnored() = runTest(mainDispatcherRule.dispatcher) {
        repository.seedQueue(item(1L))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onRatingSelected(ReviewRating.GOOD)
        advanceUntilIdle()

        assertTrue(repository.submittedReviews.isEmpty())
        assertEquals(0, viewModel.uiState.value.completedCount)
        assertEquals(1L, viewModel.uiState.value.currentItem?.flashcard?.id)
        assertFalse(viewModel.uiState.value.isAnswerRevealed)
    }

    @Test
    fun submittingReviewAdvancesToNextCardAndUpdatesProgress() = runTest(mainDispatcherRule.dispatcher) {
        repository.seedQueue(item(1L), item(2L), item(3L))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onRevealAnswer()
        advanceUntilIdle()
        viewModel.onRatingSelected(ReviewRating.GOOD)
        advanceUntilIdle()

        assertEquals(listOf(1L to ReviewRating.GOOD), repository.submittedReviews)
        val state = viewModel.uiState.value
        assertEquals(2L, state.currentItem?.flashcard?.id)
        assertEquals("Question 2", state.currentItem?.flashcard?.question)
        assertEquals(2, state.remainingCount)
        assertEquals(1, state.completedCount)
        assertEquals(3, state.totalCount)
        assertEquals(2, state.position)
        assertFalse(state.isAnswerRevealed)
        assertFalse(state.isSubmitting)
        assertFalse(state.submitFailed)
        assertFalse(state.isComplete)

        // Queue flow updates are reflected as well.
        repository.removeFromQueue(1L)
        advanceUntilIdle()
        assertEquals(2L, viewModel.uiState.value.currentItem?.flashcard?.id)
    }

    @Test
    fun completingLastDueCardShowsCompletionState() = runTest(mainDispatcherRule.dispatcher) {
        repository.seedQueue(item(1L))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onRevealAnswer()
        advanceUntilIdle()
        viewModel.onRatingSelected(ReviewRating.EASY)
        advanceUntilIdle()

        assertEquals(listOf(1L to ReviewRating.EASY), repository.submittedReviews)
        val state = viewModel.uiState.value
        assertTrue(state.isComplete)
        assertFalse(state.hasDueCards)
        assertNull(state.currentItem)
        assertEquals(1, state.completedCount)
        assertEquals(0, state.remainingCount)
        assertEquals(1, state.totalCount)
        assertEquals(0, state.position)
        assertFalse(state.isAnswerRevealed)
        assertFalse(state.isSubmitting)
        assertFalse(state.submitFailed)
    }

    @Test
    fun emptyQueueShowsCompletionWithoutSubmission() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isComplete)
        assertFalse(state.hasDueCards)
        assertNull(state.currentItem)
        assertEquals(0, state.completedCount)
        assertEquals(0, state.totalCount)
        assertEquals(0, state.position)
        assertTrue(repository.submittedReviews.isEmpty())
    }

    @Test
    fun rapidDuplicateRatingsSubmitOnlyOnce() = runTest(mainDispatcherRule.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        repository.submitGate = gate
        repository.seedQueue(item(1L), item(2L))
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onRevealAnswer()
        advanceUntilIdle()
        viewModel.onRatingSelected(ReviewRating.GOOD)
        viewModel.onRatingSelected(ReviewRating.GOOD)
        advanceUntilIdle()

        assertEquals(1, repository.submittedReviews.size)
        assertTrue(viewModel.uiState.value.isSubmitting)
        assertEquals(1L, viewModel.uiState.value.currentItem?.flashcard?.id)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(1L to ReviewRating.GOOD), repository.submittedReviews)
        val state = viewModel.uiState.value
        assertFalse(state.isSubmitting)
        assertEquals(1, state.completedCount)
        assertEquals(2L, state.currentItem?.flashcard?.id)
    }

    @Test
    fun failedSubmissionShowsErrorAndCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.seedQueue(item(1L))
        repository.submitFailure = DataAccessException("write failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onRevealAnswer()
        advanceUntilIdle()
        viewModel.onRatingSelected(ReviewRating.GOOD)
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(listOf(1L to ReviewRating.GOOD), repository.submittedReviews)
        assertTrue(state.submitFailed)
        assertFalse(state.isSubmitting)
        assertTrue(state.isAnswerRevealed)
        assertEquals(1L, state.currentItem?.flashcard?.id)
        assertEquals(0, state.completedCount)
        assertFalse(state.isComplete)

        repository.submitFailure = null
        viewModel.onRatingSelected(ReviewRating.GOOD)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(2, repository.submittedReviews.size)
        assertFalse(state.submitFailed)
        assertEquals(1, state.completedCount)
        assertNull(state.currentItem)
        assertTrue(state.isComplete)
    }

    @Test
    fun missingCardIsSkippedGracefully() = runTest(mainDispatcherRule.dispatcher) {
        repository.seedQueue(item(1L), item(2L))
        repository.submitFailure = NotFoundException("deleted")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onRevealAnswer()
        advanceUntilIdle()
        viewModel.onRatingSelected(ReviewRating.GOOD)
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(listOf(1L to ReviewRating.GOOD), repository.submittedReviews)
        assertFalse(state.submitFailed)
        assertEquals(0, state.completedCount)
        assertEquals(1, state.remainingCount)
        assertEquals(2L, state.currentItem?.flashcard?.id)
        assertFalse(state.isAnswerRevealed)

        repository.submitFailure = null
        viewModel.onRevealAnswer()
        advanceUntilIdle()
        viewModel.onRatingSelected(ReviewRating.HARD)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(1, state.completedCount)
        assertNull(state.currentItem)
        assertTrue(state.isComplete)
        assertEquals(
            listOf(1L to ReviewRating.GOOD, 2L to ReviewRating.HARD),
            repository.submittedReviews,
        )
    }

    @Test
    fun queueLoadFailureCanBeRetried() = runTest(mainDispatcherRule.dispatcher) {
        repository.observeQueueFailure = DataAccessException("queue failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isComplete)

        repository.observeQueueFailure = null
        repository.seedQueue(item(1L))
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(1L, state.currentItem?.flashcard?.id)
        assertEquals(1, state.remainingCount)
    }
}
