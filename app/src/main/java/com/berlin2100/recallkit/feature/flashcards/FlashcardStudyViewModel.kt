package com.berlin2100.recallkit.feature.flashcards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.Deck
import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.usecase.GetDeckUseCase
import com.berlin2100.recallkit.domain.usecase.GetFlashcardsUseCase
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

data class FlashcardStudyUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val deck: Deck? = null,
    val cards: List<Flashcard> = emptyList(),
    val currentIndex: Int = 0,
    val isAnswerRevealed: Boolean = false,
) {
    val isDeckMissing: Boolean
        get() = !isLoading && !loadFailed && deck == null

    val currentCard: Flashcard?
        get() = cards.getOrNull(currentIndex)

    val hasPrevious: Boolean
        get() = currentIndex > 0

    val hasNext: Boolean
        get() = currentIndex < cards.lastIndex
}

@OptIn(ExperimentalCoroutinesApi::class)
class FlashcardStudyViewModel(
    private val deckId: Long,
    private val getDeckUseCase: GetDeckUseCase,
    private val getFlashcardsUseCase: GetFlashcardsUseCase,
) : ViewModel() {

    private data class LoadedContent(val deck: Deck?, val cards: List<Flashcard>)

    private sealed interface StudyLoad {
        data object Loading : StudyLoad
        data class Success(val content: LoadedContent) : StudyLoad
        data object Error : StudyLoad
    }

    private data class SessionState(
        val requestedIndex: Int = 0,
        val revealedCardId: Long? = null,
    )

    private val session = MutableStateFlow(SessionState())
    private val retryTrigger = MutableStateFlow(0)

    private val contentLoad: Flow<StudyLoad> = retryTrigger.flatMapLatest {
        if (deckId <= 0L) {
            flowOf(StudyLoad.Success(LoadedContent(deck = null, cards = emptyList())))
        } else {
            combine(
                getDeckUseCase(deckId),
                getFlashcardsUseCase(deckId),
            ) { deck, cards -> LoadedContent(deck, cards) }
                .map<LoadedContent, StudyLoad> { StudyLoad.Success(it) }
                .onStart { emit(StudyLoad.Loading) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(StudyLoad.Error)
                }
        }
    }

    val uiState: StateFlow<FlashcardStudyUiState> = combine(contentLoad, session) { load, sessionState ->
        when (load) {
            StudyLoad.Loading -> FlashcardStudyUiState(isLoading = true)
            StudyLoad.Error -> FlashcardStudyUiState(isLoading = false, loadFailed = true)
            is StudyLoad.Success -> {
                val cards = load.content.cards
                val safeIndex = if (cards.isEmpty()) {
                    0
                } else {
                    sessionState.requestedIndex.coerceIn(0, cards.lastIndex)
                }
                val currentCard = cards.getOrNull(safeIndex)
                FlashcardStudyUiState(
                    isLoading = false,
                    deck = load.content.deck,
                    cards = cards,
                    currentIndex = safeIndex,
                    isAnswerRevealed = currentCard != null && sessionState.revealedCardId == currentCard.id,
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FlashcardStudyUiState(),
    )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onToggleAnswer() {
        val card = uiState.value.currentCard ?: return
        session.update { state ->
            state.copy(
                revealedCardId = if (state.revealedCardId == card.id) null else card.id,
            )
        }
    }

    fun onPreviousCard() {
        val state = uiState.value
        if (!state.hasPrevious) return
        session.update {
            it.copy(requestedIndex = state.currentIndex - 1, revealedCardId = null)
        }
    }

    fun onNextCard() {
        val state = uiState.value
        if (!state.hasNext) return
        session.update {
            it.copy(requestedIndex = state.currentIndex + 1, revealedCardId = null)
        }
    }
}
