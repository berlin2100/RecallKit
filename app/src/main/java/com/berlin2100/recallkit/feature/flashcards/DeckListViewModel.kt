package com.berlin2100.recallkit.feature.flashcards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.DeckSortOption
import com.berlin2100.recallkit.domain.model.DeckSummary
import com.berlin2100.recallkit.domain.model.SortDirection
import com.berlin2100.recallkit.domain.organization.DeckOrganizer
import com.berlin2100.recallkit.domain.usecase.CreateDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetDecksUseCase
import com.berlin2100.recallkit.domain.usecase.UpdateDeckUseCase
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

/**
 * Form state for creating or editing a deck. A `null` [deckId] means a new
 * deck is being created.
 */
data class DeckEditorForm(
    val deckId: Long? = null,
    val title: String = "",
    val description: String = "",
    val titleError: ValidationError? = null,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
)

data class DeckListUiState(
    val isLoading: Boolean = true,
    val decks: List<DeckSummary> = emptyList(),
    val loadFailed: Boolean = false,
    val editor: DeckEditorForm? = null,
    val deckPendingDeletion: DeckSummary? = null,
    val operationFailed: Boolean = false,
    val sortOption: DeckSortOption = DeckSortOption.UPDATED_DATE,
    val sortDirection: SortDirection = SortDirection.DESCENDING,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DeckListViewModel(
    private val getDecksUseCase: GetDecksUseCase,
    private val createDeckUseCase: CreateDeckUseCase,
    private val updateDeckUseCase: UpdateDeckUseCase,
    private val deleteDeckUseCase: DeleteDeckUseCase,
    openCreateOnStart: Boolean = false,
) : ViewModel() {

    private data class ScreenState(
        val editor: DeckEditorForm? = null,
        val deckPendingDeletion: DeckSummary? = null,
        val operationFailed: Boolean = false,
        val sortOption: DeckSortOption = DeckSortOption.UPDATED_DATE,
        val sortDirection: SortDirection = SortDirection.DESCENDING,
    )

    private sealed interface DecksLoad {
        data object Loading : DecksLoad
        data class Success(val decks: List<DeckSummary>) : DecksLoad
        data object Error : DecksLoad
    }

    private val screenState = MutableStateFlow(
        ScreenState(editor = if (openCreateOnStart) DeckEditorForm() else null),
    )
    private val retryTrigger = MutableStateFlow(0)

    private val decksLoad: Flow<DecksLoad> = retryTrigger.flatMapLatest {
        getDecksUseCase()
            .map<List<DeckSummary>, DecksLoad> { DecksLoad.Success(it) }
            .onStart { emit(DecksLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DecksLoad.Error)
            }
    }

    val uiState: StateFlow<DeckListUiState> = combine(decksLoad, screenState) { load, screen ->
        val rawDecks = (load as? DecksLoad.Success)?.decks.orEmpty()
        DeckListUiState(
            isLoading = load is DecksLoad.Loading,
            decks = DeckOrganizer.sort(rawDecks, screen.sortOption, screen.sortDirection),
            loadFailed = load is DecksLoad.Error,
            editor = screen.editor,
            deckPendingDeletion = screen.deckPendingDeletion,
            operationFailed = screen.operationFailed,
            sortOption = screen.sortOption,
            sortDirection = screen.sortDirection,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DeckListUiState(
            isLoading = true,
            editor = if (openCreateOnStart) DeckEditorForm() else null,
        ),
    )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onSortOptionSelected(option: DeckSortOption) {
        screenState.update { it.copy(sortOption = option) }
    }

    fun onToggleSortDirection() {
        screenState.update { state ->
            state.copy(
                sortDirection = if (state.sortDirection == SortDirection.ASCENDING) {
                    SortDirection.DESCENDING
                } else {
                    SortDirection.ASCENDING
                },
            )
        }
    }

    fun onNewDeckClick() {
        screenState.update {
            if (it.editor != null) it else it.copy(editor = DeckEditorForm(), operationFailed = false)
        }
    }

    fun onEditDeckClick(deckSummary: DeckSummary) {
        screenState.update {
            if (it.editor != null) {
                it
            } else {
                it.copy(
                    editor = DeckEditorForm(
                        deckId = deckSummary.deck.id,
                        title = deckSummary.deck.title,
                        description = deckSummary.deck.description,
                    ),
                    operationFailed = false,
                )
            }
        }
    }

    fun onTitleChange(value: String) {
        screenState.update { state ->
            state.copy(editor = state.editor?.copy(title = value, titleError = null, saveFailed = false))
        }
    }

    fun onDescriptionChange(value: String) {
        screenState.update { state ->
            state.copy(editor = state.editor?.copy(description = value, saveFailed = false))
        }
    }

    fun onDismissEditor() {
        screenState.update { state ->
            if (state.editor?.isSaving == true) state else state.copy(editor = null)
        }
    }

    fun onSaveDeck() {
        val form = screenState.value.editor ?: return
        if (form.isSaving) return
        screenState.update { state ->
            state.copy(
                editor = state.editor?.copy(
                    isSaving = true,
                    titleError = null,
                    saveFailed = false,
                ),
                operationFailed = false,
            )
        }
        viewModelScope.launch {
            try {
                if (form.deckId == null) {
                    createDeckUseCase(form.title, form.description)
                } else {
                    updateDeckUseCase(form.deckId, form.title, form.description)
                }
                screenState.update { it.copy(editor = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ValidationException) {
                screenState.update { state ->
                    state.copy(
                        editor = state.editor?.copy(isSaving = false, titleError = e.error),
                    )
                }
            } catch (_: Exception) {
                screenState.update { state ->
                    state.copy(
                        editor = state.editor?.copy(isSaving = false, saveFailed = true),
                    )
                }
            }
        }
    }

    fun onDeleteDeckRequest(deckSummary: DeckSummary) {
        screenState.update { it.copy(deckPendingDeletion = deckSummary, operationFailed = false) }
    }

    fun onDismissDelete() {
        screenState.update { it.copy(deckPendingDeletion = null) }
    }

    fun onConfirmDelete() {
        val target = screenState.value.deckPendingDeletion ?: return
        screenState.update { it.copy(deckPendingDeletion = null, operationFailed = false) }
        viewModelScope.launch {
            try {
                deleteDeckUseCase(target.deck.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                screenState.update { it.copy(operationFailed = true) }
            }
        }
    }

    fun onOperationErrorShown() {
        screenState.update { it.copy(operationFailed = false) }
    }
}
