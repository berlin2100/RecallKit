package com.berlin2100.recallkit.feature.flashcards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.model.CardReviewFilter
import com.berlin2100.recallkit.domain.model.CardSortOption
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.DeckCardItem
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.model.SortDirection
import com.berlin2100.recallkit.domain.organization.CardOrganizer
import com.berlin2100.recallkit.domain.usecase.DeleteDeckUseCase
import com.berlin2100.recallkit.domain.usecase.DeleteFlashcardUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckCardsUseCase
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeckDetailsUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val deck: Deck? = null,
    val cards: List<Flashcard> = emptyList(),
    val allCards: List<DeckCardItem> = emptyList(),
    val editor: DeckEditorForm? = null,
    val deckPendingDeletion: Boolean = false,
    val cardPendingDeletion: Flashcard? = null,
    val deckDeleted: Boolean = false,
    val operationFailed: Boolean = false,
    val filter: CardReviewFilter = CardReviewFilter.ALL,
    val sortOption: CardSortOption = CardSortOption.CREATION_ORDER,
    val sortDirection: SortDirection = SortDirection.ASCENDING,
) {
    val isDeckMissing: Boolean
        get() = !isLoading && !loadFailed && deck == null

    val totalCardCount: Int
        get() = allCards.size

    val hasActiveFilter: Boolean
        get() = filter != CardReviewFilter.ALL
}

@OptIn(ExperimentalCoroutinesApi::class)
class DeckDetailsViewModel(
    private val deckId: Long,
    private val getDeckUseCase: GetDeckUseCase,
    private val getDeckCardsUseCase: GetDeckCardsUseCase,
    private val updateDeckUseCase: UpdateDeckUseCase,
    private val deleteDeckUseCase: DeleteDeckUseCase,
    private val deleteFlashcardUseCase: DeleteFlashcardUseCase,
    private val timeProvider: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private sealed interface Load<out T> {
        data object Loading : Load<Nothing>
        data class Success<T>(val value: T) : Load<T>
        data object Error : Load<Nothing>
    }

    private data class ScreenState(
        val editor: DeckEditorForm? = null,
        val deckPendingDeletion: Boolean = false,
        val cardPendingDeletion: Flashcard? = null,
        val deckDeleted: Boolean = false,
        val operationFailed: Boolean = false,
        val filter: CardReviewFilter = CardReviewFilter.ALL,
        val sortOption: CardSortOption = CardSortOption.CREATION_ORDER,
        val sortDirection: SortDirection = SortDirection.ASCENDING,
    )

    private val screenState = MutableStateFlow(ScreenState())
    private val retryTrigger = MutableStateFlow(0)

    private val deckLoad: Flow<Load<Deck?>> = retryTrigger.flatMapLatest {
        if (deckId <= 0L) {
            flowOf(Load.Success(null))
        } else {
            getDeckUseCase(deckId)
                .map<Deck?, Load<Deck?>> { Load.Success(it) }
                .onStart { emit(Load.Loading) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(Load.Error)
                }
        }
    }

    private val cardsLoad: Flow<Load<List<DeckCardItem>>> = retryTrigger.flatMapLatest {
        if (deckId <= 0L) {
            flowOf(Load.Success(emptyList()))
        } else {
            getDeckCardsUseCase(deckId)
                .map<List<DeckCardItem>, Load<List<DeckCardItem>>> { Load.Success(it) }
                .onStart { emit(Load.Loading) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(Load.Error)
                }
        }
    }

    val uiState: StateFlow<DeckDetailsUiState> =
        combine(deckLoad, cardsLoad, screenState) { deckResult, cardsResult, screen ->
            val isLoading = deckResult is Load.Loading || cardsResult is Load.Loading
            val loadFailed = deckResult is Load.Error || cardsResult is Load.Error
            val deck = (deckResult as? Load.Success)?.value
            val allCards = (cardsResult as? Load.Success)?.value.orEmpty()
            val organizedCards = CardOrganizer.organize(
                cards = allCards,
                filter = screen.filter,
                sort = screen.sortOption,
                direction = screen.sortDirection,
                now = timeProvider(),
            )
            DeckDetailsUiState(
                isLoading = isLoading,
                loadFailed = loadFailed,
                deck = deck,
                cards = organizedCards.map { it.flashcard },
                allCards = allCards,
                editor = screen.editor,
                deckPendingDeletion = screen.deckPendingDeletion,
                cardPendingDeletion = screen.cardPendingDeletion,
                deckDeleted = screen.deckDeleted,
                operationFailed = screen.operationFailed,
                filter = screen.filter,
                sortOption = screen.sortOption,
                sortDirection = screen.sortDirection,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DeckDetailsUiState(),
        )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onFilterSelected(filter: CardReviewFilter) {
        screenState.update { it.copy(filter = filter) }
    }

    fun onSortOptionSelected(option: CardSortOption) {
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

    fun onEditDeckClick() {
        val deck = uiState.value.deck ?: return
        screenState.update {
            it.copy(
                editor = DeckEditorForm(
                    deckId = deck.id,
                    title = deck.title,
                    description = deck.description,
                ),
                operationFailed = false,
            )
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
        val formDeckId = form.deckId ?: return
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
                updateDeckUseCase(formDeckId, form.title, form.description)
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

    fun onDeleteDeckRequest() {
        screenState.update { it.copy(deckPendingDeletion = true, operationFailed = false) }
    }

    fun onDismissDeleteDeck() {
        screenState.update { it.copy(deckPendingDeletion = false) }
    }

    fun onConfirmDeleteDeck() {
        if (screenState.value.deckPendingDeletion != true) return
        screenState.update { it.copy(deckPendingDeletion = false, operationFailed = false) }
        viewModelScope.launch {
            try {
                deleteDeckUseCase(deckId)
                screenState.update { it.copy(deckDeleted = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                screenState.update { it.copy(operationFailed = true) }
            }
        }
    }

    fun onDeckDeletedHandled() {
        screenState.update { it.copy(deckDeleted = false) }
    }

    fun onDeleteCardRequest(card: Flashcard) {
        screenState.update { it.copy(cardPendingDeletion = card, operationFailed = false) }
    }

    fun onDismissDeleteCard() {
        screenState.update { it.copy(cardPendingDeletion = null) }
    }

    fun onConfirmDeleteCard() {
        val target = screenState.value.cardPendingDeletion ?: return
        screenState.update { it.copy(cardPendingDeletion = null, operationFailed = false) }
        viewModelScope.launch {
            try {
                deleteFlashcardUseCase(target.id)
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
