package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.Flashcard
import com.berlin2100.recallkit.domain.repository.FlashcardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class GetFlashcardUseCase(private val repository: FlashcardRepository) {
    operator fun invoke(flashcardId: Long): Flow<Flashcard?> =
        if (flashcardId <= 0L) flowOf(null) else repository.observeFlashcard(flashcardId)
}
