package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class GetDocumentUseCase(private val repository: DocumentRepository) {
    operator fun invoke(documentId: Long): Flow<Document?> =
        if (documentId <= 0L) flowOf(null) else repository.observeDocument(documentId)
}
