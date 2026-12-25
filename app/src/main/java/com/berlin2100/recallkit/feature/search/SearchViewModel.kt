package com.berlin2100.recallkit.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.SearchResults
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.SearchUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val loadFailed: Boolean = false,
    val results: SearchResults = SearchResults(),
    val scopedDeckId: Long? = null,
    val scopedDeckTitle: String? = null,
) {
    val isIdle: Boolean
        get() = query.isBlank() && !isLoading && !loadFailed

    val isEmptyResult: Boolean
        get() = query.isNotBlank() && !isLoading && !loadFailed && results.isEmpty
}

/**
 * Drives offline library search. User input is debounced so rapid typing does
 * not issue a database query for every keystroke, while results stay reactive
 * to Room updates for the current query. When [deckId] is positive the search
 * is scoped to that deck and its title is loaded for display.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(
    deckId: Long? = null,
    private val searchUseCase: SearchUseCase,
    private val getDeckUseCase: GetDeckUseCase,
) : ViewModel() {

    private sealed interface SearchLoad {
        data object Idle : SearchLoad
        data class Loading(val query: String) : SearchLoad
        data class Success(val query: String, val results: SearchResults) : SearchLoad
        data class Error(val query: String) : SearchLoad
    }

    private val scopeDeckId: Long? = deckId?.takeIf { it > 0L }
    private val query = MutableStateFlow("")
    private val retryTrigger = MutableStateFlow(0)

    private val searchLoad: Flow<SearchLoad> = combine(
        query
            .debounce { raw -> if (raw.isBlank()) 0L else SEARCH_DEBOUNCE_MS }
            .distinctUntilChanged(),
        retryTrigger,
    ) { rawQuery, _ -> rawQuery.trim() }
        .flatMapLatest { trimmed ->
            if (trimmed.isEmpty()) {
                flowOf(SearchLoad.Idle)
            } else {
                searchUseCase(trimmed, scopeDeckId)
                    .map<SearchResults, SearchLoad> { results ->
                        SearchLoad.Success(trimmed, results)
                    }
                    .onStart { emit(SearchLoad.Loading(trimmed)) }
                    .catch { error ->
                        if (error is CancellationException) throw error
                        emit(SearchLoad.Error(trimmed))
                    }
            }
        }
        .onStart { emit(SearchLoad.Idle) }

    private val scopedDeckTitle: Flow<String?> =
        if (scopeDeckId == null) {
            flowOf(null)
        } else {
            getDeckUseCase(scopeDeckId)
                .map { deck -> deck?.title }
                .onStart { emit(null) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(null)
                }
        }

    val uiState: StateFlow<SearchUiState> = combine(
        query,
        searchLoad,
        scopedDeckTitle,
    ) { rawQuery, load, deckTitle ->
        val trimmed = rawQuery.trim()
        val matchesCurrentQuery = when (load) {
            SearchLoad.Idle -> trimmed.isEmpty()
            is SearchLoad.Loading -> load.query == trimmed
            is SearchLoad.Success -> load.query == trimmed
            is SearchLoad.Error -> load.query == trimmed
        }
        val isLoading = trimmed.isNotEmpty() && (
            !matchesCurrentQuery || load is SearchLoad.Loading
        )
        val loadFailed = trimmed.isNotEmpty() &&
            matchesCurrentQuery &&
            load is SearchLoad.Error
        val results = if (
            trimmed.isNotEmpty() &&
            matchesCurrentQuery &&
            load is SearchLoad.Success
        ) {
            load.results
        } else {
            SearchResults()
        }
        SearchUiState(
            query = rawQuery,
            isLoading = isLoading,
            loadFailed = loadFailed,
            results = results,
            scopedDeckId = scopeDeckId,
            scopedDeckTitle = deckTitle,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(scopedDeckId = scopeDeckId),
    )

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}
