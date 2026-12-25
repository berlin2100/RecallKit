package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.Document
import com.berlin2100.recallkit.domain.repository.DocumentRepository
import kotlinx.coroutines.flow.Flow

class GetDocumentsUseCase(private val repository: DocumentRepository) {
    operator fun invoke(): Flow<List<Document>> = repository.observeDocuments()
}
