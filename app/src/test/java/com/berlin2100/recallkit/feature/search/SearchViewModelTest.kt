package com.berlin2100.recallkit.feature.search

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.model.CardMatchField
import com.berlin2100.recallkit.domain.model.CardSearchMatch
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.repository.SearchRepository
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.SearchUseCase
import com.berlin2100.recallkit.testing.FakeDeckRepository
import com.berlin2100.recallkit.testing.FakeSearchRepository
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val searchRepository = FakeSearchRepository()
    private val deckRepository = FakeDeckRepository()

    private fun createViewModel(deckId: Long? = null) = SearchViewModel(
        deckId = deckId,
        searchUseCase = SearchUseCase(searchRepository),
        getDeckUseCase = GetDeckUseCase(deckRepository),
    )

    private fun sampleResults(): SearchResults = SearchResults(
        deckMatches = listOf(
            DeckSummary(
                deck = Deck(1L, "Cell Biology", "Cells", 10L, 10L),
                cardCount = 2,
            ),
        ),
        cardMatches = listOf(
            CardSearchMatch(
                flashcard = Flashcard(10L, 1L, "What is a cell?", "Smallest unit", 10L, 10L),
                deckTitle = "Cell Biology",
                matchField = CardMatchField.QUESTION,
            ),
        ),
    )

    private fun seedDeck(id: Long = 1L, title: String = "Cell Biology") {
        deckRepository.seed(
            DeckSummary(
                deck = Deck(id, title, "Cells", 10L, 10L),
                cardCount = 2,
            ),
        )
    }

    private fun TestScope.settle() {
        advanceUntilIdle()
    }

    @Test
    fun initialStateIsIdleWithNoResults() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        val state = viewModel.uiState.value
        assertEquals("", state.query)
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertTrue(state.results.isEmpty)
        assertTrue(state.isIdle)
        assertFalse(state.isEmptyResult)
        assertTrue(searchRepository.searchCalls.isEmpty())
    }

    @Test
    fun blankQueryStaysIdleAndDoesNotSearch() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("   ")
        settle()

        val state = viewModel.uiState.value
        assertEquals("   ", state.query)
        assertTrue(state.isIdle)
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertTrue(searchRepository.searchCalls.isEmpty())
    }

    @Test
    fun rapidTypingIsDebouncedIntoSingleSearch() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("c")
        advanceTimeBy(100)
        viewModel.onQueryChange("ce")
        advanceTimeBy(100)
        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS - 1)
        assertTrue(searchRepository.searchCalls.isEmpty())
        assertTrue(viewModel.uiState.value.isLoading)

        advanceTimeBy(2)
        settle()

        assertEquals(listOf<Pair<String, Long?>>("cell" to null), searchRepository.searchCalls)
        assertEquals(sampleResults(), viewModel.uiState.value.results)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun loadingStateIsShownUntilRepositoryEmits() = runTest(mainDispatcherRule.dispatcher) {
        val gate = CompletableDeferred<SearchResults>()
        val gatedRepository = object : SearchRepository {
            override fun search(query: String, deckId: Long?): Flow<SearchResults> = flow {
                emit(gate.await())
            }
        }
        val viewModel = SearchViewModel(
            deckId = null,
            searchUseCase = SearchUseCase(gatedRepository),
            getDeckUseCase = GetDeckUseCase(deckRepository),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isIdle)
        assertFalse(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isEmptyResult)

        gate.complete(sampleResults())
        settle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(sampleResults(), viewModel.uiState.value.results)
    }

    @Test
    fun queryIsTrimmedBeforeSearchingButRawInputIsPreserved() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("  cell  ")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()

        assertEquals("  cell  ", viewModel.uiState.value.query)
        assertEquals(listOf<Pair<String, Long?>>("cell" to null), searchRepository.searchCalls)
        assertEquals(sampleResults(), viewModel.uiState.value.results)
    }

    @Test
    fun emptyResultsProduceEmptyResultState() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.resultsFlow.value = SearchResults()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("astronomy")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertFalse(state.isIdle)
        assertTrue(state.isEmptyResult)
        assertTrue(state.results.isEmpty)
    }

    @Test
    fun errorStateIsShownAndRetryReloadsResults() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.searchFailure = DataAccessException("search failed")
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()

        assertTrue(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isEmptyResult)
        assertEquals(1, searchRepository.searchCalls.size)

        searchRepository.searchFailure = null
        searchRepository.resultsFlow.value = sampleResults()
        viewModel.onRetry()
        settle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertFalse(state.isLoading)
        assertEquals(sampleResults(), state.results)
        assertEquals(2, searchRepository.searchCalls.size)
    }

    @Test
    fun clearingQueryReturnsToIdleState() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()
        assertEquals(sampleResults(), viewModel.uiState.value.results)

        viewModel.onQueryChange("")
        settle()

        val state = viewModel.uiState.value
        assertTrue(state.isIdle)
        assertTrue(state.results.isEmpty)
        assertEquals(1, searchRepository.searchCalls.size)
    }

    @Test
    fun deckScopedSearchPassesDeckIdAndLoadsDeckTitle() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(id = 7L, title = "Biology")
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel(deckId = 7L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        assertEquals(7L, viewModel.uiState.value.scopedDeckId)
        assertEquals("Biology", viewModel.uiState.value.scopedDeckTitle)

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()

        assertEquals(listOf<Pair<String, Long?>>("cell" to 7L), searchRepository.searchCalls)
        assertEquals(sampleResults(), viewModel.uiState.value.results)
    }

    @Test
    fun invalidDeckScopeFallsBackToGlobalSearch() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel(deckId = -1L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        assertEquals(null, viewModel.uiState.value.scopedDeckId)
        assertEquals(null, viewModel.uiState.value.scopedDeckTitle)
        assertTrue(deckRepository.observedDeckIds.isEmpty())

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()

        assertEquals(listOf<Pair<String, Long?>>("cell" to null), searchRepository.searchCalls)
    }

    @Test
    fun deckTitleLoadFailureDoesNotBlockSearch() = runTest(mainDispatcherRule.dispatcher) {
        seedDeck(id = 7L, title = "Biology")
        deckRepository.observeFailure = DataAccessException("deck failed")
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel(deckId = 7L)
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        assertEquals(null, viewModel.uiState.value.scopedDeckTitle)

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals(sampleResults(), viewModel.uiState.value.results)
    }

    @Test
    fun resultsStayReactiveToRepositoryUpdates() = runTest(mainDispatcherRule.dispatcher) {
        searchRepository.resultsFlow.value = sampleResults()
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        settle()
        assertEquals(2, viewModel.uiState.value.results.totalCount)

        searchRepository.resultsFlow.value = SearchResults()
        settle()

        assertTrue(viewModel.uiState.value.isEmptyResult)
        assertEquals(1, searchRepository.searchCalls.size)
    }

    @Test
    fun newQueryShowsLoadingAndReplacesOldResultsOnlyWhenLoaded() = runTest(mainDispatcherRule.dispatcher) {
        val firstGate = CompletableDeferred<SearchResults>()
        val secondGate = CompletableDeferred<SearchResults>()
        var calls = 0
        val gatedRepository = object : SearchRepository {
            override fun search(query: String, deckId: Long?): Flow<SearchResults> = flow {
                calls += 1
                emit(
                    if (query == "cell") firstGate.await() else secondGate.await(),
                )
            }
        }
        val viewModel = SearchViewModel(
            deckId = null,
            searchUseCase = SearchUseCase(gatedRepository),
            getDeckUseCase = GetDeckUseCase(deckRepository),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        settle()

        viewModel.onQueryChange("cell")
        advanceTimeBy(SearchViewModel.SEARCH_DEBOUNCE_MS + 1)
        advanceUntilIdle()
        firstGate.complete(sampleResults())
        settle()
        assertEquals(sampleResults(), viewModel.uiState.value.results)

        viewModel.onQueryChange("atom")
        settle()

        assertTrue(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.results.isEmpty)
        assertFalse(viewModel.uiState.value.isEmptyResult)

        secondGate.complete(SearchResults())
        settle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.isEmptyResult)
        assertEquals(2, calls)
    }
}
